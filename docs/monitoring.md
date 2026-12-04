# Monitoring et observabilité

> **Statut : en cours.** Une configuration de base kube-prometheus-stack est proposée pour Minikube ; les autres fichiers d’observabilité restent à compléter.

## Architecture cible

Le PDF prévoit un namespace dédié au monitoring, avec une installation Helm :

- **Prometheus** collecte les métriques applicatives, notamment sur `/actuator/prometheus`.
- **Grafana** expose les tableaux de bord.
- **Loki** reçoit les logs.
- **Tempo** reçoit les traces.

Les services Spring et la gateway sont prévus avec Actuator et Micrometer. Les manifestes ServiceMonitor configurent la collecte ; les règles Prometheus portent les alertes et les tableaux de bord Grafana couvrent la vue d’ensemble des microservices, la JVM et Keycloak.

## Fichiers correspondants

| Élément | Fichiers |
| --- | --- |
| Valeurs Helm Prometheus, Grafana et Alertmanager | `k8s/monitoring/values-kube-prometheus-stack.yaml` |
| Valeurs Helm Loki, Alloy et Tempo | `k8s/monitoring/values-loki.yaml`, `values-alloy.yaml`, `values-tempo.yaml` |
| Cibles Prometheus | `k8s/monitoring/servicemonitors.yaml` |
| Alertes | `k8s/monitoring/prometheus-rules.yaml` |
| Accès Grafana | `k8s/monitoring/grafana-ingress.yaml` |
| Tableaux de bord | `k8s/monitoring/dashboards/` |
| Déploiement Helm | `scripts/deploy-monitoring.sh` |
| Option de monitoring Docker local | `docker/docker-compose.monitoring.yml` |
| Métriques métier des services | `services/*/src/main/java/com/projet/*/metrics/` |

Le PDF distingue la stack Kubernetes installée avec Helm de l’environnement Compose local optionnel. Le fichier `values-kube-prometheus-stack.yaml` ne surcharge que les paramètres utiles au projet : secret Grafana, persistance Prometheus/Grafana, rétention Prometheus de sept jours et découverte des ServiceMonitors sans filtre de labels Helm.

Avant l’installation, créer le Secret Grafana attendu par les valeurs :

```sh
kubectl -n monitoring create secret generic grafana-admin \
  --from-literal=admin-user=admin \
  --from-literal=admin-password='<mot-de-passe-à-remplacer>'

helm upgrade --install monitoring prometheus-community/kube-prometheus-stack \
  --namespace monitoring --create-namespace \
  -f k8s/monitoring/values-kube-prometheus-stack.yaml
```

### Versions des charts

Les versions des charts Helm sont figées dans [`k8s/monitoring/versions.conf`](../k8s/monitoring/versions.conf). Le Makefile et le script lisent tous les deux ce fichier, qui est la seule source. Un même dépôt installe donc toujours la même stack, et une nouvelle version d’un chart ne peut pas casser le déploiement à l’improviste.

| Chart | Version |
| --- | --- |
| `prometheus-community/kube-prometheus-stack` | 94.4.0 |
| `grafana/loki` | 7.7.0 |
| `grafana/alloy` | 1.16.0 |
| `headlamp/headlamp` | 0.46.0 |

Pour monter de version :
1. Lire les notes de version du chart. Les CRD de kube-prometheus-stack ne sont pas mises à jour par Helm.
2. Repérer les versions disponibles avec `helm search repo <chart> --versions`.
3. Modifier `versions.conf`, redéployer sur minikube pour valider, puis commiter.

Pour un essai ponctuel sans modifier le fichier : `make deploy LOKI_VERSION=x.y.z`, ou `LOKI_VERSION=x.y.z ./scripts/deploy-monitoring.sh`.

### Script de déploiement

`scripts/deploy-monitoring.sh` déploie toute la stack sans passer par `make`. Il enchaîne les mêmes étapes que `make -C k8s/monitoring deploy` : minikube, namespace, dépôts Helm, secret Grafana, kube-prometheus-stack, Loki, Alloy, ServiceMonitors, règles d’alerte et dashboards. Il lit les mêmes fichiers de `k8s/monitoring/`.

```sh
GRAFANA_ADMIN_PASSWORD='<mot-de-passe>' ./scripts/deploy-monitoring.sh   # premier déploiement
./scripts/deploy-monitoring.sh --headlamp                                 # relance, avec Headlamp en plus
./scripts/deploy-monitoring.sh --dry-run                                  # simulation, aucun changement
```

Le mot de passe n’est requis qu’au premier déploiement : ensuite, le secret existant est conservé. Les paramètres du Makefile se surchargent aussi par variable d’environnement (`NAMESPACE`, `HELM_TIMEOUT`, versions…).

Le Makefile et le script font le même déploiement chacun de leur côté : une nouvelle étape doit être ajoutée aux deux.

## Cartographie du cluster (Headlamp)

[Headlamp](https://headlamp.dev/) est l’interface web Kubernetes du projet kubernetes-sigs. Elle cartographie les instances du cluster, alors que Grafana et Prometheus montrent les métriques et les logs.

Sa vue **Map** dessine le graphe des ressources (nœuds, Deployments, ReplicaSets, Pods, Services…) et les liens entre elles. Ce graphe se met à jour en direct : un scale, un pod qui redémarre ou un redéploiement apparaissent sans recharger la page. Elle sert à voir sur quel nœud tourne chaque instance, combien de réplicas sont actifs et dans quel état.

Headlamp est installé avec Helm, à part de la stack de monitoring : il est dans le namespace `kube-system`, avec les valeurs par défaut du chart. `make deploy` ne l’installe pas. Il a ses propres cibles dans le [Makefile](../k8s/monitoring/Makefile) :

```sh
make -C k8s/monitoring install-headlamp    # installe ou met à jour le chart (minikube démarré si besoin)
make -C k8s/monitoring headlamp-token      # affiche un jeton de connexion (valable 8 h)
make -C k8s/monitoring headlamp            # port-forward sur http://localhost:4466, coller le jeton
make -C k8s/monitoring uninstall-headlamp  # désinstalle
```

On peut surcharger les paramètres : `HEADLAMP_TOKEN_DURATION` pour la durée du jeton et `HEADLAMP_PORT` pour le port local.

Dans l’interface, le menu **Map** affiche la cartographie. On peut filtrer par namespace, par exemple `monitoring` ou celui de l’application, et regrouper par nœud ou par instance.

Le chart crée le compte de service `headlamp`, lié au rôle `cluster-admin` par le ClusterRoleBinding `headlamp-admin`. Le jeton donne donc tous les droits sur le cluster. Cet usage est réservé au minikube local : il ne faut ni exposer Headlamp par un Ingress, ni partager le jeton.

## Mise en œuvre restante

Renseigner les fichiers de valeurs Helm, les ServiceMonitors, règles et tableaux de bord, ainsi que le script d’installation. Vérifier ensuite que les endpoints Actuator sont activés et accessibles uniquement selon les besoins du monitoring.