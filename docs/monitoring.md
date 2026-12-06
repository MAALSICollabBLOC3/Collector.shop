# Monitoring et observabilité

## Architecture

Le monitoring Kubernetes collecte les métriques applicatives et l'état du cluster :
- **Prometheus** collecte les endpoints Actuator `/actuator/prometheus` de Clients et Catalogue, les métriques Keycloak et celles de Traefik.
- **Grafana** expose les tableaux de bord.
- **Loki** reçoit les logs.
- **Alloy** collecte les logs des pods et les transmet à Loki.

La Spring Cloud Gateway n'est pas déployée sur Kubernetes. Elle reste présente dans l'environnement Docker Compose, où sa CI vérifie son routage et sa sécurité ; elle n'a donc pas de ServiceMonitor Kubernetes.

## Fichiers correspondants

| Élément | Fichiers |
|---|---|
| Valeurs Helm Prometheus, Grafana et Alertmanager | `k8s/monitoring/values-kube-prometheus-stack.yaml` |
| Valeurs Helm Loki et Alloy | `k8s/monitoring/values-loki.yaml`, `values-alloy.yaml` |
| Cibles Prometheus | `k8s/monitoring/servicemonitors.yaml` |
| ServiceMonitor Traefik | activé par la cible `traefik-servicemonitor` du Makefile |
| Alertes | `k8s/monitoring/prometheus-rules.yaml` |
| Tableaux de bord | `k8s/monitoring/dashboards/` |
| Déploiement Helm | `scripts/deploy-monitoring.sh` |

## Déploiement et vérification

```bash
./scripts/deploy-monitoring.sh
./scripts/deploy-monitoring.sh grafana
./scripts/deploy-monitoring.sh prometheus
```

Le ServiceMonitor commun cible les services Clients et Catalogue dans le namespace `collector`. Traefik expose ses métriques dans son namespace et son ServiceMonitor est activé après la création du CRD Prometheus Operator.

Les métriques applicatives sont exposées sur les ports internes des services ; les NetworkPolicies autorisent Prometheus depuis le namespace `monitoring`. Aucun Ingress public n'est créé pour Prometheus, Grafana ou les endpoints Actuator.

Le déploiement de monitoring n'est pas un test de sécurité à lui seul : consulter les cibles Prometheus, les règles d'alerte et les journaux d'exécution afin de vérifier que la collecte est effective.
