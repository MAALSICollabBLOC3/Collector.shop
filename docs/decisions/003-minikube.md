# ADR 003 — Minikube comme environnement Kubernetes cible

- **Statut :** proposé
- **Contexte :** le projet doit pouvoir démontrer un déploiement Kubernetes local et reproductible sans nécessiter un cluster cloud.
- **Décision :** utiliser Minikube pour héberger l’application et ses composants, avec des manifestes Kubernetes versionnés. Installer la stack de monitoring séparément avec Helm.
- **Conséquences :** les images doivent être disponibles dans l’environnement Minikube ; l’Ingress donne accès au front, à l’API et à Keycloak. Les valeurs d’environnement et secrets sont injectés par ConfigMaps et Secrets. Les tests smoke s’exécutent contre les endpoints exposés.
- **Fichiers correspondants :** `k8s/`, `scripts/minikube-setup.sh`, `scripts/load-images.sh`, `scripts/deploy-app.sh`, `scripts/deploy-monitoring.sh`, `scripts/smoke-test-k8s.sh`.

Les fichiers cités définissent l’emplacement prévu pour cette décision. Les manifestes et scripts de déploiement doivent encore être implémentés.