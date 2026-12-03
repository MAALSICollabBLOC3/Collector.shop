# syntax=docker/dockerfile:1

# ---------- Étape 1 : compilation Angular ----------
FROM node:26-alpine AS build
WORKDIR /app

# Dépendances d'abord (couche mise en cache tant que package*.json ne change pas).
# npm ci : installe exactement les versions du package-lock.json.
COPY package.json package-lock.json ./
RUN --mount=type=cache,target=/root/.npm npm ci --no-audit --no-fund

COPY . .
RUN npx ng build --configuration production

# ---------- Étape 2 : service des fichiers par nginx (sans Node, sans root) ----------
FROM nginxinc/nginx-unprivileged:1.29-alpine
# Relie l'image publiée sur ghcr.io au dépôt GitHub
LABEL org.opencontainers.image.source="https://github.com/MAALSICollabBLOC3/Collector.shop" \
      org.opencontainers.image.description="Collector.shop - application web Angular"

# Modèles traités au démarrage par l'image nginx (remplacement des ${VARIABLES})
COPY nginx/default.conf.template nginx/config.json.template /etc/nginx/templates/
# Le config.json de développement n'est pas embarqué : il est généré au démarrage
COPY --from=build /app/dist/frontend/browser /usr/share/nginx/html
# Correctifs de sécurité des paquets système (l'image de base peut avoir quelques jours
# de retard sur les correctifs Alpine), puis retour à l'utilisateur non root.
USER root
RUN apk upgrade --no-cache \
 && rm -f /usr/share/nginx/html/config.json
USER nginx

# Valeurs par défaut (environnement local) ; surchargées par docker-compose / Kubernetes
ENV API_URL=http://localhost:8080/api \
    API_ORIGIN=http://localhost:8080 \
    OIDC_AUTHORITY=http://localhost:8180/realms/collector \
    AUTH_ORIGIN=http://localhost:8180 \
    OIDC_CLIENT_ID=collector-frontend

EXPOSE 8080

HEALTHCHECK --interval=10s --timeout=3s --retries=3 \
  CMD wget -qO /dev/null http://127.0.0.1:8080/ || exit 1
