# Déploiement Kubernetes de Collector.shop

## Architecture

Le cluster local utilise **Calico** comme CNI afin que les objets Kubernetes `NetworkPolicy` soient réellement appliqués.

```text
Navigateur -- HTTPS --> Traefik (namespace traefik)
  collector.localhost/                 -> frontend:8080
  collector.localhost/api/clients/**   -> clients:8081 (StripPrefix /api)
  collector.localhost/api/catalogue/** -> catalogue:8082 (StripPrefix /api)
  collector.localhost/api/chat/**      -> chat:8083 (StripPrefix /api)
  auth.collector.localhost/realms et /resources -> keycloak:8080

Traefik termine TLS (certificat cert-manager), applique headers, CORS,
rate limit, buffering et route directement vers les microservices.

Clients et Catalogue valident eux-mêmes les JWT Keycloak et les rôles.
La Spring Cloud Gateway applicative n'est pas déployée sur Kubernetes ;
elle reste utilisée dans Docker Compose et les tests associés.

PostgreSQL, Keycloak, Clients, Catalogue, Chat et frontend restent internes au cluster.
Le service Chat conserve les identifiants vendeur résolus côté Catalogue, jamais fournis par le navigateur. Le Job chat-db-bootstrap crée ou met à jour le rôle et la base Chat après le démarrage de PostgreSQL, sans supprimer le volume existant. La détection PII bloque les e-mails et numéros de téléphone identifiés ; le contenu refusé n'est pas persisté.
Prometheus collecte aussi les métriques Chat via le ServiceMonitor Spring partagé.
```

Aucun Ingress ne publie le dashboard Traefik, le port de management Keycloak, `/admin` ou les endpoints Actuator.

## Démarrage rapide

### Windows

Depuis PowerShell à la racine du dépôt :

```powershell
powershell -ExecutionPolicy Bypass -File scripts\k8s-up.ps1
# Installation et lancement du TestRun k6 Operator
powershell -ExecutionPolicy Bypass -File scripts\k8s-up.ps1 -AvecK6
```

Le script installe les outils absents, vérifie Docker Desktop, démarre Minikube avec Calico, installe cert-manager et Traefik, crée la CA locale et le certificat TLS, retire une éventuelle ancienne release Helm Gateway, déploie les services métier et le monitoring (sauf option contraire), puis démarre `minikube tunnel` et les port-forwards. Il affiche à la fin les liens et identifiants (voir [Accès aux interfaces](#accès-aux-interfaces)).

Il fait aussi automatiquement deux choses à faire à la main sous Linux et macOS :
- **CA locale** : il l'ajoute au magasin « Autorités racines de confiance » de l'utilisateur Windows (Chrome, Edge). Windows demande une confirmation la première fois, puis après chaque `-Reinitialiser`. Fermer puis rouvrir le navigateur ensuite.
- **Console admin Keycloak** : il ouvre le port-forward sur http://localhost:8180 et configure Keycloak pour cette adresse (`make -C k8s/app keycloak-admin`).

Pour une machine moins puissante :

```powershell
powershell -ExecutionPolicy Bypass -File scripts\k8s-up.ps1 -MinikubeMemoire 6g -SansMonitoring
```

Autres options : `-AvecHeadlamp` (cartographie du cluster sur http://localhost:4466), `-Arreter`, `-Reinitialiser` (supprime le cluster et ses données).

Si `docker/.env` existe déjà, le script le conserve et y ajoute les clés de `docker/.env.example` qui manquent : secret aléatoire pour les valeurs `change-me*`, valeur de l'exemple sinon. Un service ajouté par un autre membre de l'équipe ne bloque donc pas le démarrage.

### Images de l'application

Les images sont publiées sur `ghcr.io` **uniquement par la pipeline `images.yml`**, lors d'une pull request vers `main`. Aucun script de ce dossier ne publie d'image. Les tags déployés sont fixés dans `images:` de [`k8s/app/kustomization.yaml`](app/kustomization.yaml).

Avant de déployer, `k8s-up.ps1` vérifie que chacune de ces images existe sur `ghcr.io`, avec `docker manifest inspect`, qui lit le registre sans rien télécharger ni publier. S'il en manque une, le script s'arrête et la liste. Pour corriger :

1. ouvrir une pull request vers `main` : `images.yml` construit et publie les images ;
2. après son merge, ouvrir et merger la PR de bump préparée automatiquement (voir ci-dessous), puis mettre à jour le dépôt local (`git pull`).

Le script ne construit ni ne publie aucune image, et ne contourne pas une image absente.

#### Mettre à jour les images déployées (automatique)

Plus aucun tag n'est à reporter à la main :

1. La pull request vers `main` passe : `images.yml` publie chaque image avec deux tags, les 7 premiers caractères du **dernier commit de la pull request** (par exemple `6652db5`) et `latest`.
2. Au merge de cette PR, le workflow [`bump-images.yml`](../.github/workflows/bump-images.yml) vérifie que les images existent sur `ghcr.io`, reporte leur tag dans `newTag` de `k8s/app/kustomization.yaml` sur une branche `chore/bump-images-<tag>`, et affiche un lien **« Ouvrir la pull request »** dans le résumé de son exécution (onglet *Actions*, workflow « Bump images »). Une branche de bump plus ancienne est supprimée quand une plus récente la remplace.
3. Un administrateur ouvre la PR avec ce lien (titre et description pré-remplis). La CI se lance comme pour toute PR ; il la merge quand elle passe.
4. Avec Argo CD, les nouvelles images sont déployées automatiquement ; sans Argo CD, relancer `k8s-up.ps1` (ou `make -C k8s/app apply wait`) après `git pull`.

Le bot n'ouvre ni n'approuve aucune PR : il pousse seulement la branche (droit `contents: write`), sans réglage particulier du dépôt. C'est l'ouverture de la PR par une personne qui déclenche la CI.

On évite `latest` : il ne dit pas quelle version tourne, et le même tag peut désigner une autre image d'un jour à l'autre.

### Linux / macOS / WSL

Pas de script tout-en-un : les étapes se lancent avec `make`, depuis la racine du dépôt.

**1. Prérequis** : Docker (Docker Desktop sous macOS, au moins 8 Go de mémoire alloués), `kubectl`, `minikube`, `helm`, `make` et `git`.

```bash
# macOS (Homebrew ; make vient des Xcode Command Line Tools : xcode-select --install)
brew install kubectl minikube helm
# Debian / Ubuntu : installer Docker Engine, puis kubectl, minikube et helm
# selon leur documentation officielle ; make : sudo apt install make
```

**2. Secrets locaux** (jamais commités) :

```bash
cp docker/.env.example docker/.env
# Remplacer toutes les valeurs change-me* par des secrets aléatoires forts, par exemple :
#   openssl rand -hex 32
# PUBLICITE_TOKEN_SECRET et PUBLICITE_PARTNER_API_KEY : au moins 32 caractères chacun.
```

**3. Déploiement** :

```bash
make -C k8s/app deploy
```

Cette cible démarre Minikube avec Calico s'il n'existe pas, installe cert-manager, Traefik, le certificat, les NetworkPolicies et les routes Traefik, retire l'ancienne release Helm Gateway si elle existe, déploie PostgreSQL, Keycloak, Clients, Catalogue, Chat et frontend, puis configure la console admin Keycloak (`keycloak-admin`). Elle affiche les liens à la fin (`make -C k8s/app urls`).

Contrairement au script Windows, elle ne vérifie pas que les images sont publiées sur `ghcr.io` : un `ImagePullBackOff` signale une image absente (voir [Images de l'application](#images-de-lapplication)).

**4. Tunnel** (terminal séparé, à laisser ouvert ; demande le mot de passe `sudo` pour les ports 80 et 443) :

```bash
minikube tunnel
```

**5. Confiance dans la CA locale** : `make -C k8s/securite export-ca`, puis la commande macOS ou Linux de [TLS local et confiance CA](#tls-local-et-confiance-ca). À refaire après chaque recréation du cluster.

**6. Monitoring** (optionnel) :

```bash
./scripts/deploy-monitoring.sh
./scripts/deploy-monitoring.sh install-headlamp   # Headlamp en plus (optionnel)
```

Les ServiceMonitors de Clients, Catalogue, Chat et Traefik sont activés après la création du CRD par Prometheus Operator.

**7. Port-forwards** (un terminal par interface, ou `&` en fin de ligne) :

```bash
kubectl -n collector  port-forward svc/keycloak 8180:8080                          # Keycloak admin
kubectl -n monitoring port-forward svc/monitoring-grafana 3000:80                   # Grafana
kubectl -n monitoring port-forward svc/monitoring-kube-prometheus-prometheus 9090:9090
kubectl -n monitoring port-forward svc/monitoring-kube-prometheus-alertmanager 9093:9093
kubectl -n kube-system port-forward svc/headlamp 4466:80                            # si Headlamp
```

Mot de passe Grafana : `kubectl -n monitoring get secret grafana-admin -o jsonpath='{.data.admin-password}' | base64 --decode`.

**Arrêt** : `Ctrl+C` dans les terminaux du tunnel et des port-forwards, puis `minikube stop` (données conservées). `minikube delete` supprime le cluster et ses données.

### Accès aux interfaces

| Interface | Adresse | Identifiants |
|---|---|---|
| Site web | https://collector.localhost | comptes du realm `collector`, via le bouton de connexion |
| API | https://collector.localhost/api | jeton Keycloak (Bearer) |
| Compte Keycloak | https://auth.collector.localhost/realms/collector/account | comptes du realm `collector` |
| Console admin Keycloak | http://localhost:8180/admin (port-forward) | `KEYCLOAK_ADMIN` / `KEYCLOAK_ADMIN_PASSWORD` de `docker/.env` |
| Grafana | http://localhost:3000 | Secret `monitoring/grafana-admin` (affiché par `k8s-up.ps1`) |
| Prometheus / Alertmanager | http://localhost:9090 / http://localhost:9093 | aucun |
| Headlamp (`-AvecHeadlamp` ou `install-headlamp`) | http://localhost:4466 | jeton : `kubectl -n kube-system create token headlamp` |

`https://auth.collector.localhost/realms/collector` seul renvoie un JSON (clé publique et adresses du realm) : c'est normal, il sert aux applications.

La console admin Keycloak n'est jamais publiée par Traefik (`/admin` répond 404, ce que vérifient les tests). Si sa connexion échoue alors que les identifiants sont bons, relancer `make -C k8s/app keycloak-admin` ; s'il répond « identifiants refusés », le compte admin a été créé avec un ancien mot de passe de `docker/.env` (il n'est défini qu'au premier démarrage du cluster).

## Déploiement GitOps avec Argo CD

Argo CD, installé dans le namespace `argocd`, lit ce dépôt sur GitHub et déploie `k8s/app` dans le namespace `collector`. La synchronisation est **automatique** :

- tout commit sur la branche suivie (`main` par défaut) est déployé en 3 minutes au plus, sans aucune commande ;
- **prune** : une ressource retirée de Git est supprimée du cluster ;
- **selfHeal** : une modification faite à la main (`kubectl edit`, `kubectl scale`...) est annulée en quelques secondes. Pour un essai temporaire, désactiver d'abord la synchronisation automatique dans l'interface (*App Details* > *Sync Policy*), puis la réactiver.

Avec Argo CD, le script ne lance plus `make -C k8s/app apply` : il crée seulement le Secret, et Argo CD fait le reste. Sans l'option `-AvecArgoCD`, le déploiement par `make` reste disponible.

**Windows** (PowerShell). Les Makefiles exigent bash : ne pas lancer `make` directement depuis PowerShell, passer par le script, qui utilise Git Bash :

```powershell
powershell -ExecutionPolicy Bypass -File scripts\k8s-up.ps1 -AvecArgoCD
# tester une branche déjà poussée sur GitHub :
powershell -ExecutionPolicy Bypass -File scripts\k8s-up.ps1 -AvecArgoCD -ArgoCDBranche feat/ma-branche
```

Le récapitulatif final affiche l'interface (https://localhost:8443) et le mot de passe `admin`.

**Linux / macOS / WSL / Git Bash.** Le cluster doit déjà avoir le socle de sécurité (cert-manager, Traefik, NetworkPolicies), installé par `make -C k8s/app deploy`. Ensuite :

```bash
make -C k8s/argocd deploy     # installe Argo CD, crée le Secret, enregistre l'Application, attend le déploiement
make -C k8s/argocd ui         # https://localhost:8443 (port-forward, terminal à laisser ouvert)
make -C k8s/argocd password   # mot de passe initial du compte admin
make -C k8s/argocd status     # état de synchronisation et révision déployée
make -C k8s/argocd sync       # force une synchronisation tout de suite (sinon : 3 min au plus)
```

Points à connaître :

- **Argo CD déploie ce qui est sur GitHub, pas le poste local.** Il suit `main`. Pour tester une branche, il faut d'abord la pousser, puis lancer `make -C k8s/argocd apps wait ARGOCD_REVISION=ma-branche` (Windows : `-ArgoCDBranche ma-branche`). Relancer ensuite sans branche pour revenir à `main`. Attention : tant qu'Argo CD suit une branche, chaque push sur cette branche est déployé automatiquement.
- **Le Secret `collector-secrets` n'est pas géré par Argo CD.** Il est créé depuis `docker/.env` (`make -C k8s/app secrets`, appelé par `deploy`), comme avant. Argo CD ne le modifie pas et ne le supprime jamais.
- **ConfigMaps générées par Kustomize.** `postgres-init` et `keycloak-realm` sont générées à partir de `database/init` et de `keycloak/realm-export.json`, qui restent à leur place car Docker Compose les utilise aussi. Le rendu exige `kubectl kustomize --load-restrictor LoadRestrictionsNone k8s/app`, option déjà configurée dans Argo CD, le Makefile et la CI. Un nouveau script d'initialisation PostgreSQL doit être ajouté à `configMapGenerator` dans `k8s/app/kustomization.yaml`.
- **Ordre de déploiement** (sync waves) : PostgreSQL et Kafka, puis le Job `chat-db-bootstrap` (hook rejoué à chaque synchronisation), puis Keycloak, puis les services métier et le frontend.
- **Interface jamais publiée par Traefik**, comme les autres consoles d'administration. Le projet Argo CD `collector` n'accepte que ce dépôt comme source et que le namespace `collector` comme destination.
- `make -C k8s/argocd uninstall` retire Argo CD sans supprimer les workloads ni les données PostgreSQL.

## Cluster existant sans Calico

Le CNI par défaut de Minikube ne garantit pas l'application des NetworkPolicies. Les scripts refusent donc d'appliquer ce socle sur un cluster existant dépourvu du DaemonSet `calico-node`.

Avant de recréer le cluster, sauvegarder les données dont vous avez besoin. `minikube delete` et l'option `-Reinitialiser` suppriment le cluster, ses volumes et ses données locales. Après sauvegarde :

```bash
minikube delete
minikube start --driver=docker --memory 8g --cpus 4 --cni=calico
make -C k8s/app deploy
```

L'addon `ingress` de Minikube (NGINX) n'est plus utilisé. Traefik est installé par son chart Helm OCI officiel.

## TLS local et confiance CA

Le cluster n'a pas de domaine public : Let's Encrypt n'est pas approprié au nom local `*.localhost`. cert-manager construit la chaîne suivante :

`ClusterIssuer selfSigned → Certificate CA → ClusterIssuer ca → Certificate collector-tls`.

Le certificat feuille couvre :
- `collector.localhost`
- `auth.collector.localhost`

Après le déploiement, exporter uniquement le certificat public de la CA (aucune clé privée n'est copiée) :

```bash
make -C k8s/securite export-ca
```

Faire confiance au fichier `k8s/securite/collector-local-ca.crt` sur le poste qui exécute le navigateur. Sous Windows, `k8s-up.ps1` le fait automatiquement ; les commandes ci-dessous servent aux autres systèmes ou à un ajout manuel.

**Windows (magasin racine de l'utilisateur courant) :**

```powershell
certutil -user -addstore -f Root k8s\securite\collector-local-ca.crt
```

**macOS :**

```bash
sudo security add-trusted-cert -d -r trustRoot -k /Library/Keychains/System.keychain k8s/securite/collector-local-ca.crt
```

**Debian / Ubuntu :**

```bash
sudo install -m 0644 k8s/securite/collector-local-ca.crt /usr/local/share/ca-certificates/collector-local-ca.crt
sudo update-ca-certificates
```

Pour Firefox, importer également la CA dans le magasin de certificats utilisé par le navigateur si le magasin système n'est pas partagé.

Les noms `*.localhost` devraient pointer vers la boucle locale. En cas de résolution absente sur le poste, ajouter dans le fichier hosts :

```text
127.0.0.1 collector.localhost auth.collector.localhost
```

Vérifier l'émission :

```bash
kubectl -n cert-manager get certificate collector-local-ca
kubectl -n collector get certificate collector-tls
kubectl get clusterissuer collector-selfsigned collector-ca
cmctl status certificate collector-tls -n collector
```

Le premier appel HTTP doit répondre par une redirection permanente vers HTTPS. Le second présente le certificat signé par la CA locale lorsque la CA est approuvée par le système :

```bash
curl -I http://collector.localhost
curl -I https://collector.localhost
```

Le fichier `collector-local-ca.crt` est ignoré par Git. Il est généré depuis le Secret cert-manager. La clé privée de la CA reste dans le Secret Kubernetes `cert-manager/collector-local-ca` et n'est jamais exportée.

## Publicité ciblée et intégration des partenaires

Le service de publicité ciblée utilise un consentement explicite (désactivé par défaut), un jeton d'audience de 10 minutes contenant uniquement les codes de catégories consentis et une clé API partenaire conservée côté serveur. Les secrets `PUBLICITE_TOKEN_SECRET` et `PUBLICITE_PARTNER_API_KEY` sont générés automatiquement par `scripts/k8s-up.ps1` et chargés dans `collector-secrets`. L'API partenaire ne doit jamais être appelée depuis du JavaScript contenant la clé serveur.

La procédure d'intégration, les en-têtes HTTP et les scénarios de vérification figurent dans [docs/publicite-ciblee.md](../docs/publicite-ciblee.md).

## Versions et composants

| Composant | Chart / version épinglée | Namespace |
|---|---|---|
| cert-manager | `oci://quay.io/jetstack/charts/cert-manager`, `v1.21.3` | `cert-manager` |
| Traefik | `oci://ghcr.io/traefik/helm/traefik`, `43.1.0` (Proxy `v3.8.0`) | `traefik` |

Les versions et les paramètres sont suivis dans `k8s/securite/values-*.yaml`. Aucun chart ou workload Spring Cloud Gateway n'est déployé dans Kubernetes.

La conception du service, les routes, les contrôles d'accès, le blocage PII et les limites sont décrits dans [docs/chat-securite-pii.md](../docs/chat-securite-pii.md).

## Contrôles de sécurité

- Traefik ne publie ni son dashboard ni son port de management.
- Les Ingress exposent les routes API spécifiques, la racine du frontend et, sur l'hôte Keycloak, seulement `/realms` et `/resources`. Aucun chemin `/admin` n'est routé. La console d'administration Keycloak n'est joignable que par port-forward, sur http://localhost:8180/admin (`KC_HOSTNAME_ADMIN`). `k8s-up.ps1` ouvre ce port-forward et place le realm `master` (administration uniquement) sur cette adresse (`frontendUrl`), sinon la console charge une iframe sur l'hôte public, bloquée par `X-Frame-Options`. À la main : `kubectl -n collector port-forward svc/keycloak 8180:8080`. Identifiants : `KEYCLOAK_ADMIN` et `KEYCLOAK_ADMIN_PASSWORD` de `docker/.env`.
- Traefik route explicitement `/api/clients/**` et `/api/catalogue/**` vers les Services métier ; le préfixe `/api` est retiré. Aucun endpoint Actuator n'est publié.
- Les middlewares appliquent HSTS, nosniff, anti-framing, Referrer-Policy, une CSP pour le frontend, le CORS restreint au frontend, une limite de débit et une taille maximale de corps sur l'API.
- Clients et Catalogue vérifient les JWT et rôles ; la règle réseau autorise uniquement Traefik et Prometheus à joindre leurs ports HTTP. Keycloak est aussi accessible par les services métier pour la validation JWKS.
- Calico est obligatoire pour l'application effective des NetworkPolicies. Chat n'accepte les connexions que depuis Traefik/monitoring ; il sort uniquement vers DNS, PostgreSQL, Keycloak et Catalogue. Les règles réciproques n'autorisent Catalogue et Keycloak à recevoir ces appels que depuis le pod Chat. Les règles egress globales des autres workloads sont détaillées dans la PR sécurité.
- Les conteneurs Clients et Catalogue utilisent UID/GID 10001, `runAsNonRoot`, un filesystem racine en lecture seule, `seccompProfile: RuntimeDefault`, aucune élévation de privilèges et aucune capability Linux.

## Vérification d'accès API

Un endpoint protégé sans bearer doit retourner `401` :

```bash
curl -i https://collector.localhost/api/clients/me
```

Avec un jeton valide mais un rôle inadapté, le service métier doit retourner `403`. Avec un jeton valide et le rôle attendu, il doit retourner `200` lorsque le service et les données cibles sont disponibles. La lecture GET du catalogue reste volontairement publique.

Vérifier aussi que les points d'administration ne sont pas publiés :

```bash
curl -i https://auth.collector.localhost/admin
curl -i https://collector.localhost/actuator/health
curl -i https://collector.localhost/dashboard/
```

Ces URL ne doivent pas être routées vers les services internes (réponse 404 du routeur ou du frontend, selon l'hôte).

## Smoke test Kubernetes

Après déploiement et export de la CA :

```bash
make -C k8s/securite export-ca
bash scripts/test-k8s-security.sh
bash scripts/smoke-test-k8s.sh
```

Le test statique tourne dans la CI ; le smoke test nécessite un cluster Minikube actif, le tunnel et la CA approuvée.

## Commandes utiles

```bash
make -C k8s/securite status
make -C k8s/securite export-ca
make -C k8s/app status
make -C k8s/app logs APP=clients
make -C k8s/app restart
./scripts/deploy-monitoring.sh status
./scripts/deploy-monitoring.sh grafana
```
