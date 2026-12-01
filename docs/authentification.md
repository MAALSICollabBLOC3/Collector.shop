# Authentification et autorisation

> **Statut : conception cible.** Les emplacements décrits existent dans le dépôt, mais les fichiers applicatifs et de configuration concernés sont actuellement vides.

## Flux prévu

1. Le navigateur utilise le client Angular configuré pour OpenID Connect et Keycloak.
2. Keycloak authentifie l’utilisateur et émet un JWT.
3. Le front transmet le jeton à l’API via l’intercepteur HTTP.
4. La gateway valide le JWT avec les clés publiques JWKS de Keycloak, puis route la requête.
5. Les services appliquent les règles d’accès par rôle. Pour les appels de commandes vers le service produits, le PDF prévoit un jeton OAuth2 en `client_credentials`.

L’URL JWKS utilisée pour récupérer les clés peut être interne au cluster, tandis que l’issuer validé doit correspondre à l’issuer public présent dans le jeton. Cette distinction doit être conservée dans la configuration de la gateway et des services.

## Fichiers correspondants

| Fonction | Fichiers |
| --- | --- |
| Realm, clients, rôles et comptes de test | `keycloak/realm-export.json`, `keycloak/realm-test.json` |
| Client OIDC, connexion et état utilisateur Angular | `frontend/src/app/core/auth/auth.config.ts`, `frontend/src/app/core/auth/auth.service.ts` |
| Protection des routes et rôles côté front | `frontend/src/app/core/auth/auth.guard.ts`, `frontend/src/app/core/auth/role.guard.ts`, `frontend/src/app/app.routes.ts` |
| Ajout du Bearer token et gestion des erreurs HTTP | `frontend/src/app/core/interceptors/auth.interceptor.ts`, `frontend/src/app/core/interceptors/error.interceptor.ts` |
| Validation du JWT et CORS à la gateway | `gateway/src/main/java/com/projet/gateway/config/JwtConfig.java`, `SecurityConfig.java`, `CorsConfig.java` |
| Contrôle d’accès et conversion des rôles dans les services | `services/*/src/main/java/com/projet/*/config/SecurityConfig.java`, `JwtConfig.java`, `KeycloakRoleConverter.java` |
| OAuth2 client pour les appels interservices | `services/commandes/src/main/java/com/projet/commandes/config/OAuth2ClientConfig.java`, `services/commandes/src/main/java/com/projet/commandes/client/ProduitClient.java` |
| Configuration Keycloak dans Minikube | `k8s/keycloak/keycloak-deployment.yaml`, `keycloak-service.yaml`, `keycloak-realm-configmap.yaml`, `keycloak-secret.yaml` |
| URL et configuration front en environnement | `frontend/src/assets/config.json`, `docker/config/frontend-config.json`, `k8s/frontend/frontend-configmap.yaml` |

Les fichiers de test associés sont sous `frontend/src/app/core/auth/*.spec.ts` et `gateway/src/test/`. Les services disposent de tests de contrôleur sous `services/*/src/test/java/`.

## Décision liée

Le choix de Keycloak et la gestion des jetons sont consignés dans [ADR 001 — Keycloak](./decisions/001-keycloak.md).