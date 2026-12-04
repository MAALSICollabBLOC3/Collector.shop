# Déploiement Kubernetes (environnement « prod » sur Minikube)

Décision : [ADR 003](../docs/decisions/003-minikube.md). L'application tourne dans un vrai cluster Kubernetes local (Minikube), à partir de manifestes versionnés ici et assemblés avec Kustomize (intégré à `kubectl`).

## Contenu

| Dossier | Composant | Accès |
| --- | --- | --- |
| `namespace.yaml` | Espace de noms `collector` (Pod Security « restricted ») | |
| `postgres/` | PostgreSQL 16 : une base par composant, volume persistant de 2 Go | interne : `postgres:5432` |
| `keycloak/` | Keycloak 26.4 en mode production, realm « prod » | https://auth.collector.local |
| `clients/` | Service clients (profils), 2 exemplaires | interne : `clients:8081` (pas d'Ingress) |
| `catalogue/` | Service catalogue (articles en vente), 2 exemplaires | interne : `catalogue:8082` (pas d'Ingress) |
| `gateway/` | Gateway, 2 exemplaires | https://api.collector.local/api (seul `/api` est publié) |
| `frontend/` | Application web Angular (nginx), 2 exemplaires | https://collector.local |
| `kafka/` | Kafka 4.3 (opérateur Strimzi), 1 nœud KRaft, et ses topics : voir [Kafka](#kafka) | interne : `collector-kafka-bootstrap:9092` |
| `monitoring/` | Supervision (espace de noms `monitoring`) : voir [Monitoring](#monitoring) | https://grafana.collector.local |

Les services utilisent **les mêmes images** que Docker Compose, publiées par la CI sur ghcr.io : seules les adresses changent, par variables d'environnement (un `ConfigMap` par service). La version déployée est fixée à un seul endroit, la section `images` de [kustomization.yaml](kustomization.yaml) (tag = début du commit, jamais `latest`). Pour mettre à jour : changer ce tag puis `kubectl apply -k k8s/`.

Le realm « prod » (`keycloak/realm-collector.json`) est une copie de `keycloak/realm-export.json` **sans les comptes de test ni le client `collector-dev-cli`**, avec les adresses `collector.local`. Si le realm de développement change, régénérer la copie :

```bash
jq --indent 2 'del(.users)
  | .clients |= map(select(.clientId != "collector-dev-cli"))
  | .clients |= map(if .clientId == "collector-frontend" then
        .redirectUris = ["https://collector.local/*"] | .webOrigins = ["https://collector.local"]
      | .rootUrl = "https://collector.local"
      | .attributes["post.logout.redirect.uris"] = "https://collector.local/*"
    else . end)' keycloak/realm-export.json > k8s/keycloak/realm-collector.json
```

Les secrets (mots de passe, certificat HTTPS) ne sont **jamais** dans le dépôt : `scripts/k8s-secrets.sh` les génère directement dans le cluster.

## Prérequis

| Outil | Version testée | Linux | Windows |
| --- | --- | --- | --- |
| Docker | 29 | Docker Engine | Docker Desktop (moteur WSL2) |
| minikube | 1.39 | binaire dans `~/.local/bin` | dans Ubuntu (WSL2), comme sous Linux |
| kubectl | 1.37 | idem | idem |
| helm | 4.3 | idem (opérateur Kafka et monitoring) | idem |
| openssl, jq, curl | | paquets de la distribution | idem, dans Ubuntu (WSL2) |
| mkcert | 1.4 | `sudo apt install mkcert libnss3-tools` | voir « HTTPS » ci-dessous |

Ressources : le cluster utilise 6 CPU et 14 Go de mémoire, prévoir un PC de 16 Go minimum.

**Sous Windows**, toutes les commandes se tapent dans **Ubuntu (WSL2)** : ce sont les mêmes que sous Linux. Autoriser WSL2 à utiliser assez de mémoire dans `%UserProfile%\.wslconfig` :

```ini
[wsl2]
memory=16GB
processors=6
```

## HTTPS (obligatoire)

Toute l'application est servie en HTTPS : les navigateurs n'autorisent la connexion (calcul PKCE avec `crypto.subtle`) que dans un contexte sécurisé, et les tokens et mots de passe circulent chiffrés. Le certificat est signé par une autorité de certification **locale** créée par [mkcert](https://github.com/FiloSottile/mkcert), à faire reconnaître par le navigateur **une seule fois** :

| Linux | Windows |
| --- | --- |
| `sudo apt install mkcert libnss3-tools` puis `mkcert -install`, et redémarrer le navigateur | Dans **PowerShell** : `winget install FiloSottile.mkcert` puis `mkcert -install` (le navigateur tourne sous Windows). Dans **Ubuntu (WSL2)** : installer aussi mkcert (`sudo apt install mkcert`) et utiliser la même autorité : `export CAROOT="$(wslpath "$(powershell.exe -NoProfile -Command '$env:LOCALAPPDATA' \| tr -d '\r')")/mkcert"` avant `./scripts/k8s-secrets.sh` |

En vraie production, mkcert serait remplacé par cert-manager et un certificat Let's Encrypt.

## Démarrage

```bash
# 1. Créer le cluster (une seule fois)
minikube start --driver=docker --cpus=6 --memory=14g \
  --kubernetes-version=v1.37.0 --addons=ingress,metrics-server

# 2. Créer les secrets et le certificat HTTPS (un secret existant est conservé,
#    seules les clés manquantes y sont ajoutées)
./scripts/k8s-secrets.sh

# 3. Installer l'opérateur Kafka Strimzi (une seule fois ; relançable)
./scripts/k8s-kafka.sh

# 4. Déployer (à relancer après chaque modification des manifestes)
kubectl apply -k k8s/

# 5. Suivre le démarrage (Keycloak et les services Java mettent environ 1 minute)
kubectl get pods -n collector -w
```

### Ajouter un service à un cluster existant (ex. catalogue)

Les bases ne sont créées qu'au **premier** démarrage de PostgreSQL (volume vide). Sur un cluster déjà en place :

```bash
./scripts/k8s-secrets.sh                                    # ajoute CATALOGUE_DB_PASSWORD au secret
kubectl rollout restart statefulset/postgres -n collector   # PostgreSQL relit le secret
kubectl exec -n collector postgres-0 -- sh -c 'psql -U "$POSTGRES_USER" -d postgres \
  -c "CREATE USER catalogue WITH PASSWORD '"'"'$CATALOGUE_DB_PASSWORD'"'"'" \
  -c "CREATE DATABASE catalogue OWNER catalogue" \
  -c "REVOKE CONNECT ON DATABASE catalogue FROM PUBLIC"'
kubectl apply -k k8s/
```

Le mot de passe est lu dans le pod : il n'apparaît ni à l'écran ni dans l'historique.

### Noms de domaine locaux

Le navigateur doit savoir que `*.collector.local` désigne le cluster.

| | Linux | Windows |
| --- | --- | --- |
| Fichier | `/etc/hosts` (avec `sudo`) | `C:\Windows\System32\drivers\etc\hosts` (éditeur lancé en administrateur) |
| Ligne à ajouter | `192.168.49.2 collector.local api.collector.local auth.collector.local grafana.collector.local` (adresse donnée par `minikube ip`) | `127.0.0.1 collector.local api.collector.local auth.collector.local grafana.collector.local` |
| En plus | rien | laisser tourner `minikube tunnel` dans un terminal Ubuntu (WSL2) |

Application : https://collector.local. Le realm « prod » n'a aucun compte : en créer un avec **« S'inscrire »** sur la page de connexion (rôle ACHETEUR attribué automatiquement). Pour vendre (page **Vendre**), ajouter le rôle **VENDEUR** au compte dans la console Keycloak : *Users → le compte → Role mapping → Assign role*.

### Console Keycloak

https://auth.collector.local, utilisateur `admin`. Mot de passe :

```bash
kubectl get secret keycloak-admin -n collector -o jsonpath='{.data.password}' | base64 -d; echo
```

## Kafka

Les services communiquent par **événements** : un service publie un fait (« le pseudo de telle personne a changé ») dans un topic, sans savoir qui l'écoute ; les services intéressés s'y abonnent. Si un abonné est arrêté, les messages l'attendent dans Kafka (7 jours) et il rattrape son retard au redémarrage.

| Élément | Rôle |
| --- | --- |
| Opérateur Strimzi (espace de noms `strimzi`) | Installé par `scripts/k8s-kafka.sh` (chart Helm, version fixée). Crée et maintient Kafka à partir des ressources de `k8s/kafka/` |
| `kafka.yaml` | Cluster `collector` : 1 nœud KRaft (contrôleur et broker, sans ZooKeeper), disque de 5 Gi, accessible seulement dans le cluster |
| `topics.yaml` | Topics déclarés en YAML ; la création automatique de topics est désactivée |

| Topic | Émetteur | Contenu |
| --- | --- | --- |
| `clients.profils` | clients | Événements de profil (pseudo modifié), clé = identifiant de la personne. Lu par le catalogue (groupe `catalogue`) |

```bash
kubectl get kafka,kafkanodepool,kafkatopic -n collector    # état (READY = True)
# Lire les messages d'un topic depuis le début
kubectl exec -n collector collector-noeud-0 -c kafka -- bin/kafka-console-consumer.sh \
  --bootstrap-server collector-kafka-bootstrap:9092 --topic clients.profils --from-beginning
# Retard d'un abonné (LAG = messages pas encore traités)
kubectl exec -n collector collector-noeud-0 -c kafka -- bin/kafka-consumer-groups.sh \
  --bootstrap-server collector-kafka-bootstrap:9092 --describe --group catalogue
```

## Monitoring

Installation (après `./scripts/k8s-secrets.sh`, relançable pour mettre à jour) :

```bash
./scripts/k8s-monitoring.sh
```

| Outil | Rôle | Installation |
| --- | --- | --- |
| Prometheus | Collecte les métriques toutes les 15 s : services Java (port technique `management`, `/actuator/prometheus`), Keycloak (`/metrics`), cluster (nœud, pods) | chart `kube-prometheus-stack` |
| Alertmanager | Reçoit les alertes de Prometheus | idem |
| Grafana | Tableaux de bord et journaux : https://grafana.collector.local | idem |
| Loki | Stocke les journaux de tous les pods (7 jours) | chart `loki` |
| Alloy | Lit les journaux des pods (API Kubernetes) et les envoie à Loki | chart `alloy` |

Les versions des charts sont fixées dans `scripts/k8s-monitoring.sh`, leurs réglages dans `monitoring/values-*.yaml`. Ce qui est propre à Collector est dans `monitoring/` :

| Fichier | Contenu |
| --- | --- |
| `servicemonitors.yaml` | Ce que Prometheus lit : clients, catalogue, gateway, keycloak |
| `alertes.yaml` | Service indisponible ou dégradé, redémarrages en boucle, plus de 5 % d'erreurs 5xx, réponses lentes (p95 > 1 s), mémoire JVM saturée |
| `dashboards/collector-vue-ensemble.json` | Tableau de bord « Collector.shop - Vue d'ensemble » (disponibilité, trafic, erreurs, temps de réponse, connexions Keycloak, ressources, journaux d'erreur). Les tableaux JVM et Spring Boot de la communauté sont dans le dossier « Communauté » |

Accès :

```bash
# Grafana : https://grafana.collector.local, utilisateur admin, mot de passe :
kubectl get secret grafana-admin -n monitoring -o jsonpath='{.data.admin-password}' | base64 -d; echo

# Prometheus et Alertmanager (non exposés) : par redirection de port
kubectl port-forward -n monitoring svc/kube-prometheus-stack-prometheus 9090    # http://localhost:9090
kubectl port-forward -n monitoring svc/kube-prometheus-stack-alertmanager 9093  # http://localhost:9093
```

Dans Grafana, les alertes sont aussi visibles dans *Alerting → Alert rules*, et les journaux dans *Explore → Loki* (ex. `{namespace="collector", app="clients"}`).

L'alerte « Watchdog » est toujours active : c'est un signal de vie de la chaîne d'alerte, pas un problème.

## Commandes utiles

```bash
kubectl get all -n collector                 # état de tout ce qui est déployé
kubectl logs -n collector deploy/keycloak    # journaux d'un composant
kubectl delete namespace collector           # tout supprimer, DONNÉES COMPRISES
minikube stop / minikube start               # arrêter / relancer le cluster (données conservées)
```

## Limites connues (à traiter avant une vraie production)

- Certificat mkcert, reconnu seulement par les PC où `mkcert -install` a été lancé : cert-manager et Let's Encrypt en production.
- La console d'administration Keycloak est joignable via l'Ingress : à restreindre (`/admin`) en production.
- Une seule instance de PostgreSQL, de Keycloak et de Kafka (pas de haute disponibilité) ; en production : 3 nœuds Kafka, facteur de réplication 3.
- Kafka sans chiffrement ni authentification (réseau interne au cluster) : TLS et utilisateurs Kafka (KafkaUser) en production.
