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
| **Application web** | http://localhost:4200 |
| **API (gateway)** | http://localhost:8080/api/... : seule porte d'entrée de l'API |
| Console Keycloak | http://localhost:8180 (identifiants : `KEYCLOAK_ADMIN` / `KEYCLOAK_ADMIN_PASSWORD` du `.env`) |

Les services métier (`clients`, `catalogue`) ne publient aucun port : ils ne sont joignables que via la gateway.

Comptes de test du realm `collector` (développement uniquement) :

| Email | Mot de passe | Rôles |
| --- | --- | --- |
| acheteur@collector.test | `Acheteur#2026` | ACHETEUR |
| vendeur@collector.test | `Vendeur#2026!` | ACHETEUR, VENDEUR |
| admin@collector.test | `Admin#Collector2026` | ACHETEUR, ADMIN |

Le realm et les bases ne sont créés qu'au premier démarrage. Pour tout réinitialiser : `docker compose down -v`.

> **Mise à jour depuis une version sans catalogue** : ajouter `CATALOGUE_DB_PASSWORD` dans `docker/.env` (voir `.env.example`), puis soit tout réinitialiser (`docker compose down -v`), soit créer la base à la main sans rien perdre :
>
> ```bash
> docker exec collector-postgres psql -U postgres \
>   -c "CREATE USER catalogue WITH PASSWORD '<valeur de CATALOGUE_DB_PASSWORD>'" \
>   -c "CREATE DATABASE catalogue OWNER catalogue" \
>   -c "REVOKE CONNECT ON DATABASE catalogue FROM PUBLIC"
> ```

**Vérifier que tout le MVP fonctionne** (une fois les conteneurs « healthy ») :

```bash
./scripts/smoke-test.sh       # depuis la racine du dépôt ; nécessite curl et jq
```

Le script teste les composants ensemble : disponibilité, refus sans token, CORS, parcours authentifié Keycloak → gateway → clients → PostgreSQL, catalogue (consultation publique, mise en vente par un vendeur, refus des coordonnées), et événements : un pseudo changé dans clients doit apparaître dans le catalogue via Kafka en moins de 30 secondes.

## Intégration continue (GitHub Actions)

Un seul workflow est déclenché par les pull requests vers `dev` ou `main` : **Pipeline** (`.github/workflows/pipeline.yml`). Chaque pull request exécute **toute** la CI, en appelant les autres workflows (réutilisables) **dans l'ordre** :

```
① CI clients · CI catalogue · CI gateway · CI frontend · Sécurité · Sonar ─► ② Images
   (en parallèle)                                                 (build, scan, bout en bout,
                                                                   publication ghcr.io si PR vers main)
```

| Workflow | Contenu |
| --- | --- |
| CI clients / CI catalogue / CI gateway / CI frontend | Build et tests du composant |
| Sécurité | Secrets (Gitleaks), dépendances (Trivy), analyse du code (CodeQL) ; aussi chaque lundi |
| Qualité (Sonar) | Analyse SonarQube Cloud de tout le dépôt (bugs, maintenabilité, duplication, couverture des tests) ; Quality Gate bloquante. Tableau de bord : [sonarcloud.io](https://sonarcloud.io/project/overview?id=MAALSICollabBLOC3_Collector.shop) |
| Images | Build des images, scan Trivy, test de bout en bout, publication sur `ghcr.io` (uniquement pour une pull request vers `main`) |

| Pull request vers | CI complète | Images construites et testées | Images publiées (`<commit>` et `latest`) |
| --- | --- | --- | --- |
| `dev` | oui | oui | non |
| `main` | oui | oui | **oui** |

Les fusions ne relancent pas la CI : la pull request a déjà tout vérifié.

« Images » ne démarre que si aucun test, contrôle de sécurité ni Quality Gate Sonar n'a échoué : une image n'est jamais publiée sans que tout soit vert. Chaque workflow peut aussi être lancé seul depuis l'onglet Actions (« Run workflow »).

Les mises à jour de dépendances sont faites manuellement (Dependabot désactivé) ; le workflow « Sécurité » signale chaque semaine les dépendances vulnérables.

Circuit des branches : branche de travail → pull request vers `dev` → pull request de `dev` vers `main`. Règle d'équipe : ne fusionner une pull request que si tous ses contrôles sont verts.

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

Événements publiés sur Kafka (topic `clients.profils`, clé = identifiant de la personne) : `ProfilMisAJour { clientId, pseudo, date }`, à la création du profil et à chaque changement de pseudo. Ils passent par une **outbox** : l'événement est écrit dans la table `evenement_sortant` dans la même transaction que le pseudo, puis publié toutes les 2 secondes. Si Kafka est arrêté, les événements attendent dans la table et partent à son retour : rien n'est perdu.

### Service `catalogue` (articles en vente)

```bash
cd services/catalogue && ./mvnw test
```

| Méthode | Chemin (via la gateway) | Rôle requis | Description |
| --- | --- | --- | --- |
| GET | `/api/catalogue/categories` | aucun | Les 10 catégories (mêmes codes que les centres d'intérêt du profil) |
| GET | `/api/catalogue/articles?categorie=&page=&taille=` | aucun | Articles en vente, du plus récent au plus ancien (50 par page au maximum) |
| GET | `/api/catalogue/articles/{id}` | aucun | Détail d'un article en vente |
| GET | `/api/catalogue/mes-articles` | VENDEUR | Articles de la personne connectée |
| POST | `/api/catalogue/articles` | VENDEUR | Mettre un article en vente (201) |
| PUT | `/api/catalogue/articles/{id}` | VENDEUR (propriétaire) | Modifier son article |
| DELETE | `/api/catalogue/articles/{id}` | VENDEUR (propriétaire) | Retirer son article de la vente (204) |

- Prix en centimes (entier), de 0,01 € à 100 000 €.
- `vendeurPseudo` : pseudo public du vendeur. Le catalogue en garde une copie (table `vendeur`), tenue à jour par les événements `ProfilMisAJour` du service clients (Kafka, groupe `catalogue`), sans jamais appeler clients ni lire sa base. Un message invalide est journalisé puis ignoré ; une erreur passagère (base indisponible) est réessayée sans perte.
- Le titre et la description refusent les coordonnées (email, téléphone, lien) : les échanges doivent passer par la plateforme.
- L'identifiant du vendeur n'est jamais renvoyé par l'API publique.

Côté front : page **Catalogue** (publique, filtre par catégorie) et page **Vendre** (connexion requise, rôle VENDEUR).

### Gateway

Point d'entrée unique (Spring Cloud Gateway) : routage `/api/<service>/**` vers le service, vérification du JWT, CORS (origine autorisée : `http://localhost:4200`).

```bash
cd gateway && ./mvnw test     # routage, sécurité et CORS
```

### Frontend (Angular 22)

Prérequis supplémentaires : Node.js 22, 24 ou 26+, Angular CLI.

```bash
cd frontend
npm ci
npx ng test --watch=false     # tests unitaires (Vitest)
```

- Connexion OpenID Connect (Authorization Code + PKCE) via `angular-auth-oidc-client` : librairie générique, passer de Keycloak à un autre fournisseur (Auth0…) ne demande que de changer la configuration.
- Configuration lue au démarrage dans `/config.json` : en développement `frontend/public/config.json`, dans le conteneur il est généré à partir des variables d'environnement (`API_URL`, `OIDC_AUTHORITY`, `OIDC_CLIENT_ID`, …). La même image sert dans tous les environnements.
- Le conteneur (nginx non root) ajoute une Content-Security-Policy stricte et les en-têtes de sécurité usuels.

### Développement hors Docker

Pour lancer un composant Java sur sa machine (débogage) : arrêter son conteneur (`docker compose stop gateway`, `clients` ou `catalogue`), puis `./mvnw spring-boot:run` dans son dossier. En local, la gateway route vers `http://localhost:8081` (clients) et `http://localhost:8082` (catalogue) : lancer alors aussi ces services en local.

Kafka (communication par événements entre services) est joignable depuis ce PC sur `localhost:9094`, et par les conteneurs sur `kafka:9092`. Ses topics sont déclarés dans `docker/kafka/topics.sh`.

Pour le front avec rechargement à chaud : `docker compose stop frontend`, puis `npm start` dans `frontend` (http://localhost:4200).

## Déploiement Kubernetes (Minikube)

Environnement « prod » local : toute l'application (PostgreSQL, Keycloak, clients, gateway, frontend) dans un cluster Minikube, à partir des images publiées sur ghcr.io, avec la supervision (Prometheus, Grafana, Alertmanager, Loki). Accès : https://collector.local et https://grafana.collector.local. Voir [k8s/README.md](./k8s/README.md) (Linux et Windows).

## Membres
Fouade
Myrieme
Yann
Ramsses
Christopher
