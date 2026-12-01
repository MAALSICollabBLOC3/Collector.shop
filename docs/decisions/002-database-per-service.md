# ADR 002 — Une base logique par service

- **Statut :** proposé
- **Contexte :** les services produits, commandes et paiements doivent pouvoir gérer leurs données et migrations sans partager leur schéma métier.
- **Décision :** conserver une instance PostgreSQL commune dans l’environnement cible, avec une base logique et un utilisateur dédiés par service, ainsi qu’une base distincte pour Keycloak. Chaque service est propriétaire de son schéma et de ses migrations Flyway.
- **Conséquences :** les services ne partagent pas directement leurs tables ; les identifiants de connexion doivent être distincts et stockés comme secrets. `database/` ne crée que les bases et utilisateurs, tandis que les migrations résident dans chaque service.
- **Fichiers correspondants :** `database/init/01-create-databases.sql`, `services/*/src/main/resources/db/migration/`, `k8s/database/`, `k8s/services/*/*-secret.yaml`.

Cette décision correspond au modèle « une base logique par service » illustré dans le PDF ; elle ne signifie pas une instance PostgreSQL séparée pour chaque service.