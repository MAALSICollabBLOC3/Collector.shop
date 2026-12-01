# Architecture de l’application

> **Statut : architecture cible.** Cette page reprend l’architecture du PDF. Les chemins cités existent dans l’arborescence, mais la majorité des fichiers de code et de configuration sont encore des emplacements vides.

## Vue générale

Le dépôt est organisé en monorepo. Le navigateur accède à l’application par l’Ingress Minikube : le front Angular est servi par nginx, l’API passe par la gateway Spring Cloud Gateway, et l’authentification est confiée à Keycloak. La gateway valide les JWT à l’aide des clés JWKS de Keycloak puis achemine les requêtes vers les services métier.

Les services **produits**, **commandes** et **paiements** sont des applications Spring Boot indépendantes. Ils partagent l’instance PostgreSQL, mais utilisent chacun leur propre base logique. Keycloak dispose également de sa base. Le monitoring cible Prometheus et Grafana, avec Loki pour les logs et Tempo pour les traces.

## Correspondance des composants

| Composant | Rôle dans l’architecture | Fichiers correspondants |
| --- | --- | --- |
| Front Angular | Interface navigateur et configuration d’URL | `frontend/src/`, `frontend/src/assets/config.json`, `frontend/Dockerfile`, `frontend/nginx.conf` |
| Gateway | Entrée de l’API, sécurité JWT, CORS et routage | `gateway/src/main/java/com/projet/gateway/`, `gateway/src/main/resources/`, `gateway/Dockerfile` |
| Produits | Catalogue, accès aux données et migrations | `services/produits/src/`, `services/produits/Dockerfile`, `services/produits/pom.xml` |
| Commandes | Commandes et appel au service produits | `services/commandes/src/`, notamment `client/ProduitClient.java` et `config/OAuth2ClientConfig.java` |
| Paiements | Traitement métier des paiements | `services/paiements/src/` |
| Keycloak | Realm, clients et rôles d’authentification | `keycloak/realm-export.json`, `keycloak/realm-test.json` |
| PostgreSQL | Création des bases logiques et stockage Kubernetes | `database/init/01-create-databases.sql`, `k8s/database/` |
| Docker Compose | Environnement local de test | `docker/docker-compose.yml`, `docker/config/frontend-config.json` |
| Minikube | Déploiement cible de l’application | `k8s/namespace.yaml`, `k8s/ingress.yaml`, `k8s/frontend/`, `k8s/gateway/`, `k8s/services/`, `k8s/keycloak/`, `k8s/database/` |
| Observabilité | Métriques, tableaux de bord, logs et traces | `k8s/monitoring/`, `docker/docker-compose.monitoring.yml` |

## Organisation d’un service métier

Le PDF prévoit un Dockerfile par composant codé et un schéma de base géré au sein de chaque service par Flyway. Les fichiers de migration se trouvent sous `services/<service>/src/main/resources/db/migration/`. Le dossier `database/` est réservé à la création des bases et utilisateurs initiaux, pas aux migrations métier.

Les profils `application-docker.yml`, `application-k8s.yml` et `application.yml` sont prévus dans `services/*/src/main/resources/` et `gateway/src/main/resources/`. Les valeurs propres à un environnement doivent y être séparées des secrets, fournis par variables d’environnement ou Secrets Kubernetes.

## Documentation associée

- Les flux d’authentification sont décrits dans [authentification.md](./authentification.md).
- Les environnements sont décrits dans [deploiement.md](./deploiement.md).
- Les outils d’observabilité sont décrits dans [monitoring.md](./monitoring.md).
- Les choix structurants sont consignés dans [`decisions/`](./decisions/).