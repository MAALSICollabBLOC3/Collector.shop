# =============================================================================
# Image Jenkins de Collector.shop : CI alternative à GitHub Actions, en local.
# Lancée par scripts/jenkins-up.ps1. Jenkins est entièrement configuré par
# jenkins/casc.yaml (aucun assistant ni clic au premier démarrage).
#
# Outils ajoutés à l'image officielle (mêmes versions que la CI GitHub Actions) :
#   - Java 25 (Temurin) pour compiler et tester les services ;
#   - Node 26 pour le front Angular.
# Docker n'est PAS installé : les tests Testcontainers parlent directement au
# Docker de Docker Desktop par le socket monté au lancement.
# =============================================================================
FROM jenkins/jenkins:lts-jdk21

USER root

# Java 25 pour les services (Jenkins lui-même reste sur son Java 21)
COPY --from=eclipse-temurin:25-jdk /opt/java/openjdk /opt/jdk-25

# Node 26 pour le front (npm et npx sont des scripts de node_modules ;
# node a besoin de libatomic1, absente de l'image Jenkins)
COPY --from=node:26-slim /usr/local/bin/node /opt/node/bin/node
COPY --from=node:26-slim /usr/local/lib/node_modules /opt/node/lib/node_modules
RUN apt-get update && apt-get install -y --no-install-recommends libatomic1 \
    && rm -rf /var/lib/apt/lists/* \
    && ln -s ../lib/node_modules/npm/bin/npm-cli.js /opt/node/bin/npm \
    && ln -s ../lib/node_modules/npm/bin/npx-cli.js /opt/node/bin/npx \
    && /opt/node/bin/node --version && /opt/jdk-25/bin/java -version

# Plugins installés à la construction de l'image (liste : plugins.txt)
COPY plugins.txt /usr/share/jenkins/ref/plugins.txt
RUN jenkins-plugin-cli --plugin-file /usr/share/jenkins/ref/plugins.txt

# Configuration as Code : comptes, réglages et job collector-shop
COPY casc.yaml /var/jenkins_casc/casc.yaml
ENV CASC_JENKINS_CONFIG=/var/jenkins_casc/casc.yaml \
    JAVA_OPTS="-Djenkins.install.runSetupWizard=false"
