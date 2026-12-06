# =============================================================================
# Application Collector.shop sur Minikube avec Calico et Traefik.
# Traefik expose directement les services métier ; aucune Gateway applicative n'est déployée dans Kubernetes.
# =============================================================================

SHELL         := /bin/bash
.SHELLFLAGS   := -eu -o pipefail -c
.ONESHELL:
.DEFAULT_GOAL := help

APP_DIR   := $(dir $(abspath $(lastword $(MAKEFILE_LIST))))
REPO_ROOT := $(abspath $(APP_DIR)/../..)

NAMESPACE ?= collector
ENV_FILE  ?= $(REPO_ROOT)/docker/.env

MINIKUBE_DRIVER ?= docker
MINIKUBE_MEMORY ?= 8g
MINIKUBE_CPUS   ?= 4
WAIT_TIMEOUT ?= 300s

KUBECTL := kubectl -n $(NAMESPACE)

.PHONY: help check-tools minikube namespace secrets config apply wait deploy status logs urls restart uninstall

help:
	@echo "Cibles disponibles : minikube, namespace, secrets, config, apply, wait, deploy, status, logs, urls, restart, uninstall"
	@echo "Déploiement complet : make -C k8s/app deploy"

## Vérifie docker, kubectl, minikube et helm
check-tools:
	@for tool in docker kubectl minikube helm; do 		if ! command -v $$tool >/dev/null; then echo "ERREUR : '$$tool' est introuvable."; exit 1; fi; 	done

## Démarre Minikube avec Calico (NetworkPolicy), sans addon ingress-nginx
minikube: check-tools
	if minikube status >/dev/null 2>&1; then
		echo "Minikube tourne déjà."
		if ! kubectl -n kube-system get daemonset calico-node >/dev/null 2>&1; then
			echo "ERREUR : ce cluster existant n'utilise pas Calico."
			echo "Sauvegardez vos données puis recréez-le avec : minikube delete && make minikube."
			exit 1
		fi
	else
		minikube start --driver=$(MINIKUBE_DRIVER) --memory $(MINIKUBE_MEMORY) --cpus $(MINIKUBE_CPUS) --cni=calico
	fi
	minikube addons disable ingress >/dev/null 2>&1 || true
	minikube addons enable metrics-server
	kubectl -n kube-system wait --for=condition=ready pod -l k8s-app=calico-node --timeout=$(WAIT_TIMEOUT)

## Crée le namespace de l'application
namespace:
	kubectl apply -f $(APP_DIR)namespace.yaml

## Crée ou met à jour le Secret collector-secrets depuis docker/.env (jamais commité)
secrets: namespace
	@if [ ! -f "$(ENV_FILE)" ]; then
		echo "ERREUR : $(ENV_FILE) introuvable. Copiez docker/.env.example en docker/.env et remplissez-le."
		exit 1
	fi
	$(KUBECTL) create secret generic collector-secrets --from-env-file="$(ENV_FILE)" --dry-run=client -o yaml | kubectl apply -f -

## Crée les ConfigMaps init PostgreSQL et realm Keycloak
config: namespace
	$(KUBECTL) create configmap postgres-init --from-file="$(REPO_ROOT)/database/init" --dry-run=client -o yaml | kubectl apply -f -
	$(KUBECTL) create configmap keycloak-realm --from-file="$(REPO_ROOT)/keycloak/realm-export.json" --dry-run=client -o yaml | kubectl apply -f -

## Applique PostgreSQL, Keycloak, Clients, Catalogue, Chat et frontend (routes gérées par Traefik)
apply: secrets config
	# Déployer PostgreSQL d'abord : le Job doit tourner après le démarrage du StatefulSet.
	kubectl apply -k $(APP_DIR)
	$(KUBECTL) rollout status statefulset/postgres --timeout=$(WAIT_TIMEOUT)
	# Rejouer le Job permet aussi d'appliquer une rotation de CHAT_DB_PASSWORD.
	$(KUBECTL) delete job chat-db-bootstrap --ignore-not-found --wait=true
	kubectl apply -f $(APP_DIR)chat-db-bootstrap.yaml
	$(KUBECTL) wait --for=condition=complete job/chat-db-bootstrap --timeout=$(WAIT_TIMEOUT)

## Attend les déploiements et StatefulSet applicatifs
wait:
	$(KUBECTL) rollout status statefulset/postgres --timeout=$(WAIT_TIMEOUT)
	for d in keycloak clients catalogue chat frontend; do
		$(KUBECTL) rollout status deployment/$$d --timeout=$(WAIT_TIMEOUT)
	done

## Déploiement complet et ordonné : Calico, sécurité, workloads
deploy: minikube
	$(MAKE) -C $(REPO_ROOT)/k8s/securite deploy
	$(MAKE) -C $(APP_DIR) apply wait status urls

## Affiche les pods, services, Ingress, volumes et NetworkPolicies
status:
	$(KUBECTL) get pods,svc,ingress,pvc,networkpolicy -o wide

## Affiche les derniers logs d'un composant : make logs APP=clients
logs:
	$(KUBECTL) logs -l app.kubernetes.io/name=$(APP) --tail=100 --all-containers

## Rappelle les URLs et l'export de la CA locale
urls:
	@echo
	@echo "Avec 'minikube tunnel' lancé dans un autre terminal :"
	@echo "  Application : https://collector.localhost"
	@echo "  API         : https://collector.localhost/api"
	@echo "  Keycloak    : https://auth.collector.localhost"
	@echo "  CA locale   : make -C k8s/securite export-ca"

restart:
	$(KUBECTL) rollout restart deployment
	$(KUBECTL) rollout restart statefulset

## Supprime l'application sans supprimer les données persistantes PostgreSQL
uninstall:
	$(MAKE) -C $(REPO_ROOT)/k8s/securite uninstall
	$(KUBECTL) delete deployment,statefulset,service,configmap,networkpolicy -l app.kubernetes.io/part-of=collector-shop --ignore-not-found
