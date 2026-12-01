#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
K8S_DIR="${ROOT_DIR}/k8s"

command -v helm >/dev/null 2>&1 || { echo "Helm est requis."; exit 1; }
command -v kubectl >/dev/null 2>&1 || { echo "kubectl est requis."; exit 1; }

kubectl apply -f "${K8S_DIR}/namespace.yaml"

if ! kubectl -n monitoring get secret grafana-admin >/dev/null 2>&1; then
  GRAFANA_ADMIN_PASSWORD="${GRAFANA_ADMIN_PASSWORD:-$(openssl rand -base64 24)}"
  kubectl -n monitoring create secret generic grafana-admin \
    --from-literal=admin-user="${GRAFANA_ADMIN_USER:-admin}" \
    --from-literal=admin-password="${GRAFANA_ADMIN_PASSWORD}"
  echo "Identifiants Grafana créés dans le secret monitoring/grafana-admin."
fi

helm repo add prometheus-community https://prometheus-community.github.io/helm-charts >/dev/null
helm repo add grafana https://grafana.github.io/helm-charts >/dev/null
helm repo update >/dev/null

helm upgrade --install kube-prometheus-stack prometheus-community/kube-prometheus-stack \
  --namespace monitoring \
  --create-namespace \
  --values "${K8S_DIR}/monitoring/values-kube-prometheus-stack.yaml" \
  --wait

helm upgrade --install loki grafana/loki \
  --namespace monitoring \
  --values "${K8S_DIR}/monitoring/values-loki.yaml" \
  --wait

helm upgrade --install tempo grafana/tempo \
  --namespace monitoring \
  --values "${K8S_DIR}/monitoring/values-tempo.yaml" \
  --wait

helm upgrade --install alloy grafana/alloy \
  --namespace monitoring \
  --values "${K8S_DIR}/monitoring/values-alloy.yaml" \
  --wait

kubectl apply -f "${K8S_DIR}/monitoring/servicemonitors.yaml"
kubectl apply -f "${K8S_DIR}/monitoring/prometheus-rules.yaml"
kubectl apply -f "${K8S_DIR}/monitoring/dashboards/dashboards-configmap.yaml"
kubectl apply -f "${K8S_DIR}/monitoring/grafana-ingress.yaml"

kubectl -n monitoring rollout status deployment/kube-prometheus-stack-grafana --timeout=5m
echo "Monitoring déployé."