#!/usr/bin/env bash
# =============================================================================
# Test de bout en bout du MVP Collector.shop (« smoke test »).
# Vérifie que les composants fonctionnent ENSEMBLE : front, Keycloak, gateway,
# service clients et base de données.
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
TOKEN=$(curl -s --max-time "$DELAI" -X POST "$KEYCLOAK_URL/realms/collector/protocol/openid-connect/token" \
  -d client_id=collector-dev-cli -d grant_type=password \
  --data-urlencode "username=$UTILISATEUR" --data-urlencode "password=$MOT_DE_PASSE" | jq -r '.access_token // empty')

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
echo
if [ "$ECHECS" -eq 0 ]; then
  printf '\033[32mTous les tests de bout en bout sont passés.\033[0m\n'
else
  printf '\033[31m%d test(s) en échec.\033[0m\n' "$ECHECS"
fi
exit "$ECHECS"
