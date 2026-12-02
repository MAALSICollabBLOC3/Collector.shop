# Collector.shop

Documentation du projet : [docs/README.md](./docs/README.md).

> État actuel : la documentation décrit une architecture cible. Les composants applicatifs, les manifestes de déploiement et les scripts techniques sont encore principalement des emplacements vides. Seule la stack de monitoring (Prometheus, Grafana, Alertmanager, Loki, Alloy) est déployable. L'outil d'analyse retenu est SonarCloud.

## Monitoring

La stack de monitoring se déploie sur minikube à l'aide du [Makefile](./k8s/monitoring/Makefile) de `k8s/monitoring/`.

Elle comprend `kube-prometheus-stack` pour les métriques et les alertes, Loki pour le stockage des logs, et Alloy pour la collecte des logs des pods. Les logs se consultent dans Grafana, via Explore > Loki.

Prérequis : `docker`, `kubectl` et `make`. Pour installer `helm` et `minikube`, lancez `make -C k8s/monitoring install-tools`.

```bash
# Déploiement complet : minikube, namespace, dépôt Helm, secret Grafana, chart
GRAFANA_ADMIN_PASSWORD='mot-de-passe' make -C k8s/monitoring deploy

# Accès aux interfaces par port-forward (une commande par terminal)
make -C k8s/monitoring grafana       # http://localhost:3000
make -C k8s/monitoring prometheus    # http://localhost:9090
make -C k8s/monitoring alertmanager  # http://localhost:9093
```

Pour voir toutes les cibles (statut, identifiants, désinstallation…), lancez `make -C k8s/monitoring help`. Le détail de la stack est décrit dans [docs/monitoring.md](./docs/monitoring.md).

## Membres
Fouade
Myrieme
Yann
Ramsses
Christopher
