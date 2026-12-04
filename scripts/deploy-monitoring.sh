#!/usr/bin/env bash
# =============================================================================
# Déploiement de la stack de monitoring Collector.shop sur minikube.
#
# Composants (namespace "monitoring") :
#   - kube-prometheus-stack : Prometheus, Grafana, Alertmanager
#   - Loki                  : stockage des logs
#   - Alloy                 : collecte des logs des pods -> Loki
#   - ServiceMonitors, règles d'alerte et dashboards Grafana du projet
# En option (--headlamp) : Headlamp, cartographie du cluster (namespace kube-system).
#
# Usage :
#   GRAFANA_ADMIN_PASSWORD='...' ./scripts/deploy-monitoring.sh [options]
#
# Options :
#   --headlamp   installe aussi Headlamp
#   --dry-run    simule tout (helm --dry-run, kubectl --dry-run=server) sans rien modifier
#   -h, --help   affiche cette aide
#
# Le mot de passe Grafana n'est requis qu'au premier déploiement : ensuite, le
# secret existant est conservé. Toutes les étapes peuvent être relancées sans risque.
#
# Équivalent de `make -C k8s/monitoring deploy` (+ `install-headlamp`), pour les
# machines sans make. Les deux lisent les mêmes fichiers de k8s/monitoring/ :
# toute nouvelle étape doit être ajoutée aux deux.
#
# Prérequis : bash, docker, kubectl, minikube, helm.
# =============================================================================
set -euo pipefail

RACINE="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
MONITORING_DIR="$RACINE/k8s/monitoring"

# --- Paramètres (surchargeables par variable d'environnement) ----------------
NAMESPACE="${NAMESPACE:-monitoring}"
MINIKUBE_DRIVER="${MINIKUBE_DRIVER:-docker}"
HELM_TIMEOUT="${HELM_TIMEOUT:-10m}"

PROM_RELEASE="${PROM_RELEASE:-monitoring}"
LOKI_RELEASE="${LOKI_RELEASE:-loki}"
ALLOY_RELEASE="${ALLOY_RELEASE:-alloy}"
HEADLAMP_RELEASE="${HEADLAMP_RELEASE:-headlamp}"
HEADLAMP_NAMESPACE="${HEADLAMP_NAMESPACE:-kube-system}"

# Versions figées des charts, lues dans k8s/monitoring/versions.conf (source
# unique partagée avec le Makefile). Une variable déjà définie dans
# l'environnement l'emporte : LOKI_VERSION=x.y.z ./scripts/deploy-monitoring.sh
# (une valeur vide installe la dernière version du chart).
FICHIER_VERSIONS="$MONITORING_DIR/versions.conf"
[ -f "$FICHIER_VERSIONS" ] || { echo "Fichier introuvable : $FICHIER_VERSIONS" >&2; exit 1; }
while IFS='=' read -r nom valeur; do
  [[ "$nom" =~ ^[A-Z_]+_VERSION$ ]] || continue   # ignore commentaires et lignes vides
  [ -n "${!nom+x}" ] || printf -v "$nom" '%s' "$valeur"
done < "$FICHIER_VERSIONS"
for nom in PROM_VERSION LOKI_VERSION ALLOY_VERSION HEADLAMP_VERSION; do
  [ -n "${!nom+x}" ] || { echo "$nom absent de $FICHIER_VERSIONS" >&2; exit 1; }
done

GRAFANA_SECRET="${GRAFANA_SECRET:-grafana-admin}"
GRAFANA_ADMIN_USER="${GRAFANA_ADMIN_USER:-admin}"

# --- Options -----------------------------------------------------------------
AVEC_HEADLAMP=0
DRY_RUN=0
for arg in "$@"; do
  case "$arg" in
    --headlamp) AVEC_HEADLAMP=1 ;;
    --dry-run)  DRY_RUN=1 ;;
    -h|--help)  sed -n '3,27p' "${BASH_SOURCE[0]}" | sed 's/^# \{0,1\}//'; exit 0 ;;
    *) echo "Option inconnue : $arg (voir --help)" >&2; exit 2 ;;
  esac
done

# --- Affichage ---------------------------------------------------------------
titre() { printf '\n\033[1m%s\033[0m\n' "$1"; }
ok()    { printf '  \033[32m✔\033[0m %s\n' "$1"; }
info()  { printf '  %s\n' "$1"; }
erreur() { printf '\033[31mERREUR :\033[0m %s\n' "$1" >&2; exit 1; }

# En mode --dry-run, helm et kubectl simulent les changements sans les appliquer.
HELM_DRY=(); KUBECTL_DRY=()
if [ "$DRY_RUN" = 1 ]; then
  HELM_DRY=(--dry-run)
  KUBECTL_DRY=(--dry-run=server)
fi

# helm_install <release> <chart> <namespace> <version> [options helm...]
helm_install() {
  local release="$1" chart="$2" ns="$3" version="$4"; shift 4
  local args=(upgrade --install "$release" "$chart" --namespace "$ns" --wait --timeout "$HELM_TIMEOUT")
  [ -n "$version" ] && args+=(--version "$version")
  helm "${args[@]}" "$@" "${HELM_DRY[@]}" >/dev/null
  ok "$release ($chart ${version:-dernière version}) dans '$ns'"
}

# =============================================================================
titre "1. Prérequis"
for outil in docker kubectl minikube helm; do
  command -v "$outil" >/dev/null || erreur "'$outil' est introuvable (helm et minikube : make -C k8s/monitoring install-tools)."
done
ok "docker, kubectl, minikube, helm présents"
[ "$DRY_RUN" = 1 ] && info "Mode --dry-run : rien ne sera modifié."

# =============================================================================
titre "2. Cluster minikube"
if minikube status >/dev/null 2>&1; then
  ok "minikube tourne déjà"
elif [ "$DRY_RUN" = 1 ]; then
  erreur "minikube est arrêté : le mode --dry-run a besoin du cluster pour simuler."
else
  minikube start --driver="$MINIKUBE_DRIVER"
  ok "minikube démarré"
fi
kubectl config use-context minikube >/dev/null
ok "contexte kubectl : minikube"

# =============================================================================
titre "3. Namespace, dépôts Helm et secret Grafana"
kubectl create namespace "$NAMESPACE" --dry-run=client -o yaml \
  | kubectl apply "${KUBECTL_DRY[@]}" -f - >/dev/null
ok "namespace '$NAMESPACE'"

helm repo add prometheus-community https://prometheus-community.github.io/helm-charts --force-update >/dev/null
helm repo add grafana https://grafana.github.io/helm-charts --force-update >/dev/null
depots=(prometheus-community grafana)
if [ "$AVEC_HEADLAMP" = 1 ]; then
  helm repo add headlamp https://kubernetes-sigs.github.io/headlamp/ --force-update >/dev/null
  depots+=(headlamp)
fi
helm repo update "${depots[@]}" >/dev/null
ok "dépôts Helm à jour : ${depots[*]}"

# Mot de passe fourni : secret créé ou mis à jour. Sinon, on garde l'existant.
if [ -n "${GRAFANA_ADMIN_PASSWORD:-}" ]; then
  kubectl -n "$NAMESPACE" create secret generic "$GRAFANA_SECRET" \
    --from-literal=admin-user="$GRAFANA_ADMIN_USER" \
    --from-literal=admin-password="$GRAFANA_ADMIN_PASSWORD" \
    --dry-run=client -o yaml | kubectl apply "${KUBECTL_DRY[@]}" -f - >/dev/null
  ok "secret '$GRAFANA_SECRET' créé ou mis à jour"
elif kubectl -n "$NAMESPACE" get secret "$GRAFANA_SECRET" >/dev/null 2>&1; then
  ok "secret '$GRAFANA_SECRET' déjà présent : conservé"
else
  erreur "le secret '$GRAFANA_SECRET' n'existe pas. Relancez avec : GRAFANA_ADMIN_PASSWORD='...' $0"
fi

# =============================================================================
titre "4. Charts Helm (peut prendre plusieurs minutes)"
helm_install "$PROM_RELEASE"  prometheus-community/kube-prometheus-stack "$NAMESPACE" "$PROM_VERSION" \
  --values "$MONITORING_DIR/values-kube-prometheus-stack.yaml"
helm_install "$LOKI_RELEASE"  grafana/loki  "$NAMESPACE" "$LOKI_VERSION" \
  --values "$MONITORING_DIR/values-loki.yaml"
# Alloy après kube-prometheus-stack (CRD ServiceMonitor) et Loki (destination des logs)
helm_install "$ALLOY_RELEASE" grafana/alloy "$NAMESPACE" "$ALLOY_VERSION" \
  --values "$MONITORING_DIR/values-alloy.yaml"

# =============================================================================
titre "5. ServiceMonitors, règles d'alerte et dashboards"
kubectl apply "${KUBECTL_DRY[@]}" -f "$MONITORING_DIR/servicemonitors.yaml" >/dev/null
ok "ServiceMonitors (servicemonitors.yaml)"
kubectl apply "${KUBECTL_DRY[@]}" -f "$MONITORING_DIR/prometheus-rules.yaml" >/dev/null
ok "règles d'alerte (prometheus-rules.yaml)"
# --server-side : les JSON des dashboards dépassent la taille maximale de
# l'annotation qu'utiliserait un `kubectl apply` classique.
kubectl apply "${KUBECTL_DRY[@]}" --server-side --force-conflicts -k "$MONITORING_DIR/dashboards" >/dev/null
ok "dashboards Grafana (dashboards/)"

# =============================================================================
if [ "$AVEC_HEADLAMP" = 1 ]; then
  titre "6. Headlamp (cartographie du cluster)"
  helm_install "$HEADLAMP_RELEASE" headlamp/headlamp "$HEADLAMP_NAMESPACE" "$HEADLAMP_VERSION"
fi

# =============================================================================
titre "État du namespace '$NAMESPACE'"
helm -n "$NAMESPACE" list
kubectl -n "$NAMESPACE" get pods

titre "Accès (une commande par terminal)"
info "Grafana      : kubectl -n $NAMESPACE port-forward svc/$PROM_RELEASE-grafana 3000:80                        -> http://localhost:3000"
info "Prometheus   : kubectl -n $NAMESPACE port-forward svc/$PROM_RELEASE-kube-prometheus-prometheus 9090:9090    -> http://localhost:9090"
info "Alertmanager : kubectl -n $NAMESPACE port-forward svc/$PROM_RELEASE-kube-prometheus-alertmanager 9093:9093  -> http://localhost:9093"
info "Identifiants Grafana : kubectl -n $NAMESPACE get secret $GRAFANA_SECRET -o jsonpath='{.data.admin-password}' | base64 -d"
if [ "$AVEC_HEADLAMP" = 1 ]; then
  info "Headlamp     : kubectl -n $HEADLAMP_NAMESPACE port-forward svc/$HEADLAMP_RELEASE 4466:80  -> http://localhost:4466"
  info "Jeton        : kubectl -n $HEADLAMP_NAMESPACE create token $HEADLAMP_RELEASE --duration=8h"
fi
info "(Avec make : make -C k8s/monitoring grafana | prometheus | alertmanager | headlamp)"
[ "$DRY_RUN" = 1 ] && printf '\n\033[33mSimulation terminée : aucun changement appliqué.\033[0m\n'
exit 0
