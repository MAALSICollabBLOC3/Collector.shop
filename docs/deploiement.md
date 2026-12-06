# Déploiement de Collector.shop

## Minikube local

Le déploiement Kubernetes utilise Calico pour appliquer les objets `NetworkPolicy`. **Traefik est l'unique point d'entrée HTTP(S)** : il termine TLS, applique les middlewares de sécurité et route directement vers le frontend, Clients, Catalogue et Keycloak. La Spring Cloud Gateway reste utilisée dans Docker Compose et les tests associés, mais n'est pas déployée dans Kubernetes.

### Préparer et lancer

```bash
cp docker/.env.example docker/.env
# Remplacer toutes les valeurs change-me* par des secrets aléatoires forts.
# PUBLICITE_TOKEN_SECRET et PUBLICITE_PARTNER_API_KEY doivent avoir au moins 32 caractères.
make -C k8s/app deploy
```

La cible orchestre :
1. démarrage / contrôle Minikube et Calico ;
2. installation de cert-manager et de ses CRDs ;
3. installation de Traefik depuis son chart OCI officiel ;
4. création de la CA locale, du ClusterIssuer CA et du certificat TLS ;
5. suppression d'une éventuelle ancienne release Helm Spring Cloud Gateway ;
6. application des NetworkPolicies et middlewares Traefik ;
7. déploiement de PostgreSQL, Keycloak, Clients, Catalogue et frontend.

Démarrer ensuite `minikube tunnel` dans un terminal séparé si le système le requiert. Sous Windows, utiliser `scripts/k8s-up.ps1`, qui gère le tunnel et les port-forwards.

**Attention :** un cluster Minikube existant sans Calico n'est pas modifié silencieusement. Sauvegarder ses données avant de le recréer : `minikube delete` et `-Reinitialiser` suppriment les volumes du cluster.

## Adresses Kubernetes

| Composant | URL |
|---|---|
| Frontend | https://collector.localhost |
| API Clients | https://collector.localhost/api/clients |
| API Catalogue | https://collector.localhost/api/catalogue |
| API partenaire publicité | https://collector.localhost/api/publicite/partenaires/{partenaire}/annonces |
| Keycloak (OIDC) | https://auth.collector.localhost |

Le dashboard Traefik n'est pas exposé. L'administration Keycloak `/admin` et les routes Actuator ne sont pas publiées.

## Autorité de certification locale

En l'absence de domaine public, cert-manager établit la chaîne `selfSigned → Certificate CA → ClusterIssuer ca`. Le certificat feuille couvre `collector.localhost` et `auth.collector.localhost`, est stocké dans le Secret `collector/collector-tls` et est référencé par les Ingress Traefik.

Exporter uniquement la partie publique de la CA :

```bash
make -C k8s/securite export-ca
```

Importer `k8s/securite/collector-local-ca.crt` dans le magasin de confiance du poste de démonstration. Les instructions Windows/macOS/Linux figurent dans [k8s/README.md](../k8s/README.md#tls-local-et-confiance-ca). Ne jamais exporter ni commiter le Secret privé `cert-manager/collector-local-ca`.

Vérifier l'émission et le renouvellement :

```bash
kubectl -n cert-manager get certificate collector-local-ca
kubectl -n collector get certificate collector-tls
kubectl get clusterissuer collector-selfsigned collector-ca
cmctl status certificate collector-tls -n collector
```

## Chart Helm et versions

| Composant | Référence | Version |
|---|---|---|
| cert-manager | `oci://quay.io/jetstack/charts/cert-manager` | `v1.21.3` |
| Traefik | `oci://ghcr.io/traefik/helm/traefik` | `43.1.0` |

Les paramètres versionnés se trouvent dans `k8s/securite/values-cert-manager.yaml` et `k8s/securite/values-traefik.yaml`.

## Routage et sécurité réseau

Traefik route les chemins publics :
- `/api/clients/**` vers le Service Kubernetes `clients:8081`, après retrait du préfixe `/api` ;
- `/api/catalogue/**` vers `catalogue:8082`, après retrait du préfixe `/api` ;
- `/api/publicite/partenaires/**` vers `catalogue:8082`, après retrait du préfixe `/api` ; cette route server-to-server vérifie la clé partenaire et le jeton d'audience ;
- `/` vers le frontend ;
- `/realms/**` et `/resources/**` sur l'hôte `auth.collector.localhost` vers Keycloak.

Traefik applique HSTS, `X-Content-Type-Options`, anti-framing, Referrer-Policy, CSP, CORS limité à `https://collector.localhost`, rate limiting et limite de taille des requêtes. Les services Clients et Catalogue vérifient chacun le JWT Keycloak et leurs rôles : ACHETEUR pour le profil, VENDEUR pour la gestion des articles. Le contrôle de propriété d'un article reste effectué par Catalogue.

Calico limite l'entrée de Clients, Catalogue, frontend et Keycloak aux pods Traefik et aux consommateurs internes explicitement autorisés ; PostgreSQL n'accepte que Clients, Catalogue et Keycloak. Prometheus accède aux endpoints métriques nécessaires. Les politiques actuelles filtrent l'entrée ; l'egress n'est pas encore restreint.

Le ServiceMonitor partagé couvre Clients et Catalogue ; Traefik possède son propre ServiceMonitor activé après l'installation du CRD Prometheus Operator.

## Contrôles rapides

```bash
curl -I http://collector.localhost
curl -I https://collector.localhost
curl -i https://collector.localhost/api/clients/me
curl -i https://collector.localhost/api/catalogue/categories
curl -i https://collector.localhost/api/publicite/partenaires/collector-demo/annonces
kubectl -n collector get ingress,networkpolicy,certificate
kubectl -n traefik get pods,svc
kubectl -n cert-manager get pods,clusterissuer,certificate
bash scripts/smoke-test-k8s.sh
```

Le premier `curl` doit rediriger vers HTTPS. L'appel Clients protégé sans jeton doit renvoyer `401`; le Catalogue public doit renvoyer `200`. Les tests d'intégration Java couvrent aussi les refus `403` en cas de rôle insuffisant. La CI valide les manifests et les règles statiques, mais ne crée pas de cluster Minikube : le script smoke Kubernetes doit être lancé sur un vrai cluster local pour constituer la preuve du comportement TLS/réseau en runtime.
