#!/usr/bin/env bash
# =============================================================================
# Installe (ou met à jour) la supervision de Collector.shop dans le cluster :
#   - kube-prometheus-stack : Prometheus, Alertmanager, Grafana
#   - Loki (stockage des journaux) et Alloy (collecte des journaux des pods)
#   - ce qui est propre à Collector : k8s/monitoring/ (ServiceMonitors, alertes,
#     tableau de bord)
#
# Usage (depuis la racine du dépôt, après ./scripts/k8s-secrets.sh) :
#   ./scripts/k8s-monitoring.sh
# Relançable sans risque : chaque chart est mis à jour s'il est déjà installé.
# =============================================================================
set -euo pipefail

RACINE="$(cd "$(dirname "$0")/.." && pwd)"
NS=monitoring

# Versions fixées : une mise à jour est un choix explicite, jamais une surprise
VERSION_KUBE_PROMETHEUS_STACK=94.4.2
VERSION_LOKI=7.7.0
VERSION_ALLOY=1.16.0

kubectl get secret grafana-admin -n "$NS" >/dev/null 2>&1 \
  || { echo "! secret grafana-admin absent : lancer d'abord ./scripts/k8s-secrets.sh" >&2; exit 1; }

# Alloy suit les journaux de tous les pods : chaque suivi consomme une « instance
# inotify » du noyau. La limite par défaut (128) est vite atteinte et des journaux
# manquent alors dans Loki (« too many open files »). Minikube partage le noyau de la
# machine (ou de la VM Docker Desktop) : on relève la limite à travers lui.
# Réglage non permanent (perdu au redémarrage de la machine) : relancer ce script.
if command -v minikube >/dev/null 2>&1 && minikube status >/dev/null 2>&1; then
  echo "== Limite inotify du noyau : 512"
  minikube ssh -- sudo sysctl -q -w fs.inotify.max_user_instances=512
fi

echo "== Dépôts Helm"
helm repo add prometheus-community https://prometheus-community.github.io/helm-charts >/dev/null
helm repo add grafana https://grafana.github.io/helm-charts >/dev/null
helm repo update prometheus-community grafana >/dev/null

# installer <nom> <chart> <version> <fichier de valeurs>
installer() {
  echo "== $1 ($2 $3)"
  helm upgrade --install "$1" "$2" --version "$3" --namespace "$NS" \
    --values "$RACINE/k8s/monitoring/$4" --wait --timeout 10m >/dev/null
}

installer kube-prometheus-stack prometheus-community/kube-prometheus-stack \
  "$VERSION_KUBE_PROMETHEUS_STACK" values-kube-prometheus-stack.yaml
installer loki grafana/loki "$VERSION_LOKI" values-loki.yaml
installer alloy grafana/alloy "$VERSION_ALLOY" values-alloy.yaml

echo "== Supervision de Collector (k8s/monitoring/)"
kubectl apply -k "$RACINE/k8s/monitoring/" >/dev/null

echo
kubectl get pods -n "$NS"
echo
echo "Grafana : https://grafana.collector.local (utilisateur admin)"
echo "  mot de passe : kubectl get secret grafana-admin -n $NS -o jsonpath='{.data.admin-password}' | base64 -d; echo"
