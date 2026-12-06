# =============================================================================
#  Stack de monitoring Collector.shop sur minikube
# =============================================================================
#
#  Composants déployés (tous dans le namespace "monitoring") :
#    - kube-prometheus-stack : Prometheus (métriques), Grafana, Alertmanager
#    - Loki                  : stockage et recherche des logs
#    - Alloy                 : agent qui collecte les logs des pods -> Loki
#
#  Ce Makefile n'est pas lancé directement : le point d'entrée est le script
#  scripts/deploy-monitoring.sh, qui lui transmet ses arguments.
#
#  Déploiement complet (le mot de passe admin de Grafana est généré au premier
#  déploiement et affiché à la fin) :
#
#      ./scripts/deploy-monitoring.sh
#
#  Puis accès aux interfaces (une commande par terminal) :
#
#      ./scripts/deploy-monitoring.sh grafana       -> http://localhost:3000
#      ./scripts/deploy-monitoring.sh prometheus    -> http://localhost:9090
#      ./scripts/deploy-monitoring.sh alertmanager  -> http://localhost:9093
#
#  `./scripts/deploy-monitoring.sh help` liste toutes les cibles disponibles.
# =============================================================================

# Toutes les étapes d'une recette s'exécutent dans un seul shell, qui s'arrête
# à la première erreur (y compris dans un pipe).
SHELL         := /bin/bash
.SHELLFLAGS   := -eu -o pipefail -c
.ONESHELL:
.DEFAULT_GOAL := help

# -----------------------------------------------------------------------------
#  Paramètres (surchargeables : `./scripts/deploy-monitoring.sh deploy NAMESPACE=autre`)
# -----------------------------------------------------------------------------

# Dossier du Makefile : les chemins des fichiers de valeurs partent de là,
# quel que soit le dossier depuis lequel on lance `make`.
MONITORING_DIR := $(dir $(abspath $(lastword $(MAKEFILE_LIST))))
REPO_ROOT := $(abspath $(MONITORING_DIR)/../..)
GATEWAY_CHART := $(REPO_ROOT)/k8s/charts/gateway
TRAEFIK_CHART ?= oci://ghcr.io/traefik/helm/traefik
TRAEFIK_VERSION ?= 43.1.0

NAMESPACE ?= monitoring

# Dépôts Helm
PROM_REPO_NAME    ?= prometheus-community
PROM_REPO_URL     ?= https://prometheus-community.github.io/helm-charts
GRAFANA_REPO_NAME ?= grafana
GRAFANA_REPO_URL  ?= https://grafana.github.io/helm-charts

# kube-prometheus-stack (Prometheus, Grafana, Alertmanager)
PROM_RELEASE ?= monitoring
PROM_CHART   ?= $(PROM_REPO_NAME)/kube-prometheus-stack
PROM_VALUES  ?= $(MONITORING_DIR)values-kube-prometheus-stack.yaml

# Loki (logs). Le nom de release "loki" donne le service
# loki.monitoring.svc:3100, utilisé par Alloy et par la datasource Grafana.
LOKI_RELEASE ?= loki
LOKI_CHART   ?= $(GRAFANA_REPO_NAME)/loki
LOKI_VALUES  ?= $(MONITORING_DIR)values-loki.yaml

# Alloy (agent de collecte des logs)
ALLOY_RELEASE ?= alloy
ALLOY_CHART   ?= $(GRAFANA_REPO_NAME)/alloy
ALLOY_VALUES  ?= $(MONITORING_DIR)values-alloy.yaml

# Headlamp (interface web Kubernetes, vue Map = cartographie du cluster).
# Installé dans kube-system, à part de la stack de monitoring.
HEADLAMP_REPO_NAME ?= headlamp
HEADLAMP_REPO_URL  ?= https://kubernetes-sigs.github.io/headlamp/
HEADLAMP_RELEASE   ?= headlamp
HEADLAMP_CHART     ?= $(HEADLAMP_REPO_NAME)/headlamp
HEADLAMP_NAMESPACE ?= kube-system
# Durée de validité du jeton de connexion (cible headlamp-token)
HEADLAMP_TOKEN_DURATION ?= 8h

# Versions figées des charts, pour qu'un même dépôt installe toujours la même
# stack. Pour monter de version : lire les notes de version du chart (les CRD
# de kube-prometheus-stack ne sont pas mises à jour par Helm), lister les
# versions avec `helm search repo <chart> --versions`, modifier la ligne,
# tester sur minikube, commiter.
# Essai ponctuel : ./scripts/deploy-monitoring.sh deploy LOKI_VERSION=x.y.z (vide = dernière version).
PROM_VERSION     ?= 94.4.0
LOKI_VERSION     ?= 7.7.0
ALLOY_VERSION    ?= 1.16.0
HEADLAMP_VERSION ?= 0.46.0

# Secret contenant les identifiants admin de Grafana. Le fichier de valeurs
# y fait référence (grafana.admin.existingSecret).
GRAFANA_SECRET     ?= grafana-admin
GRAFANA_ADMIN_USER ?= admin
# Le mot de passe n'est jamais écrit dans le dépôt : il est généré au premier
# déploiement (cible secret). GRAFANA_ADMIN_PASSWORD, en variable
# d'environnement, permet d'en imposer un.

# Driver minikube et délai d'attente de `helm --wait`
MINIKUBE_DRIVER ?= docker
HELM_TIMEOUT    ?= 10m

# Ports locaux utilisés par le port-forward
GRAFANA_PORT      ?= 3000
PROMETHEUS_PORT   ?= 9090
ALERTMANAGER_PORT ?= 9093
ALLOY_PORT        ?= 12345
HEADLAMP_PORT     ?= 4466

# Noms des services créés par kube-prometheus-stack (préfixés par la release)
SVC_GRAFANA      := $(PROM_RELEASE)-grafana
SVC_PROMETHEUS   := $(PROM_RELEASE)-kube-prometheus-prometheus
SVC_ALERTMANAGER := $(PROM_RELEASE)-kube-prometheus-alertmanager

# Commande de l'utilisateur, citée dans les messages
RUN := ./scripts/deploy-monitoring.sh

# Options communes à tous les `helm upgrade --install`
HELM_INSTALL := helm upgrade --install --namespace $(NAMESPACE) --wait --timeout $(HELM_TIMEOUT)

.PHONY: help install-tools check-tools minikube namespace helm-repo secret \
        install-prometheus install-loki install-alloy servicemonitors gateway-servicemonitor traefik-servicemonitor rules dashboards install deploy status \
        grafana prometheus alertmanager alloy-ui credentials uninstall clean-legacy \
        install-headlamp headlamp headlamp-token uninstall-headlamp

# -----------------------------------------------------------------------------
#  Aide
# -----------------------------------------------------------------------------

## Affiche la liste des cibles disponibles
help:
	@echo "Cibles disponibles :"
	@awk '/^## /{desc=substr($$0,4); next} /^[a-zA-Z_-]+:/{if(desc){split($$1,t,":"); printf "  \033[36m%-19s\033[0m %s\n", t[1], desc}; desc=""}' $(MAKEFILE_LIST)
	@echo
	@echo "Déploiement complet : $(RUN)  (sans argument)"

# -----------------------------------------------------------------------------
#  Prérequis
# -----------------------------------------------------------------------------

## Installe helm et minikube (une seule fois par machine, demande sudo)
install-tools:
	# Helm 3, via le script d'installation officiel
	command -v helm >/dev/null || curl -fsSL https://raw.githubusercontent.com/helm/helm/main/scripts/get-helm-3 | bash
	# Minikube, binaire Linux amd64 installé dans /usr/local/bin
	if ! command -v minikube >/dev/null; then
		tmp=$$(mktemp -d)
		curl -fsSL -o "$$tmp/minikube" https://storage.googleapis.com/minikube/releases/latest/minikube-linux-amd64
		sudo install "$$tmp/minikube" /usr/local/bin/minikube
		rm -rf "$$tmp"
	fi
	$(MAKE) --no-print-directory check-tools

## Vérifie que docker, kubectl, minikube et helm sont installés
check-tools:
	@for tool in docker kubectl minikube helm; do
		if ! command -v $$tool >/dev/null; then
			echo "ERREUR : '$$tool' est introuvable. Lancez '$(RUN) install-tools' (docker et kubectl s'installent à part)."
			exit 1
		fi
	done
	@echo "Outils présents : docker, kubectl, minikube, helm."

# -----------------------------------------------------------------------------
#  Étapes du déploiement (chacune peut être relancée sans risque)
# -----------------------------------------------------------------------------

## Démarre minikube s'il ne tourne pas déjà
minikube: check-tools
	if minikube status >/dev/null 2>&1; then
		echo "minikube tourne déjà."
	else
		minikube start --driver=$(MINIKUBE_DRIVER)
	fi

## Crée le namespace de monitoring (sans erreur s'il existe déjà)
namespace:
	kubectl create namespace $(NAMESPACE) --dry-run=client -o yaml | kubectl apply -f -

## Ajoute (ou met à jour) les dépôts Helm prometheus-community et grafana
helm-repo:
	helm repo add $(PROM_REPO_NAME) $(PROM_REPO_URL) --force-update
	helm repo add $(GRAFANA_REPO_NAME) $(GRAFANA_REPO_URL) --force-update
	helm repo update $(PROM_REPO_NAME) $(GRAFANA_REPO_NAME)

## Crée le secret admin Grafana (mot de passe généré s'il n'existe pas encore)
# - GRAFANA_ADMIN_PASSWORD fourni : le secret est créé, ou mis à jour.
# - Secret déjà présent : il est conservé, le mot de passe ne change pas.
# - Sinon : un mot de passe aléatoire est généré (affiché à la fin du deploy).
secret: namespace
	@if [ -n "$${GRAFANA_ADMIN_PASSWORD:-}" ]; then
		password="$$GRAFANA_ADMIN_PASSWORD"
	elif kubectl -n $(NAMESPACE) get secret $(GRAFANA_SECRET) >/dev/null 2>&1; then
		echo "Secret '$(GRAFANA_SECRET)' déjà présent : conservé tel quel."
		exit 0
	else
		password=$$(head -c 24 /dev/urandom | base64 | tr -d '+/=')
		echo "Secret '$(GRAFANA_SECRET)' absent : mot de passe admin Grafana généré."
	fi
	kubectl -n $(NAMESPACE) create secret generic $(GRAFANA_SECRET) \
		--from-literal=admin-user='$(GRAFANA_ADMIN_USER)' \
		--from-literal=admin-password="$$password" \
		--dry-run=client -o yaml | kubectl apply -f -

## Installe ou met à jour kube-prometheus-stack (Prometheus, Grafana, Alertmanager)
install-prometheus: helm-repo secret
	$(HELM_INSTALL) $(PROM_RELEASE) $(PROM_CHART) \
		--values $(PROM_VALUES) $(if $(PROM_VERSION),--version $(PROM_VERSION))

## Installe ou met à jour Loki (stockage des logs)
install-loki: helm-repo namespace
	$(HELM_INSTALL) $(LOKI_RELEASE) $(LOKI_CHART) \
		--values $(LOKI_VALUES) $(if $(LOKI_VERSION),--version $(LOKI_VERSION))

## Installe ou met à jour Alloy (collecte des logs des pods vers Loki)
# Dépend de kube-prometheus-stack pour le CRD ServiceMonitor, et de Loki
# comme destination des logs.
install-alloy: install-prometheus install-loki
	$(HELM_INSTALL) $(ALLOY_RELEASE) $(ALLOY_CHART) \
		--values $(ALLOY_VALUES) $(if $(ALLOY_VERSION),--version $(ALLOY_VERSION))

## Applique les ServiceMonitors des services de l'application (servicemonitors.yaml)
# Le CRD ServiceMonitor est installé par kube-prometheus-stack, d'où la dépendance.
servicemonitors: install-prometheus
	kubectl apply -f $(MONITORING_DIR)servicemonitors.yaml
	$(MAKE) --no-print-directory gateway-servicemonitor traefik-servicemonitor

## Active le ServiceMonitor optionnel du chart Gateway après installation du CRD
gateway-servicemonitor:
	kubectl wait --for=condition=Established --timeout=300s crd/servicemonitors.monitoring.coreos.com
	helm upgrade --install gateway $(GATEWAY_CHART) --namespace collector --reuse-values \
		--set serviceMonitor.enabled=true --set serviceMonitor.namespace=$(NAMESPACE) \
		--wait --timeout $(HELM_TIMEOUT)

## Active le ServiceMonitor Traefik après installation du CRD Prometheus Operator
traefik-servicemonitor:
	kubectl wait --for=condition=Established --timeout=300s crd/servicemonitors.monitoring.coreos.com
	helm upgrade --install traefik $(TRAEFIK_CHART) --version $(TRAEFIK_VERSION) \
		--namespace traefik --reuse-values \
		--set metrics.prometheus.serviceMonitor.enabled=true \
		--set metrics.prometheus.serviceMonitor.namespace=$(NAMESPACE) \
		--set-string 'metrics.prometheus.serviceMonitor.namespaceSelector.matchNames[0]=traefik' \
		--wait --timeout $(HELM_TIMEOUT)

## Applique les règles d'alerte de l'application (prometheus-rules.yaml)
rules: install-prometheus
	kubectl apply -f $(MONITORING_DIR)prometheus-rules.yaml

## Charge les dashboards Grafana (dossier dashboards/) sous forme de ConfigMaps
# --server-side : les JSON des dashboards dépassent la taille maximale de
# l'annotation qu'utiliserait un `kubectl apply` classique.
dashboards: install-prometheus
	kubectl apply --server-side --force-conflicts -k $(MONITORING_DIR)dashboards

## Installe ou met à jour les releases, ServiceMonitors, règles d'alerte et dashboards
install: install-prometheus install-loki install-alloy servicemonitors rules dashboards

## Déploie toute la stack : minikube, namespace, dépôts, secret, puis les 3 charts
deploy: minikube install status
	@echo
	@echo "Stack déployée."
	@echo
	@echo "Identifiants Grafana :"
	@$(MAKE) --no-print-directory credentials
	@echo
	@echo "Accès (une commande par terminal) :"
	@echo "  $(RUN) grafana       # http://localhost:$(GRAFANA_PORT)  (logs : Explore > Loki)"
	@echo "  $(RUN) prometheus    # http://localhost:$(PROMETHEUS_PORT)"
	@echo "  $(RUN) alertmanager  # http://localhost:$(ALERTMANAGER_PORT)"

# -----------------------------------------------------------------------------
#  Accès aux interfaces (port-forward, Ctrl+C pour arrêter)
# -----------------------------------------------------------------------------

## Port-forward Grafana sur http://localhost:3000
grafana:
	@echo "Grafana : http://localhost:$(GRAFANA_PORT)  (identifiants : $(RUN) credentials)"
	kubectl -n $(NAMESPACE) port-forward svc/$(SVC_GRAFANA) $(GRAFANA_PORT):80

## Port-forward Prometheus sur http://localhost:9090
prometheus:
	@echo "Prometheus : http://localhost:$(PROMETHEUS_PORT)"
	kubectl -n $(NAMESPACE) port-forward svc/$(SVC_PROMETHEUS) $(PROMETHEUS_PORT):9090

## Port-forward Alertmanager sur http://localhost:9093
alertmanager:
	@echo "Alertmanager : http://localhost:$(ALERTMANAGER_PORT)"
	kubectl -n $(NAMESPACE) port-forward svc/$(SVC_ALERTMANAGER) $(ALERTMANAGER_PORT):9093

## Port-forward de l'interface de debug d'Alloy sur http://localhost:12345
alloy-ui:
	@echo "Alloy : http://localhost:$(ALLOY_PORT)"
	kubectl -n $(NAMESPACE) port-forward svc/$(ALLOY_RELEASE) $(ALLOY_PORT):12345

## Affiche les identifiants admin de Grafana stockés dans le secret
credentials:
	@echo "  utilisateur  : $$(kubectl -n $(NAMESPACE) get secret $(GRAFANA_SECRET) -o jsonpath='{.data.admin-user}' | base64 -d)"
	@echo "  mot de passe : $$(kubectl -n $(NAMESPACE) get secret $(GRAFANA_SECRET) -o jsonpath='{.data.admin-password}' | base64 -d)"

# -----------------------------------------------------------------------------
#  Headlamp : cartographie dynamique du cluster (vue Map)
# -----------------------------------------------------------------------------
#  Le chart crée le compte de service "headlamp" lié à cluster-admin : le jeton
#  donne tous les droits sur le cluster. Réservé au minikube local.

## Installe ou met à jour Headlamp (interface web Kubernetes, dans kube-system)
install-headlamp: minikube
	helm repo add $(HEADLAMP_REPO_NAME) $(HEADLAMP_REPO_URL) --force-update
	helm repo update $(HEADLAMP_REPO_NAME)
	helm upgrade --install $(HEADLAMP_RELEASE) $(HEADLAMP_CHART) \
		--namespace $(HEADLAMP_NAMESPACE) --wait --timeout $(HELM_TIMEOUT) \
		$(if $(HEADLAMP_VERSION),--version $(HEADLAMP_VERSION))
	@echo
	@echo "Headlamp installé."
	@echo
	@echo "Jeton de connexion (valable $(HEADLAMP_TOKEN_DURATION)) :"
	@$(MAKE) --no-print-directory headlamp-token
	@echo
	@echo "Accès : '$(RUN) headlamp' (affiche aussi un nouveau jeton), puis menu Map."

## Affiche un jeton de connexion Headlamp (validité : HEADLAMP_TOKEN_DURATION)
headlamp-token:
	@kubectl -n $(HEADLAMP_NAMESPACE) create token $(HEADLAMP_RELEASE) --duration=$(HEADLAMP_TOKEN_DURATION)
	@echo

## Affiche un jeton de connexion, puis port-forward Headlamp sur http://localhost:4466
headlamp:
	@echo "Jeton de connexion (valable $(HEADLAMP_TOKEN_DURATION)) :"
	@$(MAKE) --no-print-directory headlamp-token
	@echo
	@echo "Headlamp : http://localhost:$(HEADLAMP_PORT)  (coller le jeton ci-dessus, puis menu Map)"
	kubectl -n $(HEADLAMP_NAMESPACE) port-forward svc/$(HEADLAMP_RELEASE) $(HEADLAMP_PORT):80

## Désinstalle Headlamp
uninstall-headlamp:
	if helm -n $(HEADLAMP_NAMESPACE) status $(HEADLAMP_RELEASE) >/dev/null 2>&1; then
		helm uninstall $(HEADLAMP_RELEASE) --namespace $(HEADLAMP_NAMESPACE)
	else
		echo "Aucune release '$(HEADLAMP_RELEASE)' dans '$(HEADLAMP_NAMESPACE)'."
	fi

# -----------------------------------------------------------------------------
#  Suivi et nettoyage
# -----------------------------------------------------------------------------

## Affiche les releases Helm, les pods et les services du namespace
status:
	helm -n $(NAMESPACE) list
	kubectl -n $(NAMESPACE) get pods,svc

## Désinstalle les 3 releases (le namespace, le secret et les volumes restent)
# Pour tout effacer, données comprises : kubectl delete namespace monitoring
uninstall:
	for release in $(ALLOY_RELEASE) $(LOKI_RELEASE) $(PROM_RELEASE); do
		if helm -n $(NAMESPACE) status $$release >/dev/null 2>&1; then
			helm uninstall $$release --namespace $(NAMESPACE)
		fi
	done

## Supprime l'ancienne release 'prometheus' (chart prometheus seul), qui fait doublon
clean-legacy:
	if helm -n $(NAMESPACE) status prometheus >/dev/null 2>&1; then
		helm uninstall prometheus --namespace $(NAMESPACE)
	else
		echo "Aucune ancienne release 'prometheus' dans '$(NAMESPACE)'."
	fi
