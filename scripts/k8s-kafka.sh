#!/usr/bin/env bash
# =============================================================================
# Installe (ou met à jour) l'opérateur Strimzi, qui fait tourner Kafka dans le
# cluster. Le cluster Kafka et ses topics sont ensuite décrits dans k8s/kafka/
# et déployés avec le reste de l'application (kubectl apply -k k8s/).
#
# Usage (depuis la racine du dépôt, avant kubectl apply -k k8s/) :
#   ./scripts/k8s-kafka.sh
# Relançable sans risque : le chart est mis à jour s'il est déjà installé.
# =============================================================================
set -euo pipefail

RACINE="$(cd "$(dirname "$0")/.." && pwd)"
NS=strimzi

# Version fixée : une mise à jour est un choix explicite, jamais une surprise.
# Attention : Helm n'installe les CRD (types Kafka, KafkaTopic…) qu'à la première
# installation. Pour changer de version, appliquer aussi les CRD de la nouvelle :
#   https://github.com/strimzi/strimzi-kafka-operator/releases
VERSION_STRIMZI=1.3.1

# L'opérateur reçoit ses droits dans l'espace de noms qu'il surveille : il doit exister
kubectl apply -f "$RACINE/k8s/namespace.yaml" >/dev/null

echo "== Dépôt Helm"
helm repo add strimzi https://strimzi.io/charts/ >/dev/null
helm repo update strimzi >/dev/null

echo "== Opérateur Strimzi ($VERSION_STRIMZI)"
helm upgrade --install strimzi strimzi/strimzi-kafka-operator --version "$VERSION_STRIMZI" \
  --namespace "$NS" --create-namespace \
  --values "$RACINE/k8s/kafka/values-strimzi.yaml" --wait --timeout 5m >/dev/null

kubectl get pods -n "$NS"
echo
echo "Ensuite : kubectl apply -k k8s/   (crée le cluster Kafka « collector » et ses topics)"
