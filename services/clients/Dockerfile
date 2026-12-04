# syntax=docker/dockerfile:1

# ---------- Étape 1 : compilation (JDK complet + Maven Wrapper) ----------
FROM eclipse-temurin:25-jdk-alpine AS build
WORKDIR /app

COPY mvnw pom.xml ./
COPY .mvn .mvn
COPY src src

# Le cache Maven est conservé entre deux builds : les dépendances ne sont pas
# retéléchargées. sharing=locked : les builds lancés en parallèle (clients, gateway)
# accèdent au cache chacun leur tour, sinon ils s'abîment mutuellement l'installation de Maven. Les tests tournent dans la CI, pas pendant la construction de l'image.
RUN --mount=type=cache,target=/root/.m2,sharing=locked \
    ./mvnw -B -q package -DskipTests \
 && cp target/clients-*.jar /app/app.jar

# ---------- Étape 2 : exécution (JRE léger, sans outils de compilation) ----------
FROM eclipse-temurin:25-jre-alpine
# Relie l'image publiée sur ghcr.io au dépôt GitHub
LABEL org.opencontainers.image.source="https://github.com/MAALSICollabBLOC3/Collector.shop" \
      org.opencontainers.image.description="Collector.shop - service clients (profils)"
WORKDIR /app

# Correctifs de sécurité des paquets système (l'image de base peut avoir quelques jours
# de retard sur les correctifs Alpine), puis utilisateur dédié : jamais de root.
RUN apk upgrade --no-cache \
 && addgroup -S collector && adduser -S collector -G collector
USER collector

COPY --from=build --chown=collector:collector /app/app.jar app.jar

# 8081 : API ; 9081 : port technique (santé, métriques)
EXPOSE 8081 9081

# La JVM s'adapte à la mémoire allouée au conteneur
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75"

HEALTHCHECK --interval=10s --timeout=3s --start-period=40s --retries=5 \
  CMD wget -qO- http://localhost:9081/actuator/health/readiness || exit 1

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
