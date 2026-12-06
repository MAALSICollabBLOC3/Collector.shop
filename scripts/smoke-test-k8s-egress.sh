#!/usr/bin/env bash
# Vérifie les flux egress réels sur Minikube/Calico au moyen de pods temporaires.
# Les pods de test reprennent les labels des workloads afin d'évaluer les mêmes policies.
set -euo pipefail

IMAGE="${EGRESS_TEST_IMAGE:-busybox:1.36.1}"
POD_TIMEOUT="${EGRESS_POD_TIMEOUT:-90s}"
COLLECTOR_NAMESPACE="${COLLECTOR_NAMESPACE:-collector}"
TRAEFIK_NAMESPACE="${TRAEFIK_NAMESPACE:-traefik}"

need() {
  command -v "$1" >/dev/null 2>&1 || { echo "Outil requis manquant : $1" >&2; exit 2; }
}
need kubectl
need minikube

if ! minikube status >/dev/null 2>&1; then
  echo "Minikube doit être démarré." >&2
  exit 2
fi
if ! kubectl -n kube-system get daemonset calico-node >/dev/null 2>&1; then
  echo "Calico est requis : les NetworkPolicies doivent être réellement appliquées." >&2
  exit 2
fi

wait_ready() {
  local namespace="$1" selector="$2"
  kubectl -n "$namespace" wait --for=condition=Ready pod -l "$selector" --timeout="$POD_TIMEOUT"
}

wait_ready "$COLLECTOR_NAMESPACE" "app.kubernetes.io/name=postgres"
wait_ready "$COLLECTOR_NAMESPACE" "app.kubernetes.io/name=keycloak"
wait_ready "$COLLECTOR_NAMESPACE" "app.kubernetes.io/name=clients"
wait_ready "$COLLECTOR_NAMESPACE" "app.kubernetes.io/name=catalogue"
wait_ready "$COLLECTOR_NAMESPACE" "app.kubernetes.io/name=frontend"
wait_ready "$TRAEFIK_NAMESPACE" "app.kubernetes.io/name=traefik"

cleanup() {
  kubectl -n "$COLLECTOR_NAMESPACE" delete pod \
    egress-probe-clients egress-probe-catalogue egress-probe-keycloak egress-probe-frontend \
    --ignore-not-found --wait=false >/dev/null 2>&1 || true
  kubectl -n "$TRAEFIK_NAMESPACE" delete pod egress-probe-traefik \
    --ignore-not-found --wait=false >/dev/null 2>&1 || true
}
trap cleanup EXIT

run_probe() {
  local namespace="$1" pod="$2" workload="$3" script="$4"
  kubectl -n "$namespace" delete pod "$pod" --ignore-not-found --wait=false >/dev/null 2>&1 || true
  echo
  echo "Probe $pod (identité réseau : $workload)"
  kubectl run "$pod" \
    --namespace "$namespace" \
    --image="$IMAGE" \
    --image-pull-policy=IfNotPresent \
    --restart=Never \
    --rm -i \
    --pod-running-timeout="$POD_TIMEOUT" \
    --labels="app.kubernetes.io/name=$workload" \
    --overrides='{"spec":{"automountServiceAccountToken":false}}' \
    --command -- sh -ec "$script"
}

CHECK_HELPERS='
expect_open() {
  nc -z -w 4 "$1" "$2" >/dev/null 2>&1 || {
    echo "ERREUR : flux autorisé inaccessible : $1:$2"
    exit 1
  }
  echo "OK autorisé : $1:$2"
}
expect_blocked() {
  if nc -z -w 4 "$1" "$2" >/dev/null 2>&1; then
    echo "ERREUR : flux qui devrait être bloqué mais accessible : $1:$2"
    exit 1
  fi
  echo "OK bloqué : $1:$2"
}
'

run_probe "$COLLECTOR_NAMESPACE" egress-probe-clients clients "
  $CHECK_HELPERS
  nslookup postgres >/dev/null
  echo 'OK DNS : postgres'
  expect_open postgres 5432
  expect_open keycloak 8080
  expect_blocked keycloak 9000
  expect_blocked catalogue 8082
  expect_blocked 1.1.1.1 443
"

run_probe "$COLLECTOR_NAMESPACE" egress-probe-catalogue catalogue "
  $CHECK_HELPERS
  nslookup postgres >/dev/null
  echo 'OK DNS : postgres'
  expect_open postgres 5432
  expect_open keycloak 8080
  expect_blocked clients 8081
  expect_blocked 1.1.1.1 443
"

run_probe "$COLLECTOR_NAMESPACE" egress-probe-keycloak keycloak "
  $CHECK_HELPERS
  nslookup postgres >/dev/null
  echo 'OK DNS : postgres'
  expect_open postgres 5432
  expect_blocked clients 8081
  expect_blocked 1.1.1.1 443
"

run_probe "$COLLECTOR_NAMESPACE" egress-probe-frontend frontend "
  $CHECK_HELPERS
  nslookup postgres >/dev/null
  echo 'OK DNS : postgres'
  expect_blocked postgres 5432
  expect_blocked keycloak 8080
  expect_blocked 1.1.1.1 443
"

run_probe "$TRAEFIK_NAMESPACE" egress-probe-traefik traefik "
  $CHECK_HELPERS
  nslookup frontend >/dev/null
  echo 'OK DNS : frontend'
  expect_open frontend 8080
  expect_open clients 8081
  expect_open catalogue 8082
  expect_open keycloak 8080
  expect_open chat 8083
  # Traefik must still reach the Kubernetes API to watch Services/Ingresses.
  expect_open kubernetes.default.svc 443
  expect_blocked postgres 5432
  expect_blocked 1.1.1.1 443
"

echo

run_probe "$COLLECTOR_NAMESPACE" egress-probe-chat chat "
  $CHECK_HELPERS
  nslookup postgres >/dev/null
  expect_open postgres 5432
  expect_open keycloak 8080
  expect_open catalogue 8082
  expect_blocked clients 8081
  expect_blocked 1.1.1.1 443
"

run_probe "$COLLECTOR_NAMESPACE" egress-probe-chat-db-bootstrap chat-db-bootstrap "
  $CHECK_HELPERS
  nslookup postgres >/dev/null
  expect_open postgres 5432
  expect_blocked keycloak 8080
  expect_blocked catalogue 8082
  expect_blocked 1.1.1.1 443
"

echo "Tous les tests egress runtime sont passés."
