# syntax=docker/dockerfile:1
FROM eclipse-temurin:25-jdk-alpine AS build
WORKDIR /app
COPY mvnw pom.xml ./
COPY .mvn .mvn
COPY src src
RUN --mount=type=cache,target=/root/.m2,sharing=locked ./mvnw -B -q package -DskipTests && cp target/chat-*.jar /app/app.jar

FROM eclipse-temurin:25-jre-alpine
LABEL org.opencontainers.image.source="https://github.com/MAALSICollabBLOC3/Collector.shop" \
      org.opencontainers.image.description="Collector.shop - service Chat sécurisé"
WORKDIR /app
RUN apk upgrade --no-cache && addgroup -S -g 10001 collector && adduser -S -D -H -u 10001 -G collector collector
USER 10001:10001
COPY --from=build --chown=collector:collector /app/app.jar app.jar
EXPOSE 8083
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75"
HEALTHCHECK --interval=10s --timeout=3s --start-period=40s --retries=5 CMD wget -qO- http://localhost:8083/actuator/health/readiness || exit 1
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
