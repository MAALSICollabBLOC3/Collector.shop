# ADR 003 — Minikube comme environnement Kubernetes cible

- **Statut :** accepté
- **Date :** 2026-12-06
- **Contexte :** le projet doit démontrer un déploiement Kubernetes local et reproductible sans nécessiter un cluster cloud.
- **Décision :** utiliser Minikube avec Calico comme CNI afin d'appliquer les NetworkPolicies. Installer cert-manager, Traefik et la stack de monitoring avec des charts Helm versionnés ; déployer les workloads applicatifs avec Kustomize.
- **Conséquences :** les images doivent être disponibles dans l'environnement Minikube. Les secrets sont injectés depuis la configuration locale vers des Secrets Kubernetes. Les tests applicatifs tournent dans la CI ; les contrôles de runtime TLS/réseau sont lancés par un smoke test séparé sur Minikube.
- **Fichiers correspondants :** `k8s/`, `scripts/k8s-up.ps1`, `scripts/smoke-test-k8s.sh`, `scripts/test-k8s-security.sh`.

Le cluster local est un environnement de démonstration. La CA auto-signée et le stockage natif des Secrets Kubernetes ne constituent pas une configuration de production.
