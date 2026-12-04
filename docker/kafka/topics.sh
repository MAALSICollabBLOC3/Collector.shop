#!/bin/bash
# Topics Kafka de l'environnement local : équivalent de k8s/kafka/topics.yaml
# (garder les deux identiques). Utilisé comme contrôle de santé du conteneur kafka :
# il échoue tant que Kafka ne répond pas, et crée les topics manquants
# (--if-not-exists : sans effet sur un topic déjà présent).
set -euo pipefail

creer() {
  /opt/kafka/bin/kafka-topics.sh --bootstrap-server localhost:9092 \
    --create --if-not-exists --replication-factor 1 "$@" >/dev/null
}

# Événements de profil publiés par clients ; rétention 7 jours
creer --topic clients.profils --partitions 3 --config retention.ms=604800000
