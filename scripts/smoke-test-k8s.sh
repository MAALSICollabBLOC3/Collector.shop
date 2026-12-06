#!/usr/bin/env bash
# Smoke test runtime Minikube. À exécuter après le déploiement, le tunnel et
# l'export de la CA locale. Aucun token ni mot de passe n'est affiché.
set -euo pipefail

BASE_URL="${BASE_URL:-https://collector.localhost}"
AUTH_URL="${AUTH_URL:-https://auth.collector.localhost}"
CA_CERT="${CA_CERT:-k8s/securite/collector-local-ca.crt}"
TIMEOUT="${TIMEOUT:-15}"
ECHECS=0

ok() { printf '✔ %s\n' "$1"; }
echec() { printf '✘ %s\n' "$1" >&2; ECHECS=$((ECHECS + 1)); }
assert_status() {
  local description="$1" attendu="$2" obtenu="$3"
  if [[ "$attendu" == "$obtenu" ]]; then ok "$description ($obtenu)"; else echec "$description : attendu $attendu, reçu $obtenu"; fi
}
http_code() {
  curl --silent --show-error --output /dev/null --write-out '%{http_code}' \
    --connect-timeout "$TIMEOUT" --max-time "$TIMEOUT" --cacert "$CA_CERT" "$@"
}
header_value() {
  local headers="$1" nom="$2"
  awk -v nom="$nom" 'BEGIN{IGNORECASE=1} index($0, nom ":")==1 {sub(/^[^:]*:[[:space:]]*/, ""); gsub("\r",""); print; exit}' <<<"$headers"
}
exit_if_missing() {
  command -v "$1" >/dev/null 2>&1 || { echo "Outil requis manquant : $1" >&2; exit 2; }
}
exit_if_missing curl
exit_if_missing jq

if ! command -v minikube >/dev/null 2>&1 || ! minikube status >/dev/null 2>&1; then
  echo "Minikube doit être démarré avant le smoke test." >&2; exit 2
fi
if [[ ! -s "$CA_CERT" ]]; then
  echo "CA absente : exécuter make -C k8s/securite export-ca." >&2; exit 2
fi

echo "1. TLS et en-têtes"
REDIRECT_HEADERS="$(mktemp)"
trap 'rm -f "$REDIRECT_HEADERS"' EXIT
HTTP_CODE="$(curl --silent --show-error --output /dev/null --dump-header "$REDIRECT_HEADERS" \
  --connect-timeout "$TIMEOUT" --max-time "$TIMEOUT" --write-out '%{http_code}' \
  "http://collector.localhost" || true)"
if [[ "$HTTP_CODE" == "301" || "$HTTP_CODE" == "308" ]]; then ok "HTTP redirigé vers HTTPS ($HTTP_CODE)"; else echec "Redirection HTTP vers HTTPS attendue (301/308), reçue $HTTP_CODE"; fi
if grep -Eiq '^location:[[:space:]]*https://' "$REDIRECT_HEADERS"; then ok "En-tête Location HTTPS présent"; else echec "En-tête Location HTTPS absent"; fi

HEADERS="$(curl --silent --show-error --head --connect-timeout "$TIMEOUT" --max-time "$TIMEOUT" \
  --cacert "$CA_CERT" "$BASE_URL/" 2>/dev/null || true)"
for entete in strict-transport-security x-content-type-options x-frame-options referrer-policy content-security-policy; do
  if grep -Eiq "^$entete:" <<<"$HEADERS"; then ok "En-tête $entete présent"; else echec "En-tête $entete absent sur le frontend"; fi
done

echo
echo "2. Routes et authentification"
assert_status "Profil Clients sans token refusé" "401" "$(http_code "$BASE_URL/api/clients/me" || true)"
assert_status "Chat sans token refusé" "401" "$(http_code "$BASE_URL/api/chat/conversations" || true)"
assert_status "Catalogue public disponible" "200" "$(http_code "$BASE_URL/api/catalogue/categories" || true)"
assert_status "API partenaire publicite protégée par sa clé" "401" "$(http_code "$BASE_URL/api/publicite/partenaires/collector-demo/annonces" || true)"
assert_status "Écriture Catalogue sans token refusée" "401" "$(http_code -X POST -H 'Content-Type: application/json' -d '{}' "$BASE_URL/api/catalogue/articles" || true)"

# JWT factice signé avec une signature invalide, fabriqué à l'exécution.
b64url() { printf '%s' "$1" | base64 | tr -d '=\n' | tr '/+' '_-'; }
FAUX_TOKEN="$(b64url '{"alg":"RS256","typ":"JWT"}').$(b64url '{"sub":"smoke-test-invalid"}').$(b64url 'signature-invalide')"
assert_status "JWT falsifié refusé par Clients" "401" "$(http_code -H "Authorization: Bearer $FAUX_TOKEN" "$BASE_URL/api/clients/me" || true)"

echo
echo "3. CORS"
CORS_HEADERS="$(mktemp)"
trap 'rm -f "$REDIRECT_HEADERS" "$CORS_HEADERS"' EXIT
CORS_STATUS="$(curl --silent --show-error --output /dev/null --dump-header "$CORS_HEADERS" \
  --connect-timeout "$TIMEOUT" --max-time "$TIMEOUT" --cacert "$CA_CERT" \
  -X OPTIONS -H 'Origin: https://collector.localhost' \
  -H 'Access-Control-Request-Method: GET' -H 'Access-Control-Request-Headers: authorization' \
  --write-out '%{http_code}' "$BASE_URL/api/clients/me" || true)"
if [[ "$CORS_STATUS" == "200" || "$CORS_STATUS" == "204" ]]; then ok "Preflight CORS front autorisé ($CORS_STATUS)"; else echec "Preflight CORS front refusé ($CORS_STATUS)"; fi
if grep -Eiq '^access-control-allow-origin:[[:space:]]*https://collector\.localhost' "$CORS_HEADERS"; then ok "CORS autorise uniquement l'origine frontend"; else echec "En-tête Access-Control-Allow-Origin attendu absent"; fi

UNKNOWN_CORS_HEADERS="$(mktemp)"
trap 'rm -f "$REDIRECT_HEADERS" "$CORS_HEADERS" "$UNKNOWN_CORS_HEADERS"' EXIT
curl --silent --show-error --output /dev/null --dump-header "$UNKNOWN_CORS_HEADERS" \
  --connect-timeout "$TIMEOUT" --max-time "$TIMEOUT" --cacert "$CA_CERT" -X OPTIONS \
  -H 'Origin: https://untrusted.invalid' -H 'Access-Control-Request-Method: GET' \
  "$BASE_URL/api/clients/me" || true
if grep -Eiq '^access-control-allow-origin:' "$UNKNOWN_CORS_HEADERS"; then
  echec "Une origine non autorisée a reçu Access-Control-Allow-Origin"
else
  ok "Aucun Access-Control-Allow-Origin accordé à une origine non autorisée"
fi

echo
echo "4. Chemins d'administration non publiés"
assert_status "Administration Keycloak non routée" "404" "$(http_code "$AUTH_URL/admin" || true)"
ACTUATOR_HEADERS="$(curl --silent --show-error --head --connect-timeout "$TIMEOUT" --max-time "$TIMEOUT" \
  --cacert "$CA_CERT" "$BASE_URL/actuator/health" 2>/dev/null || true)"
if grep -Eiq '^content-type:[[:space:]]*text/html' <<<"$ACTUATOR_HEADERS"; then
  ok "Chemin Actuator renvoyé au frontend, pas au endpoint Actuator"
else
  echec "Le chemin Actuator doit être non publié et ne pas retourner une réponse Actuator"
fi

# Les parcours avec rôles nécessitent des comptes de démonstration déjà créés dans Keycloak.
AUTH_VARS=(K8S_SMOKE_BUYER_USERNAME K8S_SMOKE_BUYER_PASSWORD K8S_SMOKE_SELLER_USERNAME K8S_SMOKE_SELLER_PASSWORD)
present=0
for variable in "${AUTH_VARS[@]}"; do
  if [[ -n "${!variable:-}" ]]; then present=$((present + 1)); fi
done
if [[ "$present" -ne 0 && "$present" -ne 4 ]]; then
  echec "Pour les tests de rôles, fournir les 4 variables K8S_SMOKE_* ou aucune"
elif [[ "$present" -eq 4 ]]; then
  echo
  echo "5. Parcours authentifiés Keycloak"
  token() {
    curl --silent --show-error --fail --connect-timeout "$TIMEOUT" --max-time "$TIMEOUT" \
      -X POST "$AUTH_URL/realms/collector/protocol/openid-connect/token" \
      -d client_id=collector-dev-cli -d grant_type=password \
      --data-urlencode "username=$1" --data-urlencode "password=$2" | jq -r '.access_token // empty'
  }
  BUYER_TOKEN="$(token "$K8S_SMOKE_BUYER_USERNAME" "$K8S_SMOKE_BUYER_PASSWORD" || true)"
  SELLER_TOKEN="$(token "$K8S_SMOKE_SELLER_USERNAME" "$K8S_SMOKE_SELLER_PASSWORD" || true)"
  if [[ -z "$BUYER_TOKEN" || -z "$SELLER_TOKEN" ]]; then
    echec "Impossible d'obtenir les tokens Keycloak pour les comptes de test"
  else
    assert_status "Acheteur : lecture de son profil" "200" "$(http_code -H "Authorization: Bearer $BUYER_TOKEN" "$BASE_URL/api/clients/me" || true)"
    assert_status "Acheteur : ne peut pas accéder à l'espace vendeur" "403" "$(http_code -H "Authorization: Bearer $BUYER_TOKEN" "$BASE_URL/api/catalogue/mes-articles" || true)"
    assert_status "Vendeur : lecture de ses articles" "200" "$(http_code -H "Authorization: Bearer $SELLER_TOKEN" "$BASE_URL/api/catalogue/mes-articles" || true)"
  fi
else
  echo "Tests acheteur/vendeur ignorés : les 4 variables K8S_SMOKE_* ne sont pas définies."
fi

if [[ "$ECHECS" -gt 0 ]]; then
  echo "$ECHECS contrôle(s) runtime en échec." >&2
  exit 1
fi
echo "Tous les contrôles runtime exécutés sont passés."
