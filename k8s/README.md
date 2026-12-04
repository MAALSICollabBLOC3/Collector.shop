# Collector.shop sur Kubernetes (minikube)

Ce dossier contient tout ce qu'il faut pour faire tourner Collector.shop sur un cluster minikube local : l'application d'un côté, la stack de monitoring de l'autre.

```
k8s/
├── app/          Application : PostgreSQL, Keycloak, clients, gateway, frontend, Ingress
└── monitoring/   Monitoring : Prometheus, Grafana, Alertmanager, Loki, Alloy, Headlamp
```

Chaque dossier a son `Makefile`, qui porte toute la logique. On ne les appelle pas à la main : on passe par un des deux scripts ci-dessous.

## Démarrage rapide

### Windows : `scripts/k8s-up.ps1` (tout en une commande)

Depuis la racine du dépôt, dans PowerShell :

```powershell
powershell -ExecutionPolicy Bypass -File scripts\k8s-up.ps1
```

Le script fait tout, dans l'ordre, et peut être relancé sans risque :

1. **Outils** : installe avec `winget` ce qui manque (git, kubectl, minikube, helm, make). Docker Desktop s'installe à part.
2. **Docker Desktop** : le démarre et vérifie que WSL2 a assez de mémoire pour minikube. Si besoin, il crée `%USERPROFILE%\.wslconfig` puis redémarre WSL, après confirmation.
3. **minikube** : démarre le cluster (8 Go, 4 CPU) et active les addons `ingress`, `metrics-server` et `dashboard`.
4. **Secrets** : crée `docker/.env` avec des mots de passe aléatoires s'il n'existe pas. Le fichier n'est jamais commité.
5. **Application** : `make -C k8s/app apply wait`.
6. **Monitoring** : `make -C k8s/monitoring install`, puis `install-headlamp` si l'option est demandée.
7. **Accès** : lance `minikube tunnel` et les port-forwards en arrière-plan, puis affiche les URL et les identifiants.

Options :

| Option | Effet |
|---|---|
| `-SansMonitoring` | Ne déploie que l'application (plus léger). |
| `-AvecHeadlamp` | Installe aussi Headlamp (cartographie du cluster), sur http://localhost:4466. |
| `-Arreter` | Arrête le tunnel, les port-forwards et minikube. Les données sont conservées. |
| `-Reinitialiser` | Supprime le cluster et en recrée un neuf. **Toutes les données du cluster sont perdues.** |
| `-Oui` | Répond oui aux confirmations (redémarrage de WSL ou de Docker Desktop, réinitialisation). |
| `-MinikubeMemoire 6g` / `-MinikubeCpus 2` | Ressources du cluster, prises en compte **à sa création seulement**. |

Exemples :

```powershell
powershell -ExecutionPolicy Bypass -File scripts\k8s-up.ps1 -AvecHeadlamp
powershell -ExecutionPolicy Bypass -File scripts\k8s-up.ps1 -SansMonitoring
powershell -ExecutionPolicy Bypass -File scripts\k8s-up.ps1 -Arreter
```

### Linux / macOS / WSL : commandes `make` et `deploy-monitoring.sh`

```bash
cp docker/.env.example docker/.env     # puis remplacer les mots de passe "change-me"
make -C k8s/app deploy                 # minikube (8 Go, 4 CPU) + application
./scripts/deploy-monitoring.sh         # stack de monitoring
minikube tunnel                        # à laisser ouvert, pour http://collector.localhost
```

`./scripts/deploy-monitoring.sh help` liste les autres cibles : `grafana`, `prometheus`, `alertmanager`, `install-headlamp`, `headlamp`, `credentials`, `status`, etc.

> **Lancer l'application en premier.** `make -C k8s/app deploy` crée minikube avec 8 Go et 4 CPU. `deploy-monitoring.sh` lancé en premier le crée avec la mémoire par défaut de minikube, trop juste pour l'ensemble. minikube ne change pas la taille d'un cluster existant : il faut alors le recréer (`minikube delete`, ou `k8s-up.ps1 -Reinitialiser`).

## Prérequis

- **Docker** : Docker Desktop sous Windows, avec WSL2.
- **kubectl**, **minikube**, **helm** et **make**. Sous Windows, `k8s-up.ps1` les installe. Sous Linux, `./scripts/deploy-monitoring.sh install-tools` installe helm et minikube.
- **Git Bash** sous Windows : les Makefiles sont écrits pour bash. `k8s-up.ps1` utilise celui de Git for Windows.
- **Mémoire** : au moins 9 Go disponibles pour Docker, dont 8 Go pour minikube. Sur une machine de 8 Go de RAM, utiliser `-MinikubeMemoire 6g -SansMonitoring`.

## Accès

| Interface | URL | Identifiants |
|---|---|---|
| Site web | http://collector.localhost | [Comptes de test](../README.md#démarrage-local) (`acheteur@`, `vendeur@`, `admin@collector.test`) |
| API (gateway) | http://collector.localhost/api | Jeton OIDC |
| Keycloak | http://auth.collector.localhost (console : `/admin`) | `KEYCLOAK_ADMIN` / `KEYCLOAK_ADMIN_PASSWORD` dans `docker/.env` |
| Dashboard Kubernetes | http://localhost:8001/api/v1/namespaces/kubernetes-dashboard/services/http:kubernetes-dashboard:/proxy/ | Aucun |
| Grafana | http://localhost:3000 | Affichés par `k8s-up.ps1`, ou `./scripts/deploy-monitoring.sh credentials` |
| Prometheus | http://localhost:9090 | Aucun |
| Alertmanager | http://localhost:9093 | Aucun |
| Headlamp | http://localhost:4466 (menu **Map**) | Jeton affiché au démarrage |

Les deux premières adresses passent par l'Ingress et demandent `minikube tunnel` (lancé par `k8s-up.ps1`). Les autres sont des port-forwards.

Les noms en `*.localhost` sont résolus vers `127.0.0.1` par Chrome, Edge et Firefox, sans toucher au fichier `hosts`. Le navigateur les traite aussi comme un contexte sécurisé, ce dont la connexion OIDC (PKCE) a besoin. En ligne de commande, Windows ne les résout pas : utiliser `curl --resolve collector.localhost:80:127.0.0.1 ...`.

> **Headlamp** : le jeton donne les droits `cluster-admin` sur tout le cluster. C'est acceptable sur un minikube local, jamais ailleurs. Nouveau jeton : `kubectl -n kube-system create token headlamp`.

## L'application (`k8s/app/`)

| Fichier | Contenu |
|---|---|
| `namespace.yaml` | Namespace `collector` |
| `postgres.yaml` | PostgreSQL (StatefulSet + volume persistant), initialisé par `database/init/` |
| `keycloak.yaml` | Keycloak, realm importé depuis `keycloak/realm-export.json` |
| `clients.yaml` | Microservice clients |
| `gateway.yaml` | API gateway (seule entrée de l'API) |
| `frontend.yaml` | Frontend Angular |
| `ingress.yaml` | `collector.localhost` (`/api` vers la gateway, `/` vers le frontend) et `auth.collector.localhost` (Keycloak) |
| `kustomization.yaml` | Liste des manifests, label commun et **versions des images** |

Les secrets viennent de `docker/.env`. Le Makefile les charge dans le Secret `collector-secrets`. Le script d'init PostgreSQL et le realm Keycloak sont chargés en ConfigMaps depuis le dépôt. Aucun mot de passe n'est écrit dans les manifests.

**Versions des images.** Elles sont fixées à un seul endroit, `images:` dans `kustomization.yaml`. Le tag correspond aux 7 premiers caractères du commit publié par la CI sur `ghcr.io`. Pour monter de version ou revenir en arrière : changer `newTag`, puis `make -C k8s/app apply wait`. On n'utilise jamais `latest`.

Commandes utiles (`make -C k8s/app help` pour la liste complète) :

```bash
make -C k8s/app status              # pods, services, ingress, volumes
make -C k8s/app logs APP=gateway    # derniers logs d'un composant
make -C k8s/app restart             # redémarre les pods (ex. après un changement de docker/.env)
make -C k8s/app uninstall           # supprime l'application, le volume PostgreSQL est conservé
```

## Le monitoring (`k8s/monitoring/`)

La stack comprend `kube-prometheus-stack` (Prometheus, Alertmanager, Grafana), Loki pour stocker les logs et Alloy pour collecter ceux des pods. Le déploiement applique aussi les ServiceMonitors des services, les règles d'alerte et les dashboards Grafana du projet. Headlamp est en option.

Les versions des charts Helm sont figées dans le `Makefile` (`PROM_VERSION`, `LOKI_VERSION`, etc.) : tout le monde installe la même stack.

Le détail se trouve dans [docs/monitoring.md](../docs/monitoring.md) : architecture, montée de version des charts, Headlamp.

Où regarder :

- **Métriques** : Grafana > Dashboards > dossier *Collector.shop*.
- **Logs** : Grafana > Explore > Loki, requête `{namespace="collector"}`.
- **Alertes** : Prometheus > Alerts, ou Alertmanager.

## Dépannage

| Symptôme | Cause probable / solution |
|---|---|
| `http://collector.localhost` ne répond pas | `minikube tunnel` n'est pas lancé, ou le pare-feu Windows l'a bloqué (accepter la demande d'autorisation). |
| `Port 3000 occupé par un autre programme` | Un autre outil utilise le port, par exemple un `deploy-monitoring.sh grafana` déjà lancé. Le fermer, puis relancer `k8s-up.ps1`. |
| `failed calling webhook validate.nginx.ingress.kubernetes.io` | Le contrôleur ingress n'est pas encore prêt. Relancer : les scripts l'attendent normalement. |
| L'API Kubernetes ne répond pas, ou minikube ne démarre plus | Cluster dans un état incohérent, souvent parce que le conteneur `minikube` a été supprimé dans Docker Desktop. Utiliser `k8s-up.ps1 -Reinitialiser`. |
| Pods en `Pending`, ou cluster très lent | Mémoire insuffisante. Vérifier `docker info` (MemTotal) et `.wslconfig`, ou lancer avec `-SansMonitoring`. |
| Erreur `$'\r': command not found` dans un `make` | Le Makefile a des fins de ligne CRLF (dépôt cloné avant l'ajout de `.gitattributes`). Supprimer le fichier, puis le ré-extraire : `git checkout -- k8s/app/Makefile` (idem pour `k8s/monitoring/Makefile`). |
