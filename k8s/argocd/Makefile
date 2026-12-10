# =============================================================================
# Argo CD sur le minikube local de Collector.shop.
#
# Argo CD lit le dépôt GitHub (public) et applique k8s/app dans le namespace
# collector. Il ne gère PAS le Secret collector-secrets, créé depuis docker/.env.
#
# Synchronisation automatique (prune + selfHeal) : tout commit de la branche
# suivie est déployé sans action, en 3 minutes au plus.
#
#   make -C k8s/argocd deploy     installe Argo CD, crée le Secret, enregistre l'Application, attend le déploiement
#   make -C k8s/argocd wait       attend que chaque Application soit synchronisée et saine
#   make -C k8s/argocd sync       force une synchronisation tout de suite (sans attendre la lecture de GitHub)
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

.PHONY: help check-tools install secrets apps deploy wait sync status ui password uninstall

help:
	@echo "Cibles : deploy, install, secrets, apps, wait, sync, status, ui, password, uninstall"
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
		# Relecture immédiate de GitHub, sans attendre l'intervalle de 3 minutes.
		kubectl -n $(ARGOCD_NAMESPACE) annotate application $$app argocd.argoproj.io/refresh=normal --overwrite
	done
	kubectl -n $(ARGOCD_NAMESPACE) get applications

## Installation complète : Argo CD, Secret, Applications ; Argo CD synchronise seul
deploy: install secrets apps wait

## Attend que chaque Application soit synchronisée et saine, ou que sa
## synchronisation sur la révision visée échoue (message d'Argo CD affiché).
wait:
	for app in $(APPS); do
		echo "Attente du déploiement de $$app par Argo CD (au plus $(SYNC_TIMEOUT_S) s)..."
		fin=$$(( SECONDS + $(SYNC_TIMEOUT_S) ))
		while true; do
			sync=$$(kubectl -n $(ARGOCD_NAMESPACE) get application $$app -o jsonpath='{.status.sync.status}')
			sante=$$(kubectl -n $(ARGOCD_NAMESPACE) get application $$app -o jsonpath='{.status.health.status}')
			phase=$$(kubectl -n $(ARGOCD_NAMESPACE) get application $$app -o jsonpath='{.status.operationState.phase}')
			cible=$$(kubectl -n $(ARGOCD_NAMESPACE) get application $$app -o jsonpath='{.status.sync.revision}')
			tentee=$$(kubectl -n $(ARGOCD_NAMESPACE) get application $$app -o jsonpath='{.status.operationState.syncResult.revision}')
			en_cours=$$(kubectl -n $(ARGOCD_NAMESPACE) get application $$app -o jsonpath='{.operation}')
			# Annotation posée par apps/sync, retirée par Argo CD après relecture de
			# GitHub : tant qu'elle est là, l'état lu peut concerner l'ancienne révision.
			relecture=$$(kubectl -n $(ARGOCD_NAMESPACE) get application $$app -o jsonpath='{.metadata.annotations.argocd\.argoproj\.io/refresh}')
			if [ -n "$$relecture" ]; then
				en_cours="relecture de GitHub"
			fi
			if [ -z "$$en_cours" ] && [ "$$sync" = Synced ] && [ "$$sante" = Healthy ]; then
				echo "$$app : synchronisée et saine (révision $$cible)."
				break
			fi
			# Échec définitif (nouvelles tentatives épuisées) sur la révision visée.
			if [ -z "$$en_cours" ] && [ "$$tentee" = "$$cible" ] && { [ "$$phase" = Failed ] || [ "$$phase" = Error ]; }; then
				echo "ERREUR : synchronisation de $$app en échec ($$phase) :"
				kubectl -n $(ARGOCD_NAMESPACE) get application $$app -o jsonpath='{.status.operationState.message}'; echo
				exit 1
			fi
			if [ $$SECONDS -ge $$fin ]; then
				echo "ERREUR : $$app pas prête à temps (sync=$$sync, santé=$$sante, dernière opération=$$phase)."
				exit 1
			fi
			sleep 5
		done
	done
	$(MAKE) -C $(ARGOCD_DIR) status

## Force une synchronisation tout de suite, par exemple après un échec sur un
## commit qu'Argo CD ne retentera pas seul. Sans effet si une opération est en cours.
sync:
	for app in $(APPS); do
		if [ -n "$$(kubectl -n $(ARGOCD_NAMESPACE) get application $$app -o jsonpath='{.operation}')" ]; then
			echo "$$app : synchronisation déjà en cours."
			continue
		fi
		kubectl -n $(ARGOCD_NAMESPACE) annotate application $$app argocd.argoproj.io/refresh=normal --overwrite
		kubectl -n $(ARGOCD_NAMESPACE) patch application $$app --type merge \
		  -p '{"operation":{"initiatedBy":{"username":"make"},"sync":{"revision":"$(ARGOCD_REVISION)","prune":true}}}'
	done
	$(MAKE) -C $(ARGOCD_DIR) wait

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
