#!/usr/bin/env bash
# =============================================================================
# Crée les secrets de Collector.shop dans le cluster Kubernetes : mots de passe
# aléatoires et certificat HTTPS (mkcert). Rien n'est écrit dans le dépôt ni affiché.
#
# Usage (depuis la racine du dépôt) :  ./scripts/k8s-secrets.sh
#
# Un secret déjà présent n'est JAMAIS remplacé : les mots de passe de PostgreSQL
# sont figés dans la base à son premier démarrage. Seules les clés manquantes
# (nouveau service) y sont ajoutées. Pour repartir de zéro :
#   kubectl delete namespace collector   (supprime aussi les données)
# Exception : le certificat est refait s'il ne couvre pas toutes les adresses.
# =============================================================================
set -euo pipefail

RACINE="$(cd "$(dirname "$0")/.." && pwd)"

# Adresses servies en HTTPS par l'Ingress
HOTES=(collector.local api.collector.local auth.collector.local grafana.collector.local)

# Mot de passe alphanumérique (pas de caractère spécial : sans risque dans une URL JDBC ou du SQL)
gen() { openssl rand -base64 48 | tr -dc 'A-Za-z0-9' | head -c 32; }

# create_secret <namespace> <nom> <clé=valeur>... : si le secret existe déjà, ses
# valeurs sont conservées et seules les clés absentes sont ajoutées
create_secret() {
  local ns="$1" nom="$2"; shift 2
  if kubectl get secret "$nom" -n "$ns" >/dev/null 2>&1; then
    local paire cle ajouts=0
    for paire in "$@"; do
      cle="${paire%%=*}"
      if [ -z "$(kubectl get secret "$nom" -n "$ns" -o jsonpath="{.data.${cle}}")" ]; then
        kubectl patch secret "$nom" -n "$ns" --type merge \
          -p "{\"data\":{\"${cle}\":\"$(printf '%s' "${paire#*=}" | base64 -w0)\"}}" >/dev/null
        echo "+ secret ${ns}/${nom} : clé ${cle} ajoutée"
        ajouts=1
      fi
    done
    [ "$ajouts" = 1 ] || echo "= secret ${ns}/${nom} : déjà présent, conservé"
    return
  fi
  local args=()
  for paire in "$@"; do args+=("--from-literal=${paire}"); done
  kubectl create secret generic "$nom" -n "$ns" "${args[@]}" >/dev/null
  kubectl label secret "$nom" -n "$ns" app.kubernetes.io/part-of=collector >/dev/null
  echo "+ secret ${ns}/${nom} : créé"
}

# Les espaces de noms doivent exister avant leurs secrets
kubectl apply -f "$RACINE/k8s/namespace.yaml" -f "$RACINE/k8s/monitoring/namespace.yaml" >/dev/null

# --- Application ---------------------------------------------------------------
create_secret collector postgres-credentials \
  "POSTGRES_USER=postgres" \
  "POSTGRES_PASSWORD=$(gen)" \
  "KEYCLOAK_DB_PASSWORD=$(gen)" \
  "CLIENTS_DB_PASSWORD=$(gen)" \
  "CATALOGUE_DB_PASSWORD=$(gen)"

create_secret collector keycloak-admin \
  "username=admin" \
  "password=$(gen)"

# --- Supervision ---------------------------------------------------------------
create_secret monitoring grafana-admin \
  "admin-user=admin" \
  "admin-password=$(gen)"

# --- Certificat HTTPS ----------------------------------------------------------
# Signé par l'autorité locale de mkcert (reconnue par le navigateur après
# « mkcert -install »). Même certificat dans les deux espaces de noms (un Ingress ne
# lit que les secrets du sien). Fichiers temporaires supprimés aussitôt.

# Le certificat existant couvre-t-il toutes les adresses ?
certificat_complet() {
  local ns="$1" sans
  sans=$(kubectl get secret collector-tls -n "$ns" -o jsonpath='{.data.tls\.crt}' 2>/dev/null \
    | base64 -d 2>/dev/null | openssl x509 -noout -ext subjectAltName 2>/dev/null) || return 1
  for h in "${HOTES[@]}"; do grep -q "DNS:${h}\b" <<<"$sans" || return 1; done
}

if certificat_complet collector && certificat_complet monitoring; then
  echo "= secret collector-tls : déjà présent, conservé"
elif ! command -v mkcert >/dev/null 2>&1; then
  echo "! secret collector-tls : mkcert absent, HTTPS impossible (voir k8s/README.md)" >&2
  exit 1
else
  tmp=$(mktemp -d); trap 'rm -rf "$tmp"' EXIT
  mkcert -cert-file "$tmp/tls.crt" -key-file "$tmp/tls.key" "${HOTES[@]}" >/dev/null 2>&1
  for ns in collector monitoring; do
    kubectl create secret tls collector-tls -n "$ns" \
      --cert="$tmp/tls.crt" --key="$tmp/tls.key" --dry-run=client -o yaml | kubectl apply -f - >/dev/null
    kubectl label secret collector-tls -n "$ns" app.kubernetes.io/part-of=collector --overwrite >/dev/null
  done
  echo "+ secret collector-tls : créé (certificat mkcert : ${HOTES[*]})"
fi

echo
echo "Mots de passe (utilisateur admin) :"
echo "  Keycloak : kubectl get secret keycloak-admin -n collector -o jsonpath='{.data.password}' | base64 -d; echo"
echo "  Grafana  : kubectl get secret grafana-admin -n monitoring -o jsonpath='{.data.admin-password}' | base64 -d; echo"
