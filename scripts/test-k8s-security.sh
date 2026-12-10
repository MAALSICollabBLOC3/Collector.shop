#!/usr/bin/env bash
# Contrôles statiques du contrat de sécurité Kubernetes.
# Ces assertions complètent helm template / kubectl kustomize ; elles ne
# remplacent pas un test de runtime sur un cluster Minikube.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

echec() { printf '✘ %s\n' "$1" >&2; exit 1; }
ok() { printf '✔ %s\n' "$1"; }
contient() {
  local fichier="$1" texte="$2" description="$3"
  grep -Fq -- "$texte" "$fichier" || echec "$description"
  ok "$description"
}
section_contient() {
  local fichier="$1" section="$2" motif="$3" message="$4"
  if awk -v section="$section" -v motif="$motif" '
    $0 ~ ("name: " section "$") { dans_section=1 }
    dans_section && index($0, motif) > 0 { trouve=1 }
    dans_section && /^---$/ && !trouve { dans_section=0 }
    END { exit !trouve }
  ' "$fichier"; then
    ok "$message"
  else
    echec "$message"
  fi
}

absent() {
  local fichier="$1" texte="$2" description="$3"
  if grep -Fq -- "$texte" "$fichier"; then echec "$description"; fi
  ok "$description"
}

[[ ! -e k8s/charts/gateway ]] || echec "Le chart Kubernetes de la Gateway applicative doit être supprimé"
ok "Aucun chart Kubernetes Spring Cloud Gateway"
absent k8s/app/kustomization.yaml "gateway.yaml" "Aucun manifest Gateway n'est référencé par Kustomize"
absent k8s/securite/ingress.yaml "name: gateway" "Aucun Ingress ne cible un Service gateway"

contient k8s/securite/ingress.yaml "path: /api/clients" "Route /api/clients présente"
contient k8s/securite/ingress.yaml "path: /api/catalogue" "Route /api/catalogue présente"
contient k8s/securite/ingress.yaml "path: /api/publicite/partenaires" "Route API partenaire publicité présente"
contient k8s/securite/ingress.yaml "name: clients" "Backend Clients présent"
contient k8s/securite/ingress.yaml "name: catalogue" "Backend Catalogue présent"
contient k8s/securite/middlewares.yaml "name: api-strip-prefix" "Middleware StripPrefix déclaré"
contient k8s/securite/middlewares.yaml "- /api" "Préfixe /api retiré"
contient k8s/securite/ingress.yaml "collector-api-strip-prefix@kubernetescrd" "Middleware StripPrefix associé à l'Ingress API"

contient k8s/securite/middlewares.yaml "accessControlAllowOriginList:" "Liste blanche CORS configurée"
contient k8s/securite/middlewares.yaml "- https://collector.localhost" "CORS limité à l'origine officielle"
contient k8s/securite/middlewares.yaml "name: api-rate-limit" "Rate limit configuré"
contient k8s/securite/middlewares.yaml "name: api-buffering" "Limite de taille des requêtes configurée"
absent k8s/securite/ingress.yaml "/admin" "Aucune route Keycloak admin publiée"
absent k8s/securite/ingress.yaml "/actuator" "Aucune route Actuator publiée"
absent k8s/securite/ingress.yaml "/dashboard" "Aucun dashboard Traefik publié"

contient k8s/securite/network-policies.yaml "name: clients-ingress" "NetworkPolicy Clients dédiée"
contient k8s/securite/network-policies.yaml "name: catalogue-ingress" "NetworkPolicy Catalogue dédiée"
contient k8s/securite/network-policies.yaml "kubernetes.io/metadata.name: traefik" "Traefik autorisé comme entrée"
contient k8s/securite/network-policies.yaml "kubernetes.io/metadata.name: monitoring" "Prometheus autorisé pour les métriques"
absent k8s/securite/network-policies.yaml "name: gateway-ingress" "Ancienne NetworkPolicy Gateway supprimée"
absent k8s/securite/network-policies.yaml "app.kubernetes.io/name: gateway" "Aucun pod Gateway autorisé par les policies"

for fichier in k8s/app/clients.yaml k8s/app/catalogue.yaml; do
  contient "$fichier" "runAsNonRoot: true" "$fichier : non-root activé"
  contient "$fichier" "runAsUser: 10001" "$fichier : UID non-root fixe"
  contient "$fichier" "readOnlyRootFilesystem: true" "$fichier : filesystem racine read-only"
  contient "$fichier" "allowPrivilegeEscalation: false" "$fichier : élévation de privilèges désactivée"
  contient "$fichier" "type: RuntimeDefault" "$fichier : seccomp RuntimeDefault"
  contient "$fichier" "drop:" "$fichier : bloc de suppression de capabilities présent"
  contient "$fichier" "ALL" "$fichier : toutes les capabilities supprimées"
done
contient services/clients/Dockerfile "USER 10001:10001" "Image Clients exécutée avec UID/GID numérique"
contient services/catalogue/Dockerfile "USER 10001:10001" "Image Catalogue exécutée avec UID/GID numérique"
contient k8s/app/clients.yaml "mountPath: /tmp" "Clients dispose d'un volume temporaire explicite"
contient k8s/app/catalogue.yaml "mountPath: /tmp" "Catalogue dispose d'un volume temporaire explicite"


# Egress is deny-by-default for application workloads; only DNS and declared
# service dependencies are opened. Runtime connectivity is tested separately.
contient k8s/securite/network-policies.yaml "name: collector-default-deny-egress" "Egress Collector refusé par défaut"
contient k8s/securite/network-policies.yaml "name: collector-dns-egress" "Egress DNS dédié déclaré"
contient k8s/securite/network-policies.yaml "k8s-app: kube-dns" "Seuls les pods CoreDNS sont autorisés pour DNS"
contient k8s/securite/network-policies.yaml "name: clients-egress" "Egress Clients dédié"
contient k8s/securite/network-policies.yaml "name: catalogue-egress" "Egress Catalogue dédié"
contient k8s/securite/network-policies.yaml "name: keycloak-egress" "Egress Keycloak dédié"
contient k8s/securite/network-policies.yaml "name: chat-ingress" "Ingress Chat autorisé depuis Traefik et monitoring"
contient k8s/securite/network-policies.yaml "name: chat-egress" "Egress Chat limité à PostgreSQL, Keycloak et Catalogue"
contient k8s/securite/network-policies.yaml "name: chat-db-bootstrap-egress" "Egress du Job bootstrap limité à PostgreSQL"
contient k8s/securite/network-policies.yaml "app.kubernetes.io/name: chat-db-bootstrap" "Job bootstrap autorisé vers PostgreSQL"
contient k8s/securite/network-policies.yaml "name: traefik-backend-egress" "Egress Traefik limité aux backends"
contient k8s/securite/network-policies.yaml "name: catalogue-ingress" "Ingress Catalogue autorisé"
contient k8s/securite/network-policies.yaml "name: keycloak-ingress" "Ingress Keycloak autorisé"
contient k8s/securite/network-policies.yaml "app.kubernetes.io/name: chat" "Chat peut joindre Catalogue et Keycloak selon les règles egress/ingress"
contient k8s/securite/network-policies.yaml "port: 8083" "Traefik peut joindre le backend Chat sur 8083"
contient k8s/securite/network-policies.yaml "namespace: traefik" "Policy egress appliquée dans le namespace Traefik"
absent k8s/securite/network-policies.yaml "cidr: 0.0.0.0/0" "Aucune règle egress IPv4 ouverte à tout Internet"
absent k8s/securite/network-policies.yaml "cidr: ::/0" "Aucune règle egress IPv6 ouverte à tout Internet"
contient k8s/securite/network-policies.yaml "app.kubernetes.io/name: chat" "Traefik et PostgreSQL disposent des exceptions Chat nécessaires"
contient scripts/smoke-test-k8s-egress.sh "kubernetes.default.svc 443" "Smoke test vérifie l’accès de Traefik à l’API Kubernetes"


# Service Chat : déploiement, DB bootstrap, secrets et parcours PII.
contient k8s/app/kustomization.yaml "chat.yaml" "Chat inclus dans le Kustomize applicatif"
contient k8s/app/chat.yaml "containerPort: 8083" "Service Chat écoute sur 8083"
contient k8s/app/chat-db-bootstrap.yaml "kind: Job" "Job idempotent de création de la base Chat"
contient k8s/app/Makefile "chat-db-bootstrap.yaml" "Bootstrap PostgreSQL déclenché par le Makefile"
contient k8s/app/chat-db-bootstrap.yaml "argocd.argoproj.io/hook: Sync" "Bootstrap PostgreSQL rejoué par Argo CD"
contient k8s/argocd/values-argocd.yaml "type: ClusterIP" "Interface Argo CD non exposée hors du cluster"
contient k8s/argocd/project.yaml "https://github.com/MAALSICollabBLOC3/Collector.shop.git" "Projet Argo CD limité au dépôt du projet"
contient k8s/argocd/apps/collector.yaml "selfHeal: true" "Argo CD annule les modifications faites hors Git"
contient k8s/argocd/apps/collector.yaml "allowEmpty: false" "Argo CD refuse une synchronisation qui viderait le namespace"
contient docker/docker-compose.yml "service_completed_successfully" "Compose attend la migration de la base Chat"
contient scripts/k8s-up.ps1 "CHAT_CATALOGUE_INTERNAL_TOKEN" "Le script Windows génère les secrets Chat"
contient scripts/smoke-test.sh "Email et téléphone obfusqués bloqués" "Smoke test vérifie le filtrage PII du chat"
contient services/chat/Dockerfile "USER 10001:10001" "Image Chat non-root"
contient k8s/securite/network-policies.yaml "port: 8083" "Traefik autorisé à joindre Chat sur 8083"

# Kafka : broker interne, joignable uniquement par Clients et Catalogue.
contient k8s/app/kustomization.yaml "kafka.yaml" "Kafka inclus dans le Kustomize applicatif"
contient k8s/app/kafka.yaml "runAsNonRoot: true" "Broker Kafka non-root"
contient k8s/app/kafka.yaml "enableServiceLinks: false" "Variables KAFKA_* injectées par Kubernetes désactivées"
contient k8s/app/kafka.yaml "KAFKA_AUTO_CREATE_TOPICS_ENABLE" "Topics créés uniquement par leur service propriétaire"
contient k8s/securite/network-policies.yaml "name: kafka-ingress" "Ingress Kafka limité à Clients et Catalogue"
contient k8s/securite/network-policies.yaml "port: 9092" "Clients et Catalogue autorisés vers Kafka sur 9092"


section_contient k8s/securite/network-policies.yaml catalogue-ingress "app.kubernetes.io/name: chat" "Catalogue autorise le pod Chat sur le port interne"
section_contient k8s/securite/network-policies.yaml keycloak-ingress "app.kubernetes.io/name: chat" "Keycloak autorise le pod Chat pour le JWKS"
section_contient k8s/securite/network-policies.yaml traefik-backend-egress "app.kubernetes.io/name: chat" "Traefik peut joindre le backend Chat"
section_contient k8s/securite/network-policies.yaml traefik-backend-egress "port: 8083" "Traefik autorisé sur le port HTTP Chat 8083"
contient k8s/app/chat.yaml "app.kubernetes.io/part-of: collector-shop" "Service Chat sélectionnable par le ServiceMonitor"
printf '\nTous les contrôles statiques Kubernetes sont passés.\n'
