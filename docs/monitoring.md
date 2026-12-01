# Monitoring et observabilité

> **Environnement local : Minikube.** La stack Kubernetes est la voie recommandée ; Compose reste une option isolée.

## Architecture cible

Le namespace `monitoring` héberge la stack installée par Helm :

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
| Stack locale optionnelle hors Minikube | `docker/docker-compose.monitoring.yml` |
| Métriques métier des services | `services/*/src/main/java/com/projet/*/metrics/` |

## Déployer sur Minikube

Depuis la racine du dépôt, démarrer Minikube, activer l’Ingress (si nécessaire), puis installer la stack :

```sh
minikube start
minikube addons enable ingress
./scripts/deploy-monitoring.sh
```

Le compte Grafana est `admin`. Le mot de passe est généré au premier déploiement et conservé dans le secret Kubernetes `monitoring/grafana-admin` ; pour le récupérer :

```sh
kubectl -n monitoring get secret grafana-admin \
  -o jsonpath='{.data.admin-password}' | base64 --decode
```

Pour ouvrir Grafana en local sans dépendre de la résolution DNS de l’Ingress Minikube :

```sh
kubectl -n monitoring port-forward svc/kube-prometheus-stack-grafana 3001:80
```

Puis ouvrir `http://localhost:3001`. Alloy collecte les journaux des pods du namespace `default`. Prometheus scrape les services correspondant au ServiceMonitor dans ce même namespace.

## Mise en œuvre restante

Renseigner les propriétés Spring (`spring.application.name`, OTLP, Actuator et Micrometer) dans les services applicatifs. Les déploiements Kubernetes doivent aussi déclarer un port nommé `http` et les labels `app.kubernetes.io/component` attendus par le ServiceMonitor. La collecte est configurée pour les workloads applicatifs du namespace `default`.