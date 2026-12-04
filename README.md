# Collector.shop

Documentation du projet : [docs/README.md](./docs/README.md).

> État actuel : la documentation décrit une architecture cible. Les composants applicatifs, les manifestes de déploiement et les scripts techniques sont encore principalement des emplacements vides. Seule la stack de monitoring (Prometheus, Grafana, Alertmanager, Loki, Alloy, et Headlamp en option) est déployable sur Kubernetes. L'outil d'analyse retenu est SonarCloud.

## Monitoring

La stack de monitoring se déploie sur minikube à l'aide du [Makefile](./k8s/monitoring/Makefile) de `k8s/monitoring/`.

Elle comprend `kube-prometheus-stack` pour les métriques et les alertes, Loki pour le stockage des logs, et Alloy pour la collecte des logs des pods. Le déploiement applique aussi les ServiceMonitors des services, les règles d'alerte et les dashboards Grafana du projet. Les logs se consultent dans Grafana, via Explore > Loki.

La seule commande à lancer est le script [scripts/deploy-monitoring.sh](./scripts/deploy-monitoring.sh), depuis n'importe quel dossier. Il s'appuie sur le [Makefile](./k8s/monitoring/Makefile) de `k8s/monitoring/`, qu'on n'a pas à appeler soi-même.

Prérequis : `docker`, `kubectl` et `make`. Pour installer `helm` et `minikube`, lancez `./scripts/deploy-monitoring.sh install-tools`.

```bash
# Déploiement complet : minikube, namespace, dépôts Helm, secret Grafana, charts
# (Prometheus, Loki, Alloy), ServiceMonitors, alertes et dashboards
./scripts/deploy-monitoring.sh

# Accès aux interfaces par port-forward (une commande par terminal)
./scripts/deploy-monitoring.sh grafana       # http://localhost:3000
./scripts/deploy-monitoring.sh prometheus    # http://localhost:9090
./scripts/deploy-monitoring.sh alertmanager  # http://localhost:9093
```

Au premier déploiement, le mot de passe admin de Grafana est généré aléatoirement. Les identifiants (utilisateur `admin`) sont affichés à la fin de chaque déploiement, et `./scripts/deploy-monitoring.sh credentials` les réaffiche.

Les versions des charts Helm sont figées dans le Makefile (variables `*_VERSION`).

Pour voir toutes les cibles (statut, identifiants, désinstallation…), lancez `./scripts/deploy-monitoring.sh help`. Le détail de la stack est décrit dans [docs/monitoring.md](./docs/monitoring.md).

### Cartographie du cluster (Headlamp)

[Headlamp](https://headlamp.dev/) affiche la cartographie dynamique des instances du cluster dans sa vue **Map** : nœuds, Deployments, Pods, Services et leurs liens. Le graphe se met à jour en direct.

```bash
./scripts/deploy-monitoring.sh install-headlamp   # installation (non incluse dans le déploiement), affiche un jeton
./scripts/deploy-monitoring.sh headlamp           # affiche un nouveau jeton, puis http://localhost:4466
./scripts/deploy-monitoring.sh headlamp-token     # un autre jeton, si besoin
```

Le jeton donne les droits `cluster-admin`. Il est réservé au minikube local. Le détail se trouve dans [docs/monitoring.md](./docs/monitoring.md#cartographie-du-cluster-headlamp).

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

Les services métier (`clients`, …) ne publient aucun port : ils ne sont joignables que via la gateway.

Comptes de test du realm `collector` (développement uniquement) :

| Email | Mot de passe | Rôles |
| --- | --- | --- |
| acheteur@collector.test | `Acheteur#2026` | ACHETEUR |
| vendeur@collector.test | `Vendeur#2026!` | ACHETEUR, VENDEUR |
| admin@collector.test | `Admin#Collector2026` | ACHETEUR, ADMIN |

Le realm et les bases ne sont créés qu'au premier démarrage. Pour tout réinitialiser : `docker compose down -v`.

**Vérifier que tout le MVP fonctionne** (une fois les conteneurs « healthy ») :

```bash
./scripts/smoke-test.sh       # depuis la racine du dépôt ; nécessite curl et jq
```

Le script teste les composants ensemble : disponibilité, refus sans token, CORS, parcours authentifié Keycloak → gateway → clients → PostgreSQL.

## Intégration continue (GitHub Actions)

Un seul workflow est déclenché par les pull requests vers `dev` ou `main` : **Pipeline** (`.github/workflows/pipeline.yml`). Chaque pull request exécute **toute** la CI, en appelant les autres workflows (réutilisables) **dans l'ordre** :

```
① CI clients · CI gateway · CI frontend · Sécurité · Sonar ─► ② Images
   (en parallèle)                                                 (build, scan, bout en bout,
                                                                   publication ghcr.io si PR vers main)
```

| Workflow | Contenu |
| --- | --- |
| CI clients / CI gateway / CI frontend | Build et tests du composant |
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

Pour lancer un composant Java sur sa machine (débogage) : arrêter son conteneur (`docker compose stop gateway` ou `clients`), puis `./mvnw spring-boot:run` dans son dossier. En local, la gateway route vers `http://localhost:8081` : lancer alors aussi `clients` en local.

Pour le front avec rechargement à chaud : `docker compose stop frontend`, puis `npm start` dans `frontend` (http://localhost:4200).

## Membres
Fouade
Myrieme
Yann
Ramsses
Christopher
