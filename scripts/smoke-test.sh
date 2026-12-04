#!/usr/bin/env bash
# =============================================================================
# Test de bout en bout du MVP Collector.shop (« smoke test »).
# Vérifie que les composants fonctionnent ENSEMBLE : front, Keycloak, gateway,
# services clients et catalogue, base de données, Kafka.
#
# Usage : l'application doit être lancée (cd docker && docker compose up -d), puis
#   ./scripts/smoke-test.sh
# Prérequis : bash, curl, jq.
# Utilisé tel quel par la CI (workflow « Images »).
# =============================================================================
set -uo pipefail

FRONT_URL="${FRONT_URL:-http://localhost:4200}"
GATEWAY_URL="${GATEWAY_URL:-http://localhost:8080}"
KEYCLOAK_URL="${KEYCLOAK_URL:-http://localhost:8180}"
SERVICE_DIRECT_URL="${SERVICE_DIRECT_URL:-http://localhost:8081}"
UTILISATEUR="${UTILISATEUR:-acheteur@collector.test}"
MOT_DE_PASSE="${MOT_DE_PASSE:-Acheteur#2026}"
VENDEUR="${VENDEUR:-vendeur@collector.test}"
MOT_DE_PASSE_VENDEUR="${MOT_DE_PASSE_VENDEUR:-Vendeur#2026!}"
# Délai max par appel : large, car juste après le démarrage (et sur les machines
# de la CI, plus lentes) les premiers appels peuvent prendre plusieurs secondes.
DELAI="${DELAI:-30}"
# Temps laissé à un événement pour aller de clients au catalogue via Kafka
ATTENTE_KAFKA="${ATTENTE_KAFKA:-30}"

ECHECS=0
ok()     { printf '  \033[32m✔\033[0m %s\n' "$1"; }
echec()  { printf '  \033[31m✘\033[0m %s\n' "$1"; ECHECS=$((ECHECS + 1)); }
titre()  { printf '\n\033[1m%s\033[0m\n' "$1"; }
code_http() { curl -s -o /dev/null -w '%{http_code}' --max-time "$DELAI" "$@"; }

verifier() { # verifier "<description>" "<attendu>" "<obtenu>"
  if [ "$2" = "$3" ]; then ok "$1"; else echec "$1 (attendu : $2, obtenu : $3)"; fi
}

for outil in curl jq; do
  command -v "$outil" >/dev/null || { echo "Outil manquant : $outil"; exit 2; }
done

# -----------------------------------------------------------------------------
titre "1. Disponibilité des composants"
verifier "Keycloak : realm collector publié" "200" \
  "$(code_http "$KEYCLOAK_URL/realms/collector/.well-known/openid-configuration")"
verifier "Front : page d'accueil servie" "200" "$(code_http "$FRONT_URL/")"
verifier "Front : route Angular /profil servie (application monopage)" "200" "$(code_http "$FRONT_URL/profil")"

CONFIG=$(curl -s --max-time "$DELAI" "$FRONT_URL/config.json")
verifier "Front : config.json pointe vers la gateway" "$GATEWAY_URL/api" "$(jq -r '.apiUrl // empty' <<<"$CONFIG")"

if curl -s -D - -o /dev/null --max-time "$DELAI" "$FRONT_URL/" | grep -qi '^content-security-policy:'; then
  ok "Front : en-tête Content-Security-Policy présent"
else
  echec "Front : en-tête Content-Security-Policy absent"
fi

# -----------------------------------------------------------------------------
titre "2. Sécurité de l'API"
verifier "Sans token : refusé par la gateway" "401" "$(code_http "$GATEWAY_URL/api/clients/me")"
# Santé et métriques sont sur le port technique de la gateway, jamais sur celui de l'API
verifier "Métriques absentes du port de l'API" "404" "$(code_http "$GATEWAY_URL/actuator/prometheus")"
# Faux token au format JWT mais avec une signature inventée, fabriqué à l'exécution
# (aucun token écrit en dur dans le code : le scan de secrets le signalerait).
b64url() { printf '%s' "$1" | base64 | tr -d '=\n' | tr '/+' '_-'; }
FAUX_TOKEN="$(b64url '{"alg":"RS256"}').$(b64url '{"sub":"pirate"}').$(b64url 'signature-inventee')"
verifier "Token falsifié : refusé" "401" \
  "$(code_http -H "Authorization: Bearer $FAUX_TOKEN" "$GATEWAY_URL/api/clients/me")"
verifier "Service clients non joignable directement" "000" "$(code_http "$SERVICE_DIRECT_URL/clients/me")"
verifier "CORS : origine du front autorisée" "200" \
  "$(code_http -X OPTIONS -H "Origin: $FRONT_URL" -H 'Access-Control-Request-Method: GET' "$GATEWAY_URL/api/clients/me")"
verifier "CORS : site inconnu refusé" "403" \
  "$(code_http -X OPTIONS -H 'Origin: https://site-malveillant.example' -H 'Access-Control-Request-Method: GET' "$GATEWAY_URL/api/clients/me")"

# -----------------------------------------------------------------------------
titre "3. Parcours authentifié (Keycloak → gateway → clients → PostgreSQL)"
token() { # token <utilisateur> <mot de passe>
  curl -s --max-time "$DELAI" -X POST "$KEYCLOAK_URL/realms/collector/protocol/openid-connect/token" \
    -d client_id=collector-dev-cli -d grant_type=password \
    --data-urlencode "username=$1" --data-urlencode "password=$2" | jq -r '.access_token // empty'
}
TOKEN=$(token "$UTILISATEUR" "$MOT_DE_PASSE")

if [ -z "$TOKEN" ]; then
  echec "Obtention d'un token Keycloak pour $UTILISATEUR"
else
  ok "Token Keycloak obtenu pour $UTILISATEUR"
  AUTH=(-H "Authorization: Bearer $TOKEN")

  PROFIL=$(curl -s --max-time "$DELAI" "${AUTH[@]}" "$GATEWAY_URL/api/clients/me")
  verifier "Profil lu via la gateway (rôle ACHETEUR présent)" "true" \
    "$(jq -r '.roles | index("ACHETEUR") != null' <<<"$PROFIL" 2>/dev/null)"

  # Valeur unique à chaque exécution : prouve que l'écriture va bien jusqu'en base
  INTERET="test-$(date +%s)"
  verifier "Centres d'intérêt enregistrés" "200" \
    "$(code_http -X PUT "${AUTH[@]}" -H 'Content-Type: application/json' \
        -d "{\"interets\":[\"$INTERET\"]}" "$GATEWAY_URL/api/clients/me/interets")"
  verifier "Centres d'intérêt relus depuis la base" "$INTERET" \
    "$(curl -s --max-time "$DELAI" "${AUTH[@]}" "$GATEWAY_URL/api/clients/me" | jq -r '.interets[0] // empty')"

  verifier "Pseudo contenant un email : refusé" "400" \
    "$(code_http -X PUT "${AUTH[@]}" -H 'Content-Type: application/json' \
        -d '{"pseudo":"pirate@mail.fr","langue":"fr"}' "$GATEWAY_URL/api/clients/me")"
fi

# -----------------------------------------------------------------------------
titre "4. Catalogue (gateway → catalogue → PostgreSQL)"
verifier "Catégories consultables sans compte" "10" \
  "$(curl -s --max-time "$DELAI" "$GATEWAY_URL/api/catalogue/categories" | jq -r 'length' 2>/dev/null)"
verifier "Articles consultables sans compte" "200" "$(code_http "$GATEWAY_URL/api/catalogue/articles")"

ANNONCE='{"titre":"Air Jordan 1 (test de bout en bout)","description":"Paire portée deux fois, boîte d origine.","prixCentimes":18990,"categorie":"baskets","etat":"TRES_BON"}'
verifier "Mise en vente sans token : refusée" "401" \
  "$(code_http -X POST -H 'Content-Type: application/json' -d "$ANNONCE" "$GATEWAY_URL/api/catalogue/articles")"
if [ -n "${TOKEN:-}" ]; then
  verifier "Mise en vente par un simple acheteur : interdite" "403" \
    "$(code_http -X POST -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
        -d "$ANNONCE" "$GATEWAY_URL/api/catalogue/articles")"
fi

TOKEN_VENDEUR=$(token "$VENDEUR" "$MOT_DE_PASSE_VENDEUR")
if [ -z "$TOKEN_VENDEUR" ]; then
  echec "Obtention d'un token Keycloak pour $VENDEUR"
else
  ok "Token Keycloak obtenu pour $VENDEUR"
  AUTH_V=(-H "Authorization: Bearer $TOKEN_VENDEUR")
  ARTICLE_ID=$(curl -s --max-time "$DELAI" -X POST "${AUTH_V[@]}" -H 'Content-Type: application/json' \
    -d "$ANNONCE" "$GATEWAY_URL/api/catalogue/articles" | jq -r '.id // empty')
  if [ -z "$ARTICLE_ID" ]; then
    echec "Mise en vente d'un article par le vendeur"
  else
    ok "Article mis en vente par le vendeur"
    verifier "Article visible sans compte" "Air Jordan 1 (test de bout en bout)" \
      "$(curl -s --max-time "$DELAI" "$GATEWAY_URL/api/catalogue/articles/$ARTICLE_ID" | jq -r '.titre // empty')"
    verifier "Article retiré par son vendeur" "204" \
      "$(code_http -X DELETE "${AUTH_V[@]}" "$GATEWAY_URL/api/catalogue/articles/$ARTICLE_ID")"
    verifier "Article retiré : plus visible du public" "404" \
      "$(code_http "$GATEWAY_URL/api/catalogue/articles/$ARTICLE_ID")"
  fi
  verifier "Annonce avec un numéro de téléphone : refusée" "400" \
    "$(code_http -X POST "${AUTH_V[@]}" -H 'Content-Type: application/json' \
        -d '{"titre":"Air Max","description":"Appelez le 06 12 34 56 78","prixCentimes":1000,"categorie":"baskets","etat":"NEUF"}' \
        "$GATEWAY_URL/api/catalogue/articles")"
fi

# -----------------------------------------------------------------------------
titre "5. Événements (clients → Kafka → catalogue)"
if [ -z "${TOKEN_VENDEUR:-}" ]; then
  echec "Pas de token vendeur : section ignorée"
else
  ARTICLE_ID=$(curl -s --max-time "$DELAI" -X POST "${AUTH_V[@]}" -H 'Content-Type: application/json' \
    -d "$ANNONCE" "$GATEWAY_URL/api/catalogue/articles" | jq -r '.id // empty')
  PSEUDO_ORIGINE=$(curl -s --max-time "$DELAI" "${AUTH_V[@]}" "$GATEWAY_URL/api/clients/me" | jq -r '.pseudo // empty')
  if [ -z "$ARTICLE_ID" ] || [ -z "$PSEUDO_ORIGINE" ]; then
    echec "Préparation : article du vendeur ou pseudo d'origine introuvable"
  else
    ok "Article de test mis en vente (pseudo actuel : $PSEUDO_ORIGINE)"
    # Pseudo unique à chaque exécution, en lettres (6 chiffres d'affilée sont interdits)
    PSEUDO_TEST="smoke-$(LC_ALL=C tr -dc 'a-z' </dev/urandom | head -c 8)"
    verifier "Pseudo changé dans clients" "200" \
      "$(code_http -X PUT "${AUTH_V[@]}" -H 'Content-Type: application/json' \
          -d "{\"pseudo\":\"$PSEUDO_TEST\",\"langue\":\"fr\"}" "$GATEWAY_URL/api/clients/me")"

    # Le catalogue ne demande jamais le pseudo à clients : il ne peut le connaître que
    # par l'événement Kafka. On attend qu'il arrive (outbox toutes les 2 s, puis écoute).
    AFFICHE=""
    for _ in $(seq 1 "$ATTENTE_KAFKA"); do
      AFFICHE=$(curl -s --max-time "$DELAI" "$GATEWAY_URL/api/catalogue/articles/$ARTICLE_ID" \
        | jq -r '.vendeurPseudo // empty' 2>/dev/null)
      [ "$AFFICHE" = "$PSEUDO_TEST" ] && break
      sleep 1
    done
    if [ "$AFFICHE" = "$PSEUDO_TEST" ]; then
      ok "Nouveau pseudo reçu par le catalogue via Kafka"
    else
      echec "Nouveau pseudo absent du catalogue après ${ATTENTE_KAFKA} s (Kafka, outbox de clients ou écoute du catalogue en panne ? obtenu : '${AFFICHE}')"
    fi

    # Remise en état : pseudo d'origine et article retiré
    code_http -X PUT "${AUTH_V[@]}" -H 'Content-Type: application/json' \
      -d "{\"pseudo\":\"$PSEUDO_ORIGINE\",\"langue\":\"fr\"}" "$GATEWAY_URL/api/clients/me" >/dev/null
    code_http -X DELETE "${AUTH_V[@]}" "$GATEWAY_URL/api/catalogue/articles/$ARTICLE_ID" >/dev/null
  fi
fi

# -----------------------------------------------------------------------------
echo
if [ "$ECHECS" -eq 0 ]; then
  printf '\033[32mTous les tests de bout en bout sont passés.\033[0m\n'
else
  printf '\033[31m%d test(s) en échec.\033[0m\n' "$ECHECS"
fi
exit "$ECHECS"
