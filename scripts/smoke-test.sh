#!/usr/bin/env bash
# =============================================================================
# Test de bout en bout du MVP Collector.shop (« smoke test »).
# Vérifie que les composants fonctionnent ENSEMBLE : front, Keycloak, gateway,
# services clients et catalogue, base de données.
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
REPO_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
ENV_FILE="${ENV_FILE:-$REPO_DIR/docker/.env}"
PARTENAIRE_ID="${PUBLICITE_PARTNER_ID:-collector-demo}"
PARTENAIRE_CLE="${PUBLICITE_PARTNER_API_KEY:-}"
if [ -z "$PARTENAIRE_CLE" ] && [ -f "$ENV_FILE" ]; then
  PARTENAIRE_CLE="$(sed -n 's/^PUBLICITE_PARTNER_API_KEY=//p' "$ENV_FILE" | tail -n 1)"
fi
# Délai max par appel : large, car juste après le démarrage (et sur les machines
# de la CI, plus lentes) les premiers appels peuvent prendre plusieurs secondes.
DELAI="${DELAI:-30}"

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
verifier "Gateway en bonne santé"   "200" "$(code_http "$GATEWAY_URL/actuator/health")"
verifier "Keycloak : realm collector publié" "200" \
  "$(code_http "$KEYCLOAK_URL/realms/collector/.well-known/openid-configuration")"
verifier "Front : page d'accueil servie" "200" "$(code_http "$FRONT_URL/")"
verifier "Front : route Angular /profil servie (application monopage)" "200" "$(code_http "$FRONT_URL/profil")"

CONFIG=$(curl -s --max-time "$DELAI" "$FRONT_URL/config.json")
verifier "Front : config.json pointe vers la gateway" "$GATEWAY_URL/api" "$(jq -r '.apiUrl // empty' <<<"$CONFIG")"

# En-têtes lus d'abord : "curl | grep -q" avec pipefail échoue au hasard
# (grep s'arrête au premier résultat, curl reçoit SIGPIPE et sort en erreur 23).
ENTETES_FRONT="$(curl -s -D - -o /dev/null --max-time "$DELAI" "$FRONT_URL/")"
if grep -qi '^content-security-policy:' <<<"$ENTETES_FRONT"; then
  ok "Front : en-tête Content-Security-Policy présent"
else
  echec "Front : en-tête Content-Security-Policy absent"
fi

# -----------------------------------------------------------------------------
titre "2. Sécurité de l'API"
verifier "Sans token : refusé par la gateway" "401" "$(code_http "$GATEWAY_URL/api/clients/me")"
verifier "Chat protégé sans token" "401" "$(code_http "$GATEWAY_URL/api/chat/conversations")"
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
AUTH=()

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
  verifier "Sans consentement : jeton publicitaire refusé" "403" \
    "$(code_http -X POST "${AUTH[@]}" "$GATEWAY_URL/api/clients/me/jeton-publicite")"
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
  fi
  verifier "Annonce avec un numéro de téléphone : refusée" "400" \
    "$(code_http -X POST "${AUTH_V[@]}" -H 'Content-Type: application/json' \
        -d '{"titre":"Air Max","description":"Appelez le 06 12 34 56 78","prixCentimes":1000,"categorie":"baskets","etat":"NEUF"}' \
        "$GATEWAY_URL/api/catalogue/articles")"
  if [ -z "$PARTENAIRE_CLE" ]; then
    echec "Clé partenaire PUBLICITE_PARTNER_API_KEY absente du fichier .env"
  else
    verifier "Centres d'intérêt préparés pour le ciblage" "200" \
      "$(code_http -X PUT "${AUTH[@]}" -H 'Content-Type: application/json' \
          -d '{"interets":["baskets"]}' "$GATEWAY_URL/api/clients/me/interets")"
    verifier "Consentement publicitaire enregistré explicitement" "200" \
      "$(code_http -X PUT "${AUTH[@]}" -H 'Content-Type: application/json' \
          -d '{"autorise":true}' "$GATEWAY_URL/api/clients/me/consentement-publicite")"

    JETON_AUDIENCE="$(curl -s --max-time "$DELAI" -X POST "${AUTH[@]}" \
      "$GATEWAY_URL/api/clients/me/jeton-publicite" | jq -r '.jeton // empty')"
    if [ -z "$JETON_AUDIENCE" ]; then
      echec "Jeton d'audience créé après consentement"
    else
      ok "Jeton d'audience créé après consentement"
      REPONSE_PUB="$(curl -s --max-time "$DELAI" \
        -H "X-Partner-Key: $PARTENAIRE_CLE" \
        -H "X-Collector-Audience-Token: $JETON_AUDIENCE" \
        "$GATEWAY_URL/api/publicite/partenaires/$PARTENAIRE_ID/annonces?limite=3")"
      verifier "Le partenaire reçoit des annonces ciblées" "CENTRES_INTERET" \
        "$(jq -r '.modeCiblage // empty' <<<"$REPONSE_PUB")"
      verifier "L'article mis en vente est proposé au partenaire" "$ARTICLE_ID" \
        "$(jq -r --arg id "$ARTICLE_ID" '.annonces[]? | select(.articleId == $id) | .articleId' <<<"$REPONSE_PUB" | head -n 1)"
      ENTETES_PUB="$(curl -s -D - -o /dev/null --max-time "$DELAI" \
        -H "X-Partner-Key: $PARTENAIRE_CLE" \
        -H "X-Collector-Audience-Token: $JETON_AUDIENCE" \
        "$GATEWAY_URL/api/publicite/partenaires/$PARTENAIRE_ID/annonces?limite=3")"
      if grep -qi '^cache-control:.*no-store' <<<"$ENTETES_PUB"; then
        ok "Réponse partenaire non mise en cache"
      else
        echec "Réponse partenaire sans no-store"
      fi
    fi

    verifier "Retrait du consentement publicitaire" "200" \
      "$(code_http -X PUT "${AUTH[@]}" -H 'Content-Type: application/json' \
          -d '{"autorise":false}' "$GATEWAY_URL/api/clients/me/consentement-publicite")"
    verifier "Après retrait : nouveau jeton refusé" "403" \
      "$(code_http -X POST "${AUTH[@]}" "$GATEWAY_URL/api/clients/me/jeton-publicite")"
  fi

  # ---------------------------------------------------------------------------
  # Chat acheteur-vendeur : les deux identités viennent de Keycloak/Catalogue,
  # jamais d'un sellerId fourni par le navigateur.
  # ---------------------------------------------------------------------------
  if [ -n "${ARTICLE_ID:-}" ] && [ -n "${TOKEN:-}" ]; then
    # Le service Chat exige un double-submit CSRF : récupérer le token JSON
    # puis renvoyer cookie + en-tête, comme le frontend Angular.
    CHAT_CSRF_TOKEN=$(curl -s --max-time "$DELAI" "$GATEWAY_URL/api/chat/csrf" | jq -r '.token // empty')
    if [ -z "$CHAT_CSRF_TOKEN" ]; then
      echec "Obtention du jeton CSRF Chat"
    else
      CHAT_AUTH=("${AUTH[@]}" -H "Cookie: XSRF-TOKEN=$CHAT_CSRF_TOKEN" -H "X-XSRF-TOKEN: $CHAT_CSRF_TOKEN")
      CHAT_AUTH_V=("${AUTH_V[@]}" -H "Cookie: XSRF-TOKEN=$CHAT_CSRF_TOKEN" -H "X-XSRF-TOKEN: $CHAT_CSRF_TOKEN")

    verifier "Un vendeur ne peut pas initier une conversation" "403" \
      "$(code_http -X POST "${CHAT_AUTH_V[@]}" -H 'Content-Type: application/json' \
          -d "{\"articleId\":\"$ARTICLE_ID\"}" "$GATEWAY_URL/api/chat/conversations")"

    verifier "Acheteur ouvre une conversation liée à l'article" "201" \
      "$(code_http -X POST "${CHAT_AUTH[@]}" -H 'Content-Type: application/json' \
          -d "{\"articleId\":\"$ARTICLE_ID\"}" "$GATEWAY_URL/api/chat/conversations")"
    CHAT_CONVERSATION_ID=$(curl -s --max-time "$DELAI" -X POST "${CHAT_AUTH[@]}" \
      -H 'Content-Type: application/json' -d "{\"articleId\":\"$ARTICLE_ID\"}" \
      "$GATEWAY_URL/api/chat/conversations" | jq -r '.id // empty')
    if [ -z "$CHAT_CONVERSATION_ID" ]; then
      echec "Identifiant de conversation retourné à l'acheteur"
    else
      CHAT_MESSAGE='{"content":"Bonjour, votre article est-il toujours disponible ?"}'
      verifier "Message normal accepté" "201" \
        "$(code_http -X POST "${CHAT_AUTH[@]}" -H 'Content-Type: application/json' \
            -d "$CHAT_MESSAGE" "$GATEWAY_URL/api/chat/conversations/$CHAT_CONVERSATION_ID/messages")"
      verifier "Message créé : compteur non lu du vendeur = 1" "1" \
        "$(curl -s --max-time "$DELAI" "${AUTH_V[@]}" \
            "$GATEWAY_URL/api/chat/unread-count" | jq -r '.count // -1')"
      CHAT_PII='{"content":"Contactez-moi à test [at] example [dot] fr ou au 06 12 34 56 78"}'
      verifier "Email et téléphone obfusqués bloqués (422)" "422" \
        "$(code_http -X POST "${CHAT_AUTH[@]}" -H 'Content-Type: application/json' \
            -d "$CHAT_PII" "$GATEWAY_URL/api/chat/conversations/$CHAT_CONVERSATION_ID/messages")"
      CHAT_HISTORY=$(curl -s --max-time "$DELAI" "${AUTH_V[@]}" \
        "$GATEWAY_URL/api/chat/conversations/$CHAT_CONVERSATION_ID/messages")
      verifier "Historique accessible au vendeur" "Bonjour, votre article est-il toujours disponible ?" \
        "$(jq -r '.messages[0].content // empty' <<<"$CHAT_HISTORY")"
      verifier "Message PII refusé non persisté" "1" \
        "$(jq -r '.messages | length' <<<"$CHAT_HISTORY")"
      verifier "Lecture par le vendeur remet les non-lus à zéro" "0" \
        "$(curl -s --max-time "$DELAI" "${AUTH_V[@]}" \
            "$GATEWAY_URL/api/chat/unread-count" | jq -r '.count // -1')"
      if grep -Eqi 'test[[:space:]]*@|06[[:space:].-]*12[[:space:].-]*34' <<<"$CHAT_HISTORY"; then
        echec "Le contenu personnel bloqué est absent de l'historique"
      else
        ok "Le contenu personnel bloqué est absent de l'historique"
      fi
    fi
    fi
  else
    echec "Parcours Chat ignoré : acheteur ou article de test indisponible"
  fi

  if [ -n "${ARTICLE_ID:-}" ]; then
    verifier "Article retiré par son vendeur" "204" \
      "$(code_http -X DELETE "${AUTH_V[@]}" "$GATEWAY_URL/api/catalogue/articles/$ARTICLE_ID")"
    verifier "Article retiré : plus visible du public" "404" \
      "$(code_http "$GATEWAY_URL/api/catalogue/articles/$ARTICLE_ID")"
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
