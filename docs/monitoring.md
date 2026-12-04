# Monitoring et observabilité

> **Statut : cible décrite par le PDF.** Les fichiers de configuration d’observabilité existent dans l’arborescence, mais sont actuellement vides.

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

Le PDF distingue la stack Kubernetes installée avec Helm de l’environnement Compose local optionnel.

## Mise en œuvre restante

Renseigner les fichiers de valeurs Helm, les ServiceMonitors, règles et tableaux de bord, ainsi que le script d’installation. Vérifier ensuite que les endpoints Actuator sont activés et accessibles uniquement selon les besoins du monitoring.