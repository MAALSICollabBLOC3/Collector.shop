# Authentification et autorisation

## Flux OIDC et JWT sur Kubernetes

1. Le navigateur Angular redirige l'utilisateur vers Keycloak (OpenID Connect).
2. Keycloak authentifie l'utilisateur et émet un JWT.
3. Le front transmet le JWT dans l'en-tête `Authorization: Bearer`.
4. Traefik route la requête HTTPS vers le service Clients ou Catalogue. Traefik n'est pas présenté comme validateur JWT : le contrôle d'authentification est exécuté par chaque service.
5. Clients et Catalogue valident la signature et l'émetteur du JWT via les clés JWKS de Keycloak puis vérifient les rôles métier.
6. Catalogue vérifie en plus que le vendeur connecté est propriétaire de l'article modifié ou retiré.

Le profil Kubernetes configure l'issuer public `https://auth.collector.localhost/realms/collector` et l'URL JWKS interne `http://keycloak:8080/realms/collector/protocol/openid-connect/certs`. Le claim d'émetteur doit correspondre à l'adresse publique du token ; les clés sont récupérées sur le réseau interne.

## Autorisations

| Service / route | Règle |
|---|---|
| `GET /clients/me` et opérations `/clients/me/**` | rôle `ACHETEUR` |
| `GET /catalogue/categories` | public |
| `GET /catalogue/articles` et `/catalogue/articles/{id}` | public |
| `GET /catalogue/mes-articles` | rôle `VENDEUR` |
| `POST /catalogue/articles` | rôle `VENDEUR` |
| `PUT /catalogue/articles/{id}` et `DELETE` | rôle `VENDEUR` + contrôle de propriété |
| autres chemins non explicitement autorisés | refusés |

Les rôles Keycloak du claim `realm_access.roles` sont convertis en autorités Spring (`ROLE_ACHETEUR`, `ROLE_VENDEUR`). Les tests `ProfilApiTest` et `CatalogueApiTest` vérifient les scénarios sans jeton (`401`), rôle insuffisant (`403`) et autorisation correcte.

## Routage selon l'environnement

- **Kubernetes** : Traefik route `/api/clients/**` vers Clients, `/api/catalogue/**` et `/api/publicite/partenaires/**` vers Catalogue, après retrait du préfixe `/api`. Le middleware CORS n'autorise que `https://collector.localhost`. Les services Clients et Catalogue valident eux-mêmes le JWT sur les routes métier. L'API partenaire est server-to-server et contrôle sa clé `X-Partner-Key` ainsi que le jeton d'audience consenti.
- **Docker Compose** : le front appelle Spring Cloud Gateway ; celle-ci vérifie le JWT et les règles CORS avant de router. Les services métier revérifient le JWT.

La gateway applicative reste une brique de l'environnement Compose et des tests ; elle ne possède plus de Deployment, Service ou ServiceMonitor Kubernetes.

## Fichiers correspondants

| Fonction | Fichiers |
|---|---|
| Realm, clients et rôles | `keycloak/realm-export.json`, `keycloak/realm-test.json` |
| Client OIDC et Bearer token Angular | `frontend/src/app/core/auth/`, `frontend/src/app/core/interceptors/auth.interceptor.ts` |
| CORS et routage Kubernetes | `k8s/securite/ingress.yaml`, `k8s/securite/middlewares.yaml` |
| Validation du JWT et rôles Clients | `services/clients/src/main/java/com/collector/clients/config/` |
| Validation du JWT et rôles Catalogue | `services/catalogue/src/main/java/com/collector/catalogue/config/` |
| Défense en profondeur Docker Compose | `gateway/src/main/java/com/collector/gateway/config/SecurityConfig.java` |
| Tests d'autorisation | `services/clients/src/test/`, `services/catalogue/src/test/`, `gateway/src/test/` |

Voir [ADR 001 — Keycloak](./decisions/001-keycloak.md).
