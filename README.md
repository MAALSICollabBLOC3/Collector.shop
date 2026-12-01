# Collector.shop

Documentation du projet : [docs/README.md](./docs/README.md).

> État actuel : la documentation décrit une architecture cible. Les composants applicatifs, les manifestes de déploiement et les scripts techniques sont encore principalement des emplacements vides. L'outil d'analyse retenu est SonarCloud.

## Démarrage local

Prérequis : Docker (avec Docker Compose v2).

```bash
cd docker
cp .env.example .env          # puis changer les mots de passe
docker compose up -d --build  # construit les images des services puis démarre tout
docker compose ps             # attendre "healthy" partout
```

| Composant | Adresse |
| --- | --- |
| **API (gateway)** | http://localhost:8080/api/... : seule porte d'entrée de l'API |
| Console Keycloak | http://localhost:8180 (identifiants : `KEYCLOAK_ADMIN` / `KEYCLOAK_ADMIN_PASSWORD` du `.env`) |

Les services métier (`clients`, …) ne publient aucun port : ils ne sont joignables que via la gateway.

Comptes de test du realm `collector` (développement uniquement) :

| Email | Mot de passe | Rôles |
| --- | --- | --- |
| acheteur@collector.test | `Acheteur#2026` | ACHETEUR |
| vendeur@collector.test | `Vendeur#2026!` | ACHETEUR, VENDEUR |
| admin@collector.test | `Admin#Collector2026` | ACHETEUR, ADMIN |

Le realm et les bases ne sont créés qu'au premier démarrage. Pour tout réinitialiser : `docker compose down -v`.

### Service `clients` (profils)

Prérequis supplémentaire : Java 25 (pour lancer les tests ou le service hors Docker).

```bash
# Tests (unitaires + API sur un PostgreSQL éphémère via Testcontainers)
cd services/clients && ./mvnw test

# Appeler l'API avec un vrai token Keycloak
TOKEN=$(curl -s -X POST http://localhost:8180/realms/collector/protocol/openid-connect/token \
  -d client_id=collector-dev-cli -d grant_type=password \
  -d username=acheteur@collector.test --data-urlencode 'password=Acheteur#2026' | jq -r .access_token)

curl -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/clients/me
```

| Méthode | Chemin (via la gateway) | Rôle requis | Description |
| --- | --- | --- | --- |
| GET | `/api/clients/me` | ACHETEUR | Profil de la personne connectée (créé à la première visite) |
| PUT | `/api/clients/me` | ACHETEUR | Modifier pseudo, prénom, nom, langue |
| PUT | `/api/clients/me/interets` | ACHETEUR | Remplacer la liste des centres d'intérêt |

### Gateway

Point d'entrée unique (Spring Cloud Gateway) : routage `/api/<service>/**` vers le service, vérification du JWT, CORS (origine autorisée : `http://localhost:4200`).

```bash
cd gateway && ./mvnw test     # routage, sécurité et CORS
```

### Développement hors Docker

Pour lancer un composant Java sur sa machine (débogage) : arrêter son conteneur (`docker compose stop gateway` ou `clients`), puis `./mvnw spring-boot:run` dans son dossier. En local, la gateway route vers `http://localhost:8081` : lancer alors aussi `clients` en local.

## Membres
Fouade
Myrieme
Yann
Ramsses
Christopher
