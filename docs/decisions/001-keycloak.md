# ADR 001 — Keycloak pour l’authentification

- **Statut :** proposé
- **Contexte :** l’application comprend un front Angular et plusieurs API Spring Boot qui doivent partager une authentification et des rôles.
- **Décision :** utiliser Keycloak comme fournisseur OpenID Connect, versionner la configuration du realm, et émettre des JWT validés par la gateway et les services.
- **Conséquences :** le front gère le flux utilisateur OIDC ; la gateway et les services valident les signatures via JWKS et contrôlent les rôles ; les secrets restent dans les environnements ou secrets de déploiement. L’issuer validé dans le JWT doit rester cohérent avec l’adresse publique du fournisseur, même si les clés JWKS sont récupérées par une URL interne.
- **Fichiers correspondants :** `keycloak/realm-export.json`, `keycloak/realm-test.json`, `frontend/src/app/core/auth/`, `gateway/src/main/java/com/projet/gateway/config/`, `services/*/src/main/java/com/projet/*/config/`, `k8s/keycloak/`.

Ce choix suit l’architecture du PDF. La configuration citée doit encore être implémentée.