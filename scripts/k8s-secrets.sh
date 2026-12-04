#!/usr/bin/env bash
# =============================================================================
# Crée les secrets de Collector.shop dans le cluster Kubernetes : mots de passe
# aléatoires et certificat HTTPS (mkcert). Rien n'est écrit dans le dépôt ni affiché.
#
# Usage (depuis la racine du dépôt) :  ./scripts/k8s-secrets.sh
#
# Un secret déjà présent n'est JAMAIS remplacé : les mots de passe de PostgreSQL
# sont figés dans la base à son premier démarrage. Pour repartir de zéro :
#   kubectl delete namespace collector   (supprime aussi les données)
# =============================================================================
set -euo pipefail

NAMESPACE="${NAMESPACE:-collector}"

# Mot de passe alphanumérique (pas de caractère spécial : sans risque dans une URL JDBC ou du SQL)
gen() { openssl rand -base64 48 | tr -dc 'A-Za-z0-9' | head -c 32; }

# create_secret <nom> <clé=valeur>... : ne fait rien si le secret existe déjà
create_secret() {
  local nom="$1"; shift
  if kubectl get secret "$nom" -n "$NAMESPACE" >/dev/null 2>&1; then
    echo "= secret ${nom} : déjà présent, conservé"
    return
  fi
  local args=()
  for paire in "$@"; do args+=("--from-literal=${paire}"); done
  kubectl create secret generic "$nom" -n "$NAMESPACE" "${args[@]}" >/dev/null
  kubectl label secret "$nom" -n "$NAMESPACE" app.kubernetes.io/part-of=collector >/dev/null
  echo "+ secret ${nom} : créé"
}

# L'espace de noms doit exister avant ses secrets (même définition que k8s/namespace.yaml)
kubectl apply -f "$(dirname "$0")/../k8s/namespace.yaml" >/dev/null

create_secret postgres-credentials \
  "POSTGRES_USER=postgres" \
  "POSTGRES_PASSWORD=$(gen)" \
  "KEYCLOAK_DB_PASSWORD=$(gen)" \
  "CLIENTS_DB_PASSWORD=$(gen)"

create_secret keycloak-admin \
  "username=admin" \
  "password=$(gen)"

# Certificat HTTPS des 3 adresses, signé par l'autorité locale de mkcert (reconnue par
# le navigateur après « mkcert -install »). La clé privée ne quitte pas le cluster :
# fichiers temporaires supprimés aussitôt.
if kubectl get secret collector-tls -n "$NAMESPACE" >/dev/null 2>&1; then
  echo "= secret collector-tls : déjà présent, conservé"
elif ! command -v mkcert >/dev/null 2>&1; then
  echo "! secret collector-tls : mkcert absent, HTTPS impossible (voir k8s/README.md)" >&2
  exit 1
else
  tmp=$(mktemp -d); trap 'rm -rf "$tmp"' EXIT
  mkcert -cert-file "$tmp/tls.crt" -key-file "$tmp/tls.key" \
    collector.local api.collector.local auth.collector.local >/dev/null 2>&1
  kubectl create secret tls collector-tls -n "$NAMESPACE" \
    --cert="$tmp/tls.crt" --key="$tmp/tls.key" >/dev/null
  kubectl label secret collector-tls -n "$NAMESPACE" app.kubernetes.io/part-of=collector >/dev/null
  echo "+ secret collector-tls : créé (certificat mkcert)"
fi

echo
echo "Mot de passe de la console Keycloak (utilisateur admin) :"
echo "  kubectl get secret keycloak-admin -n ${NAMESPACE} -o jsonpath='{.data.password}' | base64 -d; echo"
