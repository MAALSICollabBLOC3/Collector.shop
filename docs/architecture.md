# Architecture de l’application

## Vue générale

Le dépôt est organisé en monorepo. Keycloak fournit l'authentification OIDC et les JWT. Les services Clients et Catalogue sont responsables de leur propre validation JWT et des autorisations métier.

Deux modes d'exécution coexistent :
- **Docker Compose / tests E2E** : le navigateur appelle la Spring Cloud Gateway ; celle-ci effectue un premier contrôle JWT/CORS puis route vers Clients et Catalogue. Les services vérifient à nouveau le JWT (défense en profondeur).
- **Minikube / démonstration Kubernetes** : Traefik est l'unique point d'entrée et joue le rôle de reverse proxy/API gateway. Il termine TLS, applique les middlewares (headers, CORS, rate limit, buffering) et route directement vers les services métier. La Spring Cloud Gateway n'est pas déployée sur Kubernetes.

## Chaîne de requêtes Kubernetes

```text
Navigateur
  ├── https://collector.localhost/                 → Traefik → frontend:8080
  ├── https://collector.localhost/api/clients/**   → Traefik → StripPrefix(/api) → clients:8081
  ├── https://collector.localhost/api/catalogue/** → Traefik → StripPrefix(/api) → catalogue:8082
  ├── https://collector.localhost/api/publicite/partenaires/** → Traefik → StripPrefix(/api) → catalogue:8082
  └── https://auth.collector.localhost/realms/**   → Traefik → keycloak:8080

Clients / Catalogue ── validation JWT + rôles ──→ Keycloak (JWKS interne)
Clients / Catalogue ── accès données ───────────→ PostgreSQL
```

Les services applicatifs sont des Services `ClusterIP`. Les NetworkPolicies Calico limitent les connexions entrantes aux pods Traefik et aux consommateurs internes prévus. La base PostgreSQL n'est accessible que depuis Clients, Catalogue et Keycloak. L'egress des pods n'est pas encore restreint.

## Composants et code

| Composant | Rôle | Emplacement |
|---|---|---|
| Front Angular | Interface navigateur et OIDC | `frontend/src/`, `frontend/Dockerfile` |
| Traefik | Entrée Kubernetes, TLS, routage, CORS, headers et rate limit | `k8s/securite/values-traefik.yaml`, `k8s/securite/ingress.yaml`, `k8s/securite/middlewares.yaml` |
| Spring Cloud Gateway | Entrée API dans Docker Compose et tests | `gateway/src/`, `gateway/Dockerfile` |
| Clients | Profils acheteur/vendeur, vérification JWT et rôle ACHETEUR | `services/clients/src/`, `k8s/app/clients.yaml` |
| Catalogue | Lecture publique, gestion VENDEUR et contrôle de propriété | `services/catalogue/src/`, `k8s/app/catalogue.yaml` |
| Keycloak | Authentification, émission des JWT et rôles | `keycloak/`, `k8s/app/keycloak.yaml` |
| PostgreSQL | Persistance des services | `database/`, `k8s/app/postgres.yaml` |
| Kafka | Événements entre services (pseudo des vendeurs : Clients → Catalogue) | `docker/docker-compose.yml`, `k8s/app/kafka.yaml`, `services/*/src/main/java/**/evenement/` |
| Observabilité | Prometheus, Grafana, Loki, Alloy | `k8s/monitoring/`, `docker/docker-compose.monitoring.yml` |
| Sécurité Kubernetes | cert-manager, TLS local, Traefik et NetworkPolicies | `k8s/securite/` |

## Événements entre services (Kafka)

Les services ne s'appellent pas pour lire les données des autres : le propriétaire de la donnée publie un événement, les autres en gardent une copie locale. Voir [ADR 005](./decisions/005-kafka-evenements.md).

```text
Clients ── clients.pseudo.v1 {clientId, pseudo, modifieLe} ──→ Kafka ──→ Catalogue
           (création du profil, changement de pseudo)                    table vendeur + article.vendeur_pseudo
```

Le catalogue renvoie `vendeurPseudo` dans chaque article (null tant que le pseudo n'est pas reçu). Kafka tourne dans Docker Compose et sur Kubernetes (`k8s/app/kafka.yaml`, accessible seulement depuis Clients et Catalogue).

## Contrôles d'accès

- Clients vérifie la signature et l'émetteur du JWT avec les clés JWKS de Keycloak et exige le rôle `ACHETEUR` sur `/clients/me/**`.
- Catalogue expose en lecture publique les catégories et les articles en vente ; les opérations de gestion nécessitent le rôle `VENDEUR`.
- Catalogue contrôle aussi que le vendeur connecté est propriétaire de l'article modifié ou retiré.
- Le navigateur n'accède pas directement aux adresses ClusterIP. Le routage externe est limité à Traefik.

## Observabilité

Les métriques Actuator des services Clients et Catalogue et de Keycloak sont collectées par Prometheus. Traefik fournit ses propres métriques et son ServiceMonitor. La Spring Cloud Gateway reste testée dans l'environnement Compose, mais son ServiceMonitor Kubernetes n'est plus créé.

Voir [authentification](./authentification.md), [déploiement](./deploiement.md), [monitoring](./monitoring.md) et [politique de sécurité](./securite/politique-securite.md).
