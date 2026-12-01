# syntax=docker/dockerfile:1

# ---------- Étape 1 : compilation (JDK complet + Maven Wrapper) ----------
FROM eclipse-temurin:25-jdk-alpine AS build
WORKDIR /app

COPY mvnw pom.xml ./
COPY .mvn .mvn
COPY src src

# Le cache Maven est conservé entre deux builds : les dépendances ne sont pas
# retéléchargées. Les tests tournent dans la CI, pas pendant la construction de l'image.
RUN --mount=type=cache,target=/root/.m2 \
    ./mvnw -B -q package -DskipTests \
 && cp target/clients-*.jar /app/app.jar

# ---------- Étape 2 : exécution (JRE léger, sans outils de compilation) ----------
FROM eclipse-temurin:25-jre-alpine
WORKDIR /app

# Ne jamais exécuter l'application en root dans le conteneur
RUN addgroup -S collector && adduser -S collector -G collector
USER collector

COPY --from=build --chown=collector:collector /app/app.jar app.jar

EXPOSE 8081

# La JVM s'adapte à la mémoire allouée au conteneur
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75"

HEALTHCHECK --interval=10s --timeout=3s --start-period=40s --retries=5 \
  CMD wget -qO- http://localhost:8081/actuator/health/readiness || exit 1

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
