# Documentation et correspondance avec l’arborescence

Ce dossier organise la documentation de l’architecture présentée dans [`../arborescence-projet-microservices.pdf`](../arborescence-projet-microservices.pdf). Les chemins de code et de configuration indiqués ci-dessous sont les fichiers correspondants dans le dépôt.

## Correspondance des parties du PDF

| Partie du PDF | Documentation correspondante | Fichiers du projet |
| --- | --- | --- |
| Architecture de l’application (p. 1) | [architecture.md](./architecture.md) | `frontend/`, `gateway/`, `services/`, `keycloak/`, `database/`, `k8s/`, `docker/` |
| Cycle de développement et vue d’ensemble (p. 2) | [cicd.md](./cicd.md), [tests.md](./tests.md), [deploiement.md](./deploiement.md) | `.github/workflows/ci-cd.yml`, `scripts/`, `docker/`, `k8s/`, `tests/` |
| Documentation du projet (p. 3) | ce fichier et les pages ci-dessous | `docs/`, `docs/images/`, `docs/decisions/` |
| Front-end Angular (p. 3–4) | [architecture.md](./architecture.md), [authentification.md](./authentification.md), [tests.md](./tests.md) | `frontend/src/`, `frontend/Dockerfile`, `frontend/package.json` |
| Gateway (p. 4) | [architecture.md](./architecture.md), [authentification.md](./authentification.md), [tests.md](./tests.md) | `gateway/src/`, `gateway/Dockerfile`, `gateway/pom.xml` |
| Microservices produits, commandes et paiements (p. 4–6) | [architecture.md](./architecture.md), [authentification.md](./authentification.md), [tests.md](./tests.md), [ADR 002](./decisions/002-database-per-service.md) | `services/produits/`, `services/commandes/`, `services/paiements/` |
| Keycloak et bases de données (p. 6) | [authentification.md](./authentification.md), [architecture.md](./architecture.md), [ADR 001](./decisions/001-keycloak.md), [ADR 002](./decisions/002-database-per-service.md) | `keycloak/`, `database/init/`, `k8s/keycloak/`, `k8s/database/` |
| Docker Compose et Minikube (p. 6–7) | [deploiement.md](./deploiement.md), [ADR 003](./decisions/003-minikube.md) | `docker/`, `k8s/`, `scripts/` |
| Monitoring (p. 1 et 7) | [monitoring.md](./monitoring.md) | `k8s/monitoring/`, `docker/docker-compose.monitoring.yml`, `scripts/deploy-monitoring.sh` |
| Tests unitaires, intégration, E2E, smoke et performance (p. 2, 5, 7–8) | [tests.md](./tests.md) | `frontend/src/**/*.spec.ts`, `gateway/src/test/`, `services/*/src/test/`, `tests/` |
| Automatisation (p. 7–8) | [cicd.md](./cicd.md), [deploiement.md](./deploiement.md), [tests.md](./tests.md) | `.github/workflows/ci-cd.yml`, `scripts/` |
| Repères et ordre d’exécution (p. 8) | [architecture.md](./architecture.md), [deploiement.md](./deploiement.md), [tests.md](./tests.md), [cicd.md](./cicd.md) | `scripts/run-all-tests.sh`, `scripts/sonar-analyse.sh`, `scripts/build-images.sh`, `scripts/run-e2e.sh`, `scripts/deploy-app.sh`, `scripts/smoke-test-k8s.sh` |

## État des fichiers

Le PDF décrit une structure cible, pas la preuve que chaque composant est déjà exécutable. Aucun composant technique n'est actuellement implémenté : les fichiers applicatifs, les POM Maven, les fichiers npm, les manifestes Kubernetes, les fichiers Docker Compose, les scripts et les fichiers de test sont des emplacements vides.

Le workflow `.github/workflows/ci-cd.yml` n'est pas encore présent dans le dépôt. Les scripts [run-all-tests.sh](../scripts/run-all-tests.sh), [sonar-analyse.sh](../scripts/sonar-analyse.sh) et [build-images.sh](../scripts/build-images.sh) sont également vides et ne peuvent donc pas exécuter les traitements annoncés.

Les pages distinguent clairement l’architecture cible des éléments effectivement configurés. Les ADR décrivent les décisions proposées dans le PDF et sont marquées comme proposées. SonarCloud est l'outil d'analyse retenu ; aucune instance locale SonarQube n'est prévue pour ce projet.

## Pages de documentation

- [Architecture](./architecture.md)
- [Authentification](./authentification.md)
- [Déploiement](./deploiement.md)
- [Monitoring](./monitoring.md)
- [Tests](./tests.md)
- [CI/CD](./cicd.md)
- [Décisions d’architecture (ADR)](./decisions/)
