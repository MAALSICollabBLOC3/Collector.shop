# Déploiement Kubernetes de Collector.shop

## Architecture

Le cluster local utilise **Calico** comme CNI afin que les objets Kubernetes `NetworkPolicy` soient réellement appliqués.

```text
Navigateur -- HTTPS --> Traefik
  collector.localhost/       -> frontend:8080
  collector.localhost/api    -> gateway:8080
  auth.collector.localhost/realms et /resources -> keycloak:8080

Traefik (namespace traefik)
  certificat TLS signé par cert-manager (Secret collector-tls)

Gateway Spring (namespace collector, ClusterIP)
  /api/clients/**   -> clients:8081
  /api/catalogue/** -> catalogue:8082
  JWT : issuer public HTTPS, JWKS Keycloak interne

PostgreSQL, Keycloak, clients, catalogue et frontend restent internes au cluster.
Prometheus collecte les métriques par ServiceMonitor.
```

Aucun Ingress ne publie le dashboard Traefik, le port de management Keycloak, `/admin` ou les endpoints Actuator.

## Démarrage rapide

### Windows

Depuis PowerShell à la racine du dépôt :

```powershell
powershell -ExecutionPolicy Bypass -File scripts\k8s-up.ps1
```

Le script installe les outils absents, vérifie Docker Desktop, démarre Minikube avec Calico, installe cert-manager et Traefik, crée la CA locale et le certificat TLS, déploie la Gateway Helm, l'application et le monitoring (sauf option contraire), puis démarre `minikube tunnel`.

Pour une machine moins puissante :

```powershell
powershell -ExecutionPolicy Bypass -File scripts\k8s-up.ps1 -MinikubeMemoire 6g -SansMonitoring
```

### Linux / macOS / WSL

Préparer les secrets locaux, puis déployer :

```bash
cp docker/.env.example docker/.env
make -C k8s/app deploy
```

Cette cible installe Calico si Minikube n'existe pas, puis cert-manager, Traefik, le certificat, les NetworkPolicies et le chart Gateway avant de déployer PostgreSQL, Keycloak, clients, catalogue et frontend. Démarrer `minikube tunnel` dans un terminal séparé si le système le requiert.

La stack de monitoring s'installe ensuite avec `./scripts/deploy-monitoring.sh`. Les ServiceMonitors de Traefik et de la Gateway sont activés après la création du CRD par Prometheus Operator.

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

Faire confiance au fichier `k8s/securite/collector-local-ca.crt` sur le poste qui exécute le navigateur.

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
| Gateway Collector | chart maison `k8s/charts/gateway`, `0.1.0` | `collector` |

Les versions et les paramètres sont suivis dans `k8s/securite/values-*.yaml` et `k8s/charts/gateway/values.yaml`.

## Contrôles de sécurité

- Traefik ne publie ni son dashboard ni son port de management.
- Les Ingress exposent seulement `/api`, `/`, et pour Keycloak `/realms` et `/resources`. Aucun chemin `/admin` n'est routé.
- La Gateway déclare les routes Spring pour clients et catalogue explicitement ; `/actuator/**` n'est pas routé depuis l'extérieur.
- Les middlewares appliquent HSTS, nosniff, anti-framing, Referrer-Policy, une CSP pour le frontend, une limite de débit et une taille maximale de corps sur l'API.
- Les NetworkPolicies isolent les entrées : seul Traefik atteint le frontend et la Gateway ; la Gateway atteint les services métier ; clients et Catalogue atteignent Keycloak et PostgreSQL selon leurs besoins applicatifs. Prometheus est autorisé à joindre les endpoints de métriques nécessaires.
- Calico est obligatoire pour l'application effective des NetworkPolicies.
- Les conteneurs Traefik et Gateway utilisent un utilisateur non-root, un filesystem racine en lecture seule, aucune élévation de privilèges, aucune capability Linux et des limites de ressources.

## Vérification d'accès API

Un endpoint protégé sans bearer doit retourner `401` :

```bash
curl -i https://collector.localhost/api/clients/me
```

Avec un jeton valide mais un rôle inadapté, le service métier doit retourner `403`. Avec un jeton valide et le rôle attendu, il doit retourner `200` lorsque le service et les données cibles sont disponibles. La lecture GET du catalogue reste volontairement publique dans la configuration applicative actuelle.

Vérifier aussi que les points d'administration ne sont pas publiés :

```bash
curl -i https://auth.collector.localhost/admin
curl -i https://collector.localhost/actuator/health
curl -i https://collector.localhost/dashboard/
```

Ces URL ne doivent pas être routées vers les services internes (réponse 404 du routeur ou du frontend, selon l'hôte).

## Commandes utiles

```bash
make -C k8s/securite status
make -C k8s/securite export-ca
make -C k8s/app status
make -C k8s/app logs APP=gateway
make -C k8s/app restart
./scripts/deploy-monitoring.sh status
./scripts/deploy-monitoring.sh grafana
```
