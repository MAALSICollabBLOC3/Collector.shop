#!/usr/bin/env bash
# =============================================================================
# Déploiement de la stack de monitoring Collector.shop sur minikube.
#
# C'est la seule commande à lancer. Elle passe ses arguments au Makefile de
# k8s/monitoring/, qui contient toute la logique (charts Helm, versions figées,
# ServiceMonitors, alertes, dashboards, Headlamp).
#
# Usage (depuis n'importe quel dossier) :
#   ./scripts/deploy-monitoring.sh                    # déploiement complet
#   ./scripts/deploy-monitoring.sh grafana            # accès à Grafana (port-forward)
#   ./scripts/deploy-monitoring.sh install-headlamp   # Headlamp en plus
#   ./scripts/deploy-monitoring.sh help               # liste des cibles
#
# Le mot de passe admin de Grafana est généré au premier déploiement et affiché
# à la fin ; `./scripts/deploy-monitoring.sh credentials` le réaffiche.
#
# Prérequis : make, docker, kubectl (helm et minikube : cible install-tools).
# =============================================================================
set -euo pipefail

MONITORING_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/../k8s/monitoring" && pwd)"

command -v make >/dev/null || { echo "ERREUR : 'make' est introuvable (Debian/Ubuntu : sudo apt install make)." >&2; exit 1; }

# Sans argument : déploiement complet.
[ "$#" -eq 0 ] && set -- deploy

exec make --no-print-directory -C "$MONITORING_DIR" "$@"
