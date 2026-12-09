# Documentation Collector.shop

Ce dossier présente l'architecture réellement configurée, les procédures de développement, de test et de déploiement, ainsi que les décisions d'architecture.

## Documentation par thème

| Thème | Document | Contenu |
|---|---|---|
| Architecture | [architecture.md](./architecture.md) | Composants, chemins applicatifs et différences Compose / Kubernetes |
| Authentification | [authentification.md](./authentification.md) | Keycloak OIDC, JWT, rôles ACHETEUR / VENDEUR et tests 401/403 |
| Déploiement | [deploiement.md](./deploiement.md) | Docker, Minikube, cert-manager, Traefik et TLS |
| Monitoring | [monitoring.md](./monitoring.md) | Prometheus, Grafana, Loki, Alloy et ServiceMonitors |
| Tests | [tests.md](./tests.md) | Tests applicatifs, E2E, tests statiques et smoke Kubernetes |
| CI/CD | [cicd.md](./cicd.md) | Pipeline GitHub Actions et contrôles DevSecOps |
| Sécurité | [securite/](./securite/) | Politique, risques, incidents, preuves et schéma de soutenance |

## Documents de sécurité

- [Politique de sécurité](./securite/politique-securite.md)
- [Registre des risques](./securite/registre-risques.md)
- [Gestion des incidents](./securite/gestion-incidents.md)
- [Preuves des contrôles](./securite/preuves-controles.md)
- [Schéma DevSecOps pour la soutenance](./securite/schema-devsecops.md)

## Décisions d'architecture

Les décisions structurantes sont consignées dans [docs/decisions](./decisions/) :
- [ADR 001 — Keycloak](./decisions/001-keycloak.md)
- [ADR 002 — Une base logique par service](./decisions/002-database-per-service.md)
- [ADR 003 — Minikube](./decisions/003-minikube.md)
- [ADR 004 — Traefik comme API gateway Kubernetes](./decisions/004-traefik-api-gateway.md)

La documentation distingue ce qui est validé par les tests CI de ce qui nécessite une validation manuelle sur un cluster Minikube réel. La présence d'un manifeste ou d'une procédure n'est pas considérée comme preuve d'un déploiement réussi.
