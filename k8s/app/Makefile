# =============================================================================
#  Application Collector.shop sur minikube
# =============================================================================
#
#  Composants déployés (namespace "collector") : postgres, keycloak, clients,
#  gateway, frontend, + Ingress (collector.localhost, auth.collector.localhost).
#
#  Déploiement complet en une commande (depuis Git Bash sous Windows) :
#
#      make -C k8s/app deploy
#
#  Prérequis : docker/.env rempli (copie de docker/.env.example) et
#  `minikube tunnel` lancé dans un autre terminal (voir k8s/README.md).
#  `make help` liste les cibles.
# =============================================================================

SHELL         := /bin/bash
.SHELLFLAGS   := -eu -o pipefail -c
.ONESHELL:
.DEFAULT_GOAL := help

# -----------------------------------------------------------------------------
#  Paramètres (surchargeables : `make deploy NAMESPACE=autre`)
# -----------------------------------------------------------------------------

APP_DIR   := $(dir $(abspath $(lastword $(MAKEFILE_LIST))))
REPO_ROOT := $(abspath $(APP_DIR)/../..)

NAMESPACE ?= collector
ENV_FILE  ?= $(REPO_ROOT)/docker/.env

# Ressources de minikube (la stack de monitoring prend déjà ~2 Go)
MINIKUBE_DRIVER ?= docker
MINIKUBE_MEMORY ?= 8g
MINIKUBE_CPUS   ?= 4

# Délai d'attente des déploiements (Keycloak et la JVM démarrent lentement)
WAIT_TIMEOUT ?= 300s

KUBECTL := kubectl -n $(NAMESPACE)

.PHONY: help check-tools minikube namespace secrets config apply wait deploy \
        status logs urls restart uninstall

# -----------------------------------------------------------------------------
#  Aide
# -----------------------------------------------------------------------------

## Affiche la liste des cibles disponibles
help:
	@echo "Cibles disponibles :"
	@awk '/^## /{desc=substr($$0,4); next} /^[a-zA-Z_-]+:/{if(desc){split($$1,t,":"); printf "  \033[36m%-12s\033[0m %s\n", t[1], desc}; desc=""}' $(MAKEFILE_LIST)
	@echo
	@echo "Déploiement complet : make deploy   (puis 'minikube tunnel' dans un autre terminal)"

# -----------------------------------------------------------------------------
#  Prérequis
# -----------------------------------------------------------------------------

## Vérifie que docker, kubectl et minikube sont installés
check-tools:
	@for tool in docker kubectl minikube; do
		if ! command -v $$tool >/dev/null; then
			echo "ERREUR : '$$tool' est introuvable (voir k8s/README.md, Prérequis)."
			exit 1
		fi
	done

## Démarre minikube (s'il ne tourne pas déjà) et active les addons ingress et metrics-server
minikube: check-tools
	if minikube status >/dev/null 2>&1; then
		echo "minikube tourne déjà."
	else
		minikube start --driver=$(MINIKUBE_DRIVER) --memory $(MINIKUBE_MEMORY) --cpus $(MINIKUBE_CPUS)
	fi
	minikube addons enable ingress
	minikube addons enable metrics-server
	# Le webhook du contrôleur ingress doit répondre avant de créer des Ingress
	kubectl -n ingress-nginx wait --for=condition=ready pod -l app.kubernetes.io/component=controller --timeout=$(WAIT_TIMEOUT)

# -----------------------------------------------------------------------------
#  Étapes du déploiement (chacune peut être relancée sans risque)
# -----------------------------------------------------------------------------

## Crée le namespace de l'application
namespace:
	kubectl apply -f $(APP_DIR)namespace.yaml

## Crée ou met à jour le Secret "collector-secrets" à partir de docker/.env (jamais commité)
secrets: namespace
	@if [ ! -f "$(ENV_FILE)" ]; then
		echo "ERREUR : $(ENV_FILE) introuvable. Copiez docker/.env.example en docker/.env et remplissez-le."
		exit 1
	fi
	$(KUBECTL) create secret generic collector-secrets \
		--from-env-file="$(ENV_FILE)" \
		--dry-run=client -o yaml | kubectl apply -f -

## Crée ou met à jour les ConfigMaps (script d'init PostgreSQL, realm Keycloak) depuis le dépôt
config: namespace
	$(KUBECTL) create configmap postgres-init \
		--from-file="$(REPO_ROOT)/database/init" \
		--dry-run=client -o yaml | kubectl apply -f -
	$(KUBECTL) create configmap keycloak-realm \
		--from-file="$(REPO_ROOT)/keycloak/realm-export.json" \
		--dry-run=client -o yaml | kubectl apply -f -

## Applique les manifests (kubectl apply -k k8s/app)
apply: secrets config
	kubectl apply -k $(APP_DIR)

## Attend que tous les composants soient prêts
wait:
	$(KUBECTL) rollout status statefulset/postgres --timeout=$(WAIT_TIMEOUT)
	for d in keycloak clients gateway frontend; do
		$(KUBECTL) rollout status deployment/$$d --timeout=$(WAIT_TIMEOUT)
	done

## Déploiement complet : minikube, secrets, config, manifests, attente
deploy: minikube apply wait status urls

# -----------------------------------------------------------------------------
#  Exploitation
# -----------------------------------------------------------------------------

## Affiche les pods, services, ingress et volumes du namespace
status:
	$(KUBECTL) get pods,svc,ingress,pvc -o wide

## Affiche les derniers logs d'un composant : make logs APP=gateway
logs:
	$(KUBECTL) logs -l app.kubernetes.io/name=$(APP) --tail=100 --all-containers

## Rappelle les adresses d'accès
urls:
	@echo
	@echo "Avec 'minikube tunnel' lancé dans un autre terminal :"
	@echo "  Application : http://collector.localhost"
	@echo "  API         : http://collector.localhost/api"
	@echo "  Keycloak    : http://auth.collector.localhost"

## Redémarre les pods de l'application (ex. après un changement de secret)
restart:
	$(KUBECTL) rollout restart deployment
	$(KUBECTL) rollout restart statefulset

## Supprime l'application (le volume PostgreSQL est conservé)
# Pour tout effacer, données comprises : kubectl delete namespace collector
uninstall:
	$(KUBECTL) delete ingress,deployment,statefulset,service \
		-l app.kubernetes.io/part-of=collector-shop --ignore-not-found
