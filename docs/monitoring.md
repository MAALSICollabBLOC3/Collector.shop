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

Les valeurs attendent le Secret Grafana `grafana-admin`. Le script de déploiement le crée au premier déploiement avec un mot de passe aléatoire, puis le conserve aux déploiements suivants (voir [Script de déploiement](#script-de-déploiement)).

### Versions des charts

Les versions des charts Helm sont figées en tête du [Makefile](../k8s/monitoring/Makefile) (variables `*_VERSION`). Un même dépôt installe donc toujours la même stack, et une nouvelle version d’un chart ne peut pas casser le déploiement à l’improviste.

| Chart | Version |
| --- | --- |
| `prometheus-community/kube-prometheus-stack` | 94.4.0 |
| `grafana/loki` | 7.7.0 |
| `grafana/alloy` | 1.16.0 |
| `headlamp/headlamp` | 0.46.0 |

Pour monter de version :
1. Lire les notes de version du chart. Les CRD de kube-prometheus-stack ne sont pas mises à jour par Helm.
2. Repérer les versions disponibles avec `helm search repo <chart> --versions`.
3. Modifier la variable dans le Makefile, redéployer sur minikube pour valider, puis commiter.

Pour un essai ponctuel sans modifier le Makefile : `./scripts/deploy-monitoring.sh deploy LOKI_VERSION=x.y.z`.

### Script de déploiement

`scripts/deploy-monitoring.sh` est la seule commande à lancer. Il transmet ses arguments au Makefile de `k8s/monitoring/`, qui contient toute la logique ; sans argument, il fait le déploiement complet.

```sh
./scripts/deploy-monitoring.sh                          # déploiement complet
./scripts/deploy-monitoring.sh deploy install-headlamp  # avec Headlamp en plus
./scripts/deploy-monitoring.sh credentials              # identifiants Grafana
./scripts/deploy-monitoring.sh help                     # liste des cibles
```

Au premier déploiement, le mot de passe admin de Grafana est généré aléatoirement et stocké dans le Secret `grafana-admin`. Les identifiants sont affichés à la fin de chaque déploiement. Aux déploiements suivants, le Secret existant est conservé. Pour imposer un mot de passe, passez la variable `GRAFANA_ADMIN_PASSWORD` au script.

## Cartographie du cluster (Headlamp)

[Headlamp](https://headlamp.dev/) est l’interface web Kubernetes du projet kubernetes-sigs. Elle cartographie les instances du cluster, alors que Grafana et Prometheus montrent les métriques et les logs.

Sa vue **Map** dessine le graphe des ressources (nœuds, Deployments, ReplicaSets, Pods, Services…) et les liens entre elles. Ce graphe se met à jour en direct : un scale, un pod qui redémarre ou un redéploiement apparaissent sans recharger la page. Elle sert à voir sur quel nœud tourne chaque instance, combien de réplicas sont actifs et dans quel état.

Headlamp est installé avec Helm, à part de la stack de monitoring : il est dans le namespace `kube-system`, avec les valeurs par défaut du chart. Le déploiement complet ne l’installe pas. Il a ses propres cibles, lancées via le script :

```sh
./scripts/deploy-monitoring.sh install-headlamp    # installe ou met à jour le chart (minikube démarré si besoin), affiche un jeton
./scripts/deploy-monitoring.sh headlamp            # affiche un nouveau jeton, puis port-forward sur http://localhost:4466
./scripts/deploy-monitoring.sh headlamp-token      # affiche un autre jeton de connexion (valable 8 h)
./scripts/deploy-monitoring.sh uninstall-headlamp  # désinstalle
```

Le jeton est créé à la demande par `kubectl create token` : il expire au bout de 8 heures et n’est stocké nulle part. Il suffit de relancer `headlamp` pour en obtenir un nouveau.

On peut surcharger les paramètres : `HEADLAMP_TOKEN_DURATION` pour la durée du jeton et `HEADLAMP_PORT` pour le port local.

Dans l’interface, le menu **Map** affiche la cartographie. On peut filtrer par namespace, par exemple `monitoring` ou celui de l’application, et regrouper par nœud ou par instance.

Le chart crée le compte de service `headlamp`, lié au rôle `cluster-admin` par le ClusterRoleBinding `headlamp-admin`. Le jeton donne donc tous les droits sur le cluster. Cet usage est réservé au minikube local : il ne faut ni exposer Headlamp par un Ingress, ni partager le jeton.

## Mise en œuvre restante

Renseigner les fichiers de valeurs Helm, les ServiceMonitors, règles et tableaux de bord, ainsi que le script d’installation. Vérifier ensuite que les endpoints Actuator sont activés et accessibles uniquement selon les besoins du monitoring.