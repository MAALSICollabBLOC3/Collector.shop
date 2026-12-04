#!/bin/bash
# Copie de database/init/01-create-databases.sh (Docker Compose) : Kustomize ne lit
# que les fichiers situés sous k8s/. Garder les deux versions identiques.
# Exécuté automatiquement par l'image PostgreSQL au PREMIER démarrage (volume vide).
# Crée une base logique et un utilisateur dédié par composant (ADR 002).
# Les schémas métier sont ensuite gérés par chaque service (Flyway), pas ici.
set -euo pipefail

psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" <<-EOSQL
    CREATE USER keycloak WITH PASSWORD '${KEYCLOAK_DB_PASSWORD}';
    CREATE DATABASE keycloak OWNER keycloak;

    CREATE USER clients WITH PASSWORD '${CLIENTS_DB_PASSWORD}';
    CREATE DATABASE clients OWNER clients;

    CREATE USER catalogue WITH PASSWORD '${CATALOGUE_DB_PASSWORD}';
    CREATE DATABASE catalogue OWNER catalogue;

    -- Moindre privilège : par défaut PostgreSQL autorise tout utilisateur à se
    -- connecter à toute base. Chaque base n'est accessible qu'à son propriétaire.
    REVOKE CONNECT ON DATABASE keycloak FROM PUBLIC;
    REVOKE CONNECT ON DATABASE clients  FROM PUBLIC;
    REVOKE CONNECT ON DATABASE catalogue FROM PUBLIC;
EOSQL
