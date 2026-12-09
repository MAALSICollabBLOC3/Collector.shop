# =============================================================================
# Argo CD sur le minikube local de Collector.shop.
#
# Argo CD lit le dépôt GitHub (public) et applique k8s/app dans le namespace
# collector. Il ne gère PAS le Secret collector-secrets, créé depuis docker/.env.
#
#   make -C k8s/argocd deploy     installe Argo CD, crée le Secret, enregistre l'Application
#   make -C k8s/argocd sync       lance une synchronisation (manuelle pour l'instant)
#   make -C k8s/argocd ui         interface sur https://localhost:8443 (port-forward)
#   make -C k8s/argocd password   mot de passe initial du compte admin
# =============================================================================

SHELL         := /bin/bash
.SHELLFLAGS   := -eu -o pipefail -c
.ONESHELL:
.DEFAULT_GOAL := help

ARGOCD_DIR := $(dir $(abspath $(lastword $(MAKEFILE_LIST))))
REPO_ROOT  := $(abspath $(ARGOCD_DIR)/../..)

ARGOCD_NAMESPACE ?= argocd
ARGOCD_RELEASE   ?= argocd
ARGOCD_CHART     ?= oci://ghcr.io/argoproj/argo-helm/argo-cd
# Version figée du chart (Argo CD v3.6.4). Lire les notes de version avant de monter.
ARGOCD_VERSION   ?= 10.20.6
# Branche suivie par les Applications. main par défaut ; une autre branche
# seulement pour tester, et elle doit être poussée sur GitHub.
ARGOCD_REVISION  ?= main
ARGOCD_UI_PORT   ?= 8443
HELM_TIMEOUT     ?= 10m
WAIT_TIMEOUT     ?= 300s
# Une première synchronisation télécharge toutes les images : prévoir large.
SYNC_TIMEOUT_S   ?= 900

APPS := collector

.PHONY: help check-tools install secrets apps deploy sync status ui password uninstall

help:
	@echo "Cibles : deploy, install, secrets, apps, sync, status, ui, password, uninstall"
	@echo "Chart $(ARGOCD_CHART) $(ARGOCD_VERSION), branche suivie : $(ARGOCD_REVISION)"

check-tools:
	@for tool in kubectl helm; do if ! command -v $$tool >/dev/null; then echo "ERREUR : '$$tool' est introuvable."; exit 1; fi; done

## Installe ou met à jour Argo CD (chart Helm OCI officiel)
install: check-tools
	helm upgrade --install $(ARGOCD_RELEASE) $(ARGOCD_CHART) --version $(ARGOCD_VERSION) \
	  --namespace $(ARGOCD_NAMESPACE) --create-namespace \
	  --values $(ARGOCD_DIR)values-argocd.yaml --wait --timeout $(HELM_TIMEOUT)
	kubectl -n $(ARGOCD_NAMESPACE) rollout status deployment/$(ARGOCD_RELEASE)-server --timeout=$(WAIT_TIMEOUT)
	kubectl -n $(ARGOCD_NAMESPACE) rollout status deployment/$(ARGOCD_RELEASE)-repo-server --timeout=$(WAIT_TIMEOUT)
	kubectl -n $(ARGOCD_NAMESPACE) rollout status statefulset/$(ARGOCD_RELEASE)-application-controller --timeout=$(WAIT_TIMEOUT)

## Crée le Secret collector-secrets depuis docker/.env (hors Git, hors Argo CD)
secrets:
	$(MAKE) -C $(REPO_ROOT)/k8s/app secrets

## Enregistre le projet et les Applications ; ARGOCD_REVISION choisit la branche suivie
apps: check-tools
	kubectl apply -f $(ARGOCD_DIR)project.yaml
	for app in $(APPS); do
		kubectl apply -f $(ARGOCD_DIR)apps/$$app.yaml
		kubectl -n $(ARGOCD_NAMESPACE) patch application $$app --type merge \
		  -p '{"spec":{"source":{"targetRevision":"$(ARGOCD_REVISION)"}}}'
	done
	kubectl -n $(ARGOCD_NAMESPACE) get applications

## Installation complète : Argo CD, Secret, Applications, première synchronisation
deploy: install secrets apps sync

## Demande une synchronisation de chaque Application puis attend la fin
sync:
	for app in $(APPS); do
		kubectl -n $(ARGOCD_NAMESPACE) patch application $$app --type merge \
		  -p '{"operation":{"initiatedBy":{"username":"make"},"sync":{"revision":"$(ARGOCD_REVISION)","prune":true}}}'
	done
	# Argo CD retire le champ .operation une fois l'opération terminée : on attend
	# ce retrait, sinon on lirait le résultat de la synchronisation précédente.
	for app in $(APPS); do
		echo "Attente de la synchronisation de $$app (au plus $(SYNC_TIMEOUT_S) s)..."
		fin=$$(( SECONDS + $(SYNC_TIMEOUT_S) ))
		while [ -n "$$(kubectl -n $(ARGOCD_NAMESPACE) get application $$app -o jsonpath='{.operation}')" ]; do
			if [ $$SECONDS -ge $$fin ]; then echo "ERREUR : synchronisation de $$app trop longue."; exit 1; fi
			sleep 5
		done
		phase=$$(kubectl -n $(ARGOCD_NAMESPACE) get application $$app -o jsonpath='{.status.operationState.phase}')
		if [ "$$phase" != "Succeeded" ]; then
			echo "ERREUR : synchronisation de $$app en état '$$phase' :"
			kubectl -n $(ARGOCD_NAMESPACE) get application $$app -o jsonpath='{.status.operationState.message}'; echo
			exit 1
		fi
		kubectl -n $(ARGOCD_NAMESPACE) wait application/$$app \
		  --for=jsonpath='{.status.health.status}'=Healthy --timeout=$(WAIT_TIMEOUT)
	done
	$(MAKE) -C $(ARGOCD_DIR) status

status:
	kubectl -n $(ARGOCD_NAMESPACE) get applications \
	  -o custom-columns='APPLICATION:.metadata.name,SYNC:.status.sync.status,SANTE:.status.health.status,REVISION:.status.sync.revision'

## Interface web sur https://localhost:8443 (certificat de la CA locale, comme collector.localhost)
ui:
	@echo "Argo CD : https://localhost:$(ARGOCD_UI_PORT) (compte admin, mot de passe : make -C k8s/argocd password)"
	kubectl -n $(ARGOCD_NAMESPACE) port-forward svc/$(ARGOCD_RELEASE)-server $(ARGOCD_UI_PORT):443

## Mot de passe initial du compte admin (à changer, puis supprimer le Secret)
password:
	@kubectl -n $(ARGOCD_NAMESPACE) get secret argocd-initial-admin-secret -o jsonpath='{.data.password}' | base64 --decode
	@echo

## Retire Argo CD sans toucher aux workloads de collector (aucun finalizer en cascade)
uninstall:
	for app in $(APPS); do
		kubectl -n $(ARGOCD_NAMESPACE) delete application $$app --ignore-not-found
	done
	kubectl delete -f $(ARGOCD_DIR)project.yaml --ignore-not-found
	helm -n $(ARGOCD_NAMESPACE) uninstall $(ARGOCD_RELEASE) --ignore-not-found
