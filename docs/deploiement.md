# Déploiement

> **Orchestration locale : Minikube.** Docker Compose reste prévu pour les tests locaux hors cluster.

## Environnements prévus

### Docker Compose — optionnel

`docker/docker-compose.yml` est destiné à lancer PostgreSQL, Keycloak, les services, la gateway et le front. Les configurations optionnelles sont séparées :

- `docker/docker-compose.monitoring.yml` : monitoring local.
- `docker/config/frontend-config.json` : configuration du front pour Compose.

### Minikube — environnement local

Les manifestes Kubernetes sont regroupés sous `k8s/` :

- `k8s/namespace.yaml` et `k8s/ingress.yaml` : namespace et accès HTTP.
- `k8s/database/` : secret, PVC, StatefulSet, Service et ConfigMap d’initialisation PostgreSQL.
- `k8s/keycloak/` : secret, realm, Deployment et Service.
- `k8s/gateway/` et `k8s/services/{produits,commandes,paiements}/` : configuration, Deployment, Service et secrets applicatifs.
- `k8s/frontend/` : ConfigMap, Deployment et Service.
- `k8s/monitoring/` : paramètres Helm, ServiceMonitors, règles et tableaux de bord.

Les composants applicatifs sont déployés avec des manifestes Kubernetes ; la stack de monitoring est installée avec Helm via `scripts/deploy-monitoring.sh`.

## Ordre de déploiement visé

1. Préparer Minikube et son addon Ingress.
2. Charger ou construire les images Docker des composants.
3. Déployer PostgreSQL, puis Keycloak.
4. Déployer la gateway, les services métier et le front.
5. Installer le monitoring avec `./scripts/deploy-monitoring.sh` et accéder à Grafana via `kubectl port-forward`.
6. Exécuter les tests smoke via l’Ingress.

Les scripts prévus pour automatiser ces étapes sont `scripts/minikube-setup.sh`, `scripts/build-images.sh`, `scripts/load-images.sh`, `scripts/deploy-app.sh`, `scripts/deploy-monitoring.sh` et `scripts/smoke-test-k8s.sh`. Le monitoring dispose de son script Helm ; les autres étapes restent à automatiser.

## Configuration et secrets

Le modèle de variables Docker est `.env.example` à la racine. Les secrets Kubernetes sont prévus dans `k8s/database/`, `k8s/keycloak/` et `k8s/services/*/`. Les secrets ne doivent pas être inscrits dans les ConfigMaps ni dans le code source.

Les profils Spring prévus sont `application-docker.yml` et `application-k8s.yml` dans `gateway/src/main/resources/` et `services/*/src/main/resources/`. Ils doivent ne contenir que les différences propres à l’environnement.

## Outils et documentation associée

- Choix de Minikube : [ADR 003 — Minikube](./decisions/003-minikube.md).
- Choix de séparation des bases : [ADR 002 — base logique par service](./decisions/002-database-per-service.md).
- Cycle CI : [cicd.md](./cicd.md).
- Tests avant/après déploiement : [tests.md](./tests.md).