# Déploiement Kubernetes (environnement « prod » sur Minikube)

Décision : [ADR 003](../docs/decisions/003-minikube.md). L'application tourne dans un vrai cluster Kubernetes local (Minikube), à partir de manifestes versionnés ici et assemblés avec Kustomize (intégré à `kubectl`).

## Contenu

| Dossier | Composant | Accès |
| --- | --- | --- |
| `namespace.yaml` | Espace de noms `collector` (Pod Security « restricted ») | |
| `postgres/` | PostgreSQL 16 : une base par composant, volume persistant de 2 Go | interne : `postgres:5432` |
| `keycloak/` | Keycloak 26.4 en mode production, realm « prod » | http://auth.collector.local |

Le realm « prod » (`keycloak/realm-collector.json`) est une copie de `keycloak/realm-export.json` **sans les comptes de test ni le client `collector-dev-cli`**, avec les adresses `collector.local`. Si le realm de développement change, régénérer la copie :

```bash
jq --indent 2 'del(.users)
  | .clients |= map(select(.clientId != "collector-dev-cli"))
  | .clients |= map(if .clientId == "collector-frontend" then
        .redirectUris = ["http://collector.local/*"] | .webOrigins = ["http://collector.local"]
      | .rootUrl = "http://collector.local"
      | .attributes["post.logout.redirect.uris"] = "http://collector.local/*"
    else . end)' keycloak/realm-export.json > k8s/keycloak/realm-collector.json
```

Les secrets (mots de passe) ne sont **jamais** dans le dépôt : `scripts/k8s-secrets.sh` les génère aléatoirement, directement dans le cluster.

## Prérequis

| Outil | Version testée | Linux | Windows |
| --- | --- | --- | --- |
| Docker | 29 | Docker Engine | Docker Desktop (moteur WSL2) |
| minikube | 1.39 | binaire dans `~/.local/bin` | dans Ubuntu (WSL2), comme sous Linux |
| kubectl | 1.37 | idem | idem |
| helm | 4.3 | idem (utile à partir du monitoring) | idem |
| openssl, jq, curl | | paquets de la distribution | idem, dans Ubuntu (WSL2) |

Ressources : le cluster utilise 6 CPU et 14 Go de mémoire, prévoir un PC de 16 Go minimum.

**Sous Windows**, toutes les commandes se tapent dans **Ubuntu (WSL2)** : ce sont les mêmes que sous Linux. Autoriser WSL2 à utiliser assez de mémoire dans `%UserProfile%\.wslconfig` :

```ini
[wsl2]
memory=16GB
processors=6
```

## Démarrage

```bash
# 1. Créer le cluster (une seule fois)
minikube start --driver=docker --cpus=6 --memory=14g \
  --kubernetes-version=v1.37.0 --addons=ingress,metrics-server

# 2. Créer les secrets (une seule fois ; un secret existant est conservé)
./scripts/k8s-secrets.sh

# 3. Déployer (à relancer après chaque modification des manifestes)
kubectl apply -k k8s/

# 4. Suivre le démarrage (Keycloak met environ 1 minute)
kubectl get pods -n collector -w
```

### Noms de domaine locaux

Le navigateur doit savoir que `*.collector.local` désigne le cluster.

| | Linux | Windows |
| --- | --- | --- |
| Fichier | `/etc/hosts` (avec `sudo`) | `C:\Windows\System32\drivers\etc\hosts` (éditeur lancé en administrateur) |
| Ligne à ajouter | `192.168.49.2 collector.local api.collector.local auth.collector.local` (adresse donnée par `minikube ip`) | `127.0.0.1 collector.local api.collector.local auth.collector.local` |
| En plus | rien | laisser tourner `minikube tunnel` dans un terminal Ubuntu (WSL2) |

### Console Keycloak

http://auth.collector.local, utilisateur `admin`. Mot de passe :

```bash
kubectl get secret keycloak-admin -n collector -o jsonpath='{.data.password}' | base64 -d; echo
```

## Commandes utiles

```bash
kubectl get all -n collector                 # état de tout ce qui est déployé
kubectl logs -n collector deploy/keycloak    # journaux d'un composant
kubectl delete namespace collector           # tout supprimer, DONNÉES COMPRISES
minikube stop / minikube start               # arrêter / relancer le cluster (données conservées)
```

## Limites connues (à traiter avant une vraie production)

- HTTP uniquement : il faudrait un certificat TLS sur l'Ingress (cert-manager) et une adresse Keycloak en `https://`.
- La console d'administration Keycloak est joignable via l'Ingress : à restreindre (`/admin`) en production.
- Une seule instance de PostgreSQL et de Keycloak (pas de haute disponibilité).
