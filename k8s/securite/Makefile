# Kubernetes security baseline for Collector.shop.
SHELL         := /bin/bash
.SHELLFLAGS   := -eu -o pipefail -c
.ONESHELL:
.DEFAULT_GOAL := help
SECURITY_DIR := $(dir $(abspath $(lastword $(MAKEFILE_LIST))))
CERT_MANAGER_VERSION ?= v1.21.3
TRAEFIK_VERSION ?= 43.1.0
HELM_TIMEOUT ?= 10m
WAIT_TIMEOUT ?= 300s
CERT_MANAGER_CHART := oci://quay.io/jetstack/charts/cert-manager
TRAEFIK_CHART := oci://ghcr.io/traefik/helm/traefik

.PHONY: help check-tools namespaces cert-manager traefik issuers certificates remove-legacy-gateway policies routes deploy status export-ca uninstall

help:
	@echo "Targets: deploy, status, export-ca, uninstall"
	@echo "Versions: CERT_MANAGER_VERSION=$(CERT_MANAGER_VERSION), TRAEFIK_VERSION=$(TRAEFIK_VERSION)"

check-tools:
	@for tool in kubectl helm; do if ! command -v $$tool >/dev/null; then echo "ERROR: $$tool is required."; exit 1; fi; done

namespaces: check-tools
	kubectl create namespace collector --dry-run=client -o yaml | kubectl apply -f -
	kubectl create namespace cert-manager --dry-run=client -o yaml | kubectl apply -f -
	kubectl create namespace traefik --dry-run=client -o yaml | kubectl apply -f -

## Install cert-manager from the official OCI chart, including CRDs.
cert-manager: namespaces
	helm upgrade --install cert-manager $(CERT_MANAGER_CHART) --version $(CERT_MANAGER_VERSION) --namespace cert-manager --values $(SECURITY_DIR)values-cert-manager.yaml --wait --timeout $(HELM_TIMEOUT)
	kubectl -n cert-manager rollout status deployment/cert-manager --timeout=$(WAIT_TIMEOUT)
	kubectl -n cert-manager rollout status deployment/cert-manager-webhook --timeout=$(WAIT_TIMEOUT)
	kubectl -n cert-manager rollout status deployment/cert-manager-cainjector --timeout=$(WAIT_TIMEOUT)

## Install Traefik from the official OCI chart.
traefik: namespaces
	helm upgrade --install traefik $(TRAEFIK_CHART) --version $(TRAEFIK_VERSION) --namespace traefik --values $(SECURITY_DIR)values-traefik.yaml --wait --timeout $(HELM_TIMEOUT)
	kubectl -n traefik rollout status deployment/traefik --timeout=$(WAIT_TIMEOUT)

## Create the bootstrap and CA ClusterIssuers.
issuers: cert-manager
	kubectl apply -f $(SECURITY_DIR)cluster-issuers.yaml
	kubectl wait --for=condition=Ready clusterissuer/collector-selfsigned --timeout=$(WAIT_TIMEOUT)

## Issue the local root CA, then TLS certificates for local hosts.
certificates: issuers
	kubectl apply -f $(SECURITY_DIR)certificates.yaml
	kubectl -n cert-manager wait --for=condition=Ready certificate/collector-local-ca --timeout=$(WAIT_TIMEOUT)
	kubectl wait --for=condition=Ready clusterissuer/collector-ca --timeout=$(WAIT_TIMEOUT)
	kubectl -n collector wait --for=condition=Ready certificate/collector-tls --timeout=$(WAIT_TIMEOUT)

## Remove a previous Spring Cloud Gateway Helm release and its former network policies.
## The Helm uninstall also removes its Deployment, Service, ConfigMap and Helm-managed ServiceMonitor.
remove-legacy-gateway: namespaces
	helm -n collector uninstall gateway --ignore-not-found
	kubectl -n collector delete networkpolicy gateway-ingress business-services-ingress --ignore-not-found

## Apply the NetworkPolicies after removing all old Gateway-specific resources.
policies: namespaces remove-legacy-gateway
	kubectl apply -f $(SECURITY_DIR)network-policies.yaml

## Apply Traefik middlewares and HTTPS Ingress routes after TLS is ready.
routes: certificates traefik policies
	kubectl apply -f $(SECURITY_DIR)middlewares.yaml
	kubectl apply -f $(SECURITY_DIR)ingress.yaml

deploy: check-tools certificates traefik policies routes status

status:
	@echo "--- cert-manager ---"
	kubectl -n cert-manager get pods
	@echo "--- ClusterIssuers and certificates ---"
	kubectl get clusterissuer
	kubectl -n cert-manager get certificate
	kubectl -n collector get certificate
	@echo "--- Traefik ---"
	kubectl -n traefik get pods,svc
	@echo "--- Business services and network rules ---"
	kubectl -n collector get pods,svc,ingress,networkpolicy

## Export only the public CA certificate; never export the private key.
export-ca:
	mkdir -p $(SECURITY_DIR)
	kubectl -n cert-manager get secret collector-local-ca -o jsonpath='{.data.tls\.crt}' | base64 --decode > $(SECURITY_DIR)collector-local-ca.crt
	@echo "Public CA certificate exported: $(SECURITY_DIR)collector-local-ca.crt"

uninstall:
	helm -n collector uninstall gateway --ignore-not-found
	kubectl delete -f $(SECURITY_DIR)ingress.yaml --ignore-not-found
	kubectl delete -f $(SECURITY_DIR)middlewares.yaml --ignore-not-found
	kubectl -n collector delete networkpolicy gateway-ingress business-services-ingress --ignore-not-found
	kubectl delete -f $(SECURITY_DIR)network-policies.yaml --ignore-not-found
	kubectl delete -f $(SECURITY_DIR)certificates.yaml --ignore-not-found
	kubectl delete -f $(SECURITY_DIR)cluster-issuers.yaml --ignore-not-found
