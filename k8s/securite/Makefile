# Socle de sécurité Kubernetes pour Collector.shop.
SHELL         := /bin/bash
.SHELLFLAGS   := -eu -o pipefail -c
.ONESHELL:
.DEFAULT_GOAL := help
SECURITY_DIR := $(dir $(abspath $(lastword $(MAKEFILE_LIST))))
REPO_ROOT := $(abspath $(SECURITY_DIR)/../..)
GATEWAY_CHART := $(REPO_ROOT)/k8s/charts/gateway
CERT_MANAGER_VERSION ?= v1.21.3
TRAEFIK_VERSION ?= 43.1.0
HELM_TIMEOUT ?= 10m
WAIT_TIMEOUT ?= 300s
CERT_MANAGER_CHART := oci://quay.io/jetstack/charts/cert-manager
TRAEFIK_CHART := oci://ghcr.io/traefik/helm/traefik

.PHONY: help check-tools namespaces cert-manager traefik issuers certificates policies gateway routes deploy status export-ca uninstall
help:
	@echo "Cibles : deploy, status, export-ca, uninstall"
	@echo "Versions : CERT_MANAGER_VERSION=$(CERT_MANAGER_VERSION), TRAEFIK_VERSION=$(TRAEFIK_VERSION)"
check-tools:
	@for tool in kubectl helm; do if ! command -v $$tool >/dev/null; then echo "ERREUR : $$tool est requis."; exit 1; fi; done
namespaces: check-tools
	kubectl create namespace collector --dry-run=client -o yaml | kubectl apply -f -
	kubectl create namespace cert-manager --dry-run=client -o yaml | kubectl apply -f -
	kubectl create namespace traefik --dry-run=client -o yaml | kubectl apply -f -

## Installe cert-manager depuis le chart OCI officiel, CRDs comprises
cert-manager: namespaces
	helm upgrade --install cert-manager $(CERT_MANAGER_CHART) --version $(CERT_MANAGER_VERSION) --namespace cert-manager --values $(SECURITY_DIR)values-cert-manager.yaml --wait --timeout $(HELM_TIMEOUT)
	kubectl -n cert-manager rollout status deployment/cert-manager --timeout=$(WAIT_TIMEOUT)
	kubectl -n cert-manager rollout status deployment/cert-manager-webhook --timeout=$(WAIT_TIMEOUT)
	kubectl -n cert-manager rollout status deployment/cert-manager-cainjector --timeout=$(WAIT_TIMEOUT)

## Installe Traefik depuis le chart OCI officiel
traefik: namespaces
	helm upgrade --install traefik $(TRAEFIK_CHART) --version $(TRAEFIK_VERSION) --namespace traefik --values $(SECURITY_DIR)values-traefik.yaml --wait --timeout $(HELM_TIMEOUT)
	kubectl -n traefik rollout status deployment/traefik --timeout=$(WAIT_TIMEOUT)

## Déclare les ClusterIssuer de bootstrap et de signature CA
issuers: cert-manager
	kubectl apply -f $(SECURITY_DIR)cluster-issuers.yaml
	kubectl wait --for=condition=Ready clusterissuer/collector-selfsigned --timeout=$(WAIT_TIMEOUT)

## Émet la CA racine puis le certificat TLS des hôtes locaux
certificates: issuers
	kubectl apply -f $(SECURITY_DIR)certificates.yaml
	kubectl -n cert-manager wait --for=condition=Ready certificate/collector-local-ca --timeout=$(WAIT_TIMEOUT)
	kubectl wait --for=condition=Ready clusterissuer/collector-ca --timeout=$(WAIT_TIMEOUT)
	kubectl -n collector wait --for=condition=Ready certificate/collector-tls --timeout=$(WAIT_TIMEOUT)

## Applique les règles réseau avant le lancement de la gateway
policies: namespaces
	kubectl apply -f $(SECURITY_DIR)network-policies.yaml

## Déploie Spring Cloud Gateway depuis le chart maison (Service ClusterIP)
gateway: policies
	helm upgrade --install gateway $(GATEWAY_CHART) --namespace collector --values $(GATEWAY_CHART)/values.yaml --wait --timeout $(HELM_TIMEOUT)
	kubectl -n collector rollout status deployment/gateway --timeout=$(WAIT_TIMEOUT)

## Crée les middlewares et les routes HTTPS après l'émission du certificat
routes: certificates gateway traefik
	kubectl apply -f $(SECURITY_DIR)middlewares.yaml
	kubectl apply -f $(SECURITY_DIR)ingress.yaml
deploy: check-tools certificates traefik policies gateway routes status
status:
	@echo "--- cert-manager ---"
	kubectl -n cert-manager get pods
	@echo "--- ClusterIssuer et certificats ---"
	kubectl get clusterissuer
	kubectl -n cert-manager get certificate
	kubectl -n collector get certificate
	@echo "--- Traefik ---"
	kubectl -n traefik get pods,svc
	@echo "--- Gateway et règles ---"
	kubectl -n collector get deployment/gateway service/gateway ingress,networkpolicy

## Exporte uniquement le certificat public de la CA (jamais la clé privée)
export-ca:
	mkdir -p $(SECURITY_DIR)
	kubectl -n cert-manager get secret collector-local-ca -o jsonpath='{.data.tls\.crt}' | base64 --decode > $(SECURITY_DIR)collector-local-ca.crt
	@echo "Certificat public exporté : $(SECURITY_DIR)collector-local-ca.crt"
uninstall:
	helm -n collector uninstall gateway --ignore-not-found
	kubectl delete -f $(SECURITY_DIR)ingress.yaml --ignore-not-found
	kubectl delete -f $(SECURITY_DIR)middlewares.yaml --ignore-not-found
	kubectl delete -f $(SECURITY_DIR)network-policies.yaml --ignore-not-found
	kubectl delete -f $(SECURITY_DIR)certificates.yaml --ignore-not-found
	kubectl delete -f $(SECURITY_DIR)cluster-issuers.yaml --ignore-not-found
