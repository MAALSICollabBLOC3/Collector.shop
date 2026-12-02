# =============================================================================
#  Stack de monitoring Collector.shop (kube-prometheus-stack sur minikube)
# =============================================================================
#
#  Déploiement complet en une commande :
#
#      GRAFANA_ADMIN_PASSWORD='mon-mot-de-passe' make deploy
#
#  Puis accès aux interfaces (une commande par terminal) :
#
#      make grafana       -> http://localhost:3000
#      make prometheus    -> http://localhost:9090
#      make alertmanager  -> http://localhost:9093
#
#  Le Makefile fonctionne depuis n'importe quel dossier :
#      make -C k8s/monitoring deploy
#
#  `make help` liste toutes les cibles disponibles.
# =============================================================================

# Toutes les étapes d'une recette s'exécutent dans un seul shell, qui s'arrête
# à la première erreur (y compris dans un pipe).
SHELL         := /bin/bash
.SHELLFLAGS   := -eu -o pipefail -c
.ONESHELL:
.DEFAULT_GOAL := help

# -----------------------------------------------------------------------------
#  Paramètres (surchargeables : `make deploy NAMESPACE=autre`)
# -----------------------------------------------------------------------------

# Dossier du Makefile : les chemins des fichiers de valeurs partent de là,
# quel que soit le dossier depuis lequel on lance `make`.
MONITORING_DIR := $(dir $(abspath $(lastword $(MAKEFILE_LIST))))

NAMESPACE      ?= monitoring
RELEASE        ?= monitoring
CHART          ?= prometheus-community/kube-prometheus-stack
VALUES         ?= $(MONITORING_DIR)values-kube-prometheus-stack.yaml

# Helm repository du chart
HELM_REPO_NAME ?= prometheus-community
HELM_REPO_URL  ?= https://prometheus-community.github.io/helm-charts

# Secret contenant les identifiants admin de Grafana. Le fichier de valeurs
# y fait référence (grafana.admin.existingSecret).
GRAFANA_SECRET     ?= grafana-admin
GRAFANA_ADMIN_USER ?= admin
# GRAFANA_ADMIN_PASSWORD se passe en variable d'environnement : il n'a pas de
# valeur par défaut, pour qu'aucun mot de passe ne soit écrit dans le dépôt.

# Driver minikube et délai d'attente de `helm --wait`
MINIKUBE_DRIVER ?= docker
HELM_TIMEOUT    ?= 10m

# Ports locaux utilisés par le port-forward
GRAFANA_PORT      ?= 3000
PROMETHEUS_PORT   ?= 9090
ALERTMANAGER_PORT ?= 9093

# Noms des services créés par le chart (préfixés par le nom de la release)
SVC_GRAFANA      := $(RELEASE)-grafana
SVC_PROMETHEUS   := $(RELEASE)-kube-prometheus-prometheus
SVC_ALERTMANAGER := $(RELEASE)-kube-prometheus-alertmanager

.PHONY: help install-tools check-tools minikube namespace helm-repo secret \
        install deploy status grafana prometheus alertmanager credentials \
        uninstall clean-legacy

# -----------------------------------------------------------------------------
#  Aide
# -----------------------------------------------------------------------------

## Affiche la liste des cibles disponibles
help:
	@echo "Cibles disponibles :"
	@awk '/^## /{desc=substr($$0,4); next} /^[a-zA-Z_-]+:/{if(desc){split($$1,t,":"); printf "  \033[36m%-15s\033[0m %s\n", t[1], desc}; desc=""}' $(MAKEFILE_LIST)
	@echo
	@echo "Déploiement complet : GRAFANA_ADMIN_PASSWORD='...' make deploy"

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
			echo "ERREUR : '$$tool' est introuvable. Lancez 'make install-tools' (docker et kubectl s'installent à part)."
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

## Ajoute (ou met à jour) le dépôt Helm prometheus-community
helm-repo:
	helm repo add $(HELM_REPO_NAME) $(HELM_REPO_URL) --force-update
	helm repo update $(HELM_REPO_NAME)

## Crée le secret admin Grafana à partir de GRAFANA_ADMIN_PASSWORD
# - Mot de passe fourni : le secret est créé, ou mis à jour s'il existe.
# - Pas de mot de passe et secret déjà présent : on garde le secret existant.
# - Pas de mot de passe et pas de secret : erreur, le déploiement s'arrête.
secret: namespace
	@if [ -n "$${GRAFANA_ADMIN_PASSWORD:-}" ]; then
		kubectl -n $(NAMESPACE) create secret generic $(GRAFANA_SECRET) \
			--from-literal=admin-user='$(GRAFANA_ADMIN_USER)' \
			--from-literal=admin-password="$$GRAFANA_ADMIN_PASSWORD" \
			--dry-run=client -o yaml | kubectl apply -f -
	elif kubectl -n $(NAMESPACE) get secret $(GRAFANA_SECRET) >/dev/null 2>&1; then
		echo "Secret '$(GRAFANA_SECRET)' déjà présent : conservé tel quel."
	else
		echo "ERREUR : le secret '$(GRAFANA_SECRET)' n'existe pas encore."
		echo "Relancez avec : GRAFANA_ADMIN_PASSWORD='...' make deploy"
		exit 1
	fi

## Installe ou met à jour la release kube-prometheus-stack
install: helm-repo secret
	helm upgrade --install $(RELEASE) $(CHART) \
		--namespace $(NAMESPACE) \
		--values $(VALUES) \
		--wait --timeout $(HELM_TIMEOUT)

## Déploie toute la stack : minikube, namespace, dépôt Helm, secret, chart
deploy: minikube install status
	@echo
	@echo "Stack déployée. Accès : 'make grafana', 'make prometheus' ou 'make alertmanager'."

# -----------------------------------------------------------------------------
#  Accès aux interfaces (port-forward, Ctrl+C pour arrêter)
# -----------------------------------------------------------------------------

## Port-forward Grafana sur http://localhost:3000
grafana:
	@echo "Grafana : http://localhost:$(GRAFANA_PORT)  (identifiants : make credentials)"
	kubectl -n $(NAMESPACE) port-forward svc/$(SVC_GRAFANA) $(GRAFANA_PORT):80

## Port-forward Prometheus sur http://localhost:9090
prometheus:
	@echo "Prometheus : http://localhost:$(PROMETHEUS_PORT)"
	kubectl -n $(NAMESPACE) port-forward svc/$(SVC_PROMETHEUS) $(PROMETHEUS_PORT):9090

## Port-forward Alertmanager sur http://localhost:9093
alertmanager:
	@echo "Alertmanager : http://localhost:$(ALERTMANAGER_PORT)"
	kubectl -n $(NAMESPACE) port-forward svc/$(SVC_ALERTMANAGER) $(ALERTMANAGER_PORT):9093

## Affiche les identifiants admin de Grafana stockés dans le secret
credentials:
	@echo "user     : $$(kubectl -n $(NAMESPACE) get secret $(GRAFANA_SECRET) -o jsonpath='{.data.admin-user}' | base64 -d)"
	@echo "password : $$(kubectl -n $(NAMESPACE) get secret $(GRAFANA_SECRET) -o jsonpath='{.data.admin-password}' | base64 -d)"

# -----------------------------------------------------------------------------
#  Suivi et nettoyage
# -----------------------------------------------------------------------------

## Affiche l'état de la release, des pods et des services
status:
	helm -n $(NAMESPACE) status $(RELEASE) | head -n 6
	kubectl -n $(NAMESPACE) get pods,svc

## Désinstalle la release (le namespace et le secret sont conservés)
# Les volumes Prometheus et Grafana restent aussi en place.
# Pour tout effacer : kubectl delete namespace monitoring
uninstall:
	helm uninstall $(RELEASE) --namespace $(NAMESPACE)

## Supprime l'ancienne release 'prometheus' (chart prometheus seul), qui fait doublon
clean-legacy:
	if helm -n $(NAMESPACE) status prometheus >/dev/null 2>&1; then
		helm uninstall prometheus --namespace $(NAMESPACE)
	else
		echo "Aucune ancienne release 'prometheus' dans '$(NAMESPACE)'."
	fi
