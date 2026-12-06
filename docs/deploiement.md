# Déploiement de Collector.shop

## Minikube local

Le déploiement Kubernetes utilise le CNI Calico, nécessaire pour faire respecter les objets `NetworkPolicy`. Il n'utilise plus l'addon ingress-nginx de Minikube.

### Préparer et lancer

```bash
cp docker/.env.example docker/.env
make -C k8s/app deploy
```

La cible orchestre dans l'ordre :
1. démarrage / contrôle Minikube et Calico ;
2. installation de cert-manager et de ses CRDs ;
3. installation de Traefik depuis son chart OCI officiel ;
4. création de la CA locale, du ClusterIssuer CA et du certificat TLS ;
5. application des NetworkPolicies et middlewares Traefik ;
6. déploiement de Spring Cloud Gateway depuis le chart Helm maison ;
7. déploiement de PostgreSQL, Keycloak, clients, catalogue et frontend.

Démarrer ensuite `minikube tunnel` dans un terminal séparé si le système le requiert. Sous Windows, utiliser `scripts/k8s-up.ps1`, qui gère le tunnel et les port-forwards.

**Attention :** un cluster Minikube existant sans Calico n'est pas modifié silencieusement. Sauvegarder ses données avant de le recréer : `minikube delete` et `-Reinitialiser` suppriment les volumes du cluster.

## Adresses Kubernetes

| Composant | URL |
|---|---|
| Frontend | https://collector.localhost |
| API Gateway | https://collector.localhost/api |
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
| Gateway Collector | `k8s/charts/gateway/` | `0.1.0` |

Les paramètres versionnés se trouvent dans `k8s/securite/values-cert-manager.yaml`, `k8s/securite/values-traefik.yaml` et `k8s/charts/gateway/values.yaml`.

## Sécurité réseau et routes

Calico permet d'appliquer les NetworkPolicies : l'entrée de la Gateway, du frontend et de Keycloak est limitée aux pods Traefik et aux consommateurs internes explicitement autorisés ; les services clients et catalogue n'acceptent que la Gateway et Prometheus ; PostgreSQL n'accepte que clients, Catalogue et Keycloak. Prometheus accède aux endpoints métriques nécessaires.

Les Ingress ne créent pas de route pour `/admin`, `/actuator/**` ou le dashboard Traefik. Les routes API restent explicites dans Spring Cloud Gateway. La gateway vérifie le JWT avec l'issuer public HTTPS et le JWKS interne de Keycloak.

Le monitoring active les ServiceMonitors de la Gateway et de Traefik après l'installation du CRD Prometheus Operator. Sans monitoring, les métriques applicatives restent activées, mais aucun ServiceMonitor n'est créé automatiquement.

## Contrôles rapides

```bash
curl -I http://collector.localhost
curl -I https://collector.localhost
curl -i https://collector.localhost/api/clients/me
kubectl -n collector get ingress,networkpolicy,certificate
kubectl -n traefik get pods,svc
kubectl -n cert-manager get pods,clusterissuer,certificate
```

Le premier `curl` doit rediriger vers HTTPS ; l'appel API protégé sans jeton doit renvoyer `401`. Un jeton valide mais sans rôle attendu doit être refusé par le microservice avec `403`.
