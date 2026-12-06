# ADR 004 — Traefik comme API gateway Kubernetes

- **Statut :** accepté
- **Date :** 2026-12-06
- **Contexte :** le projet installe Traefik comme reverse proxy d'entrée du cluster, avec terminaison TLS cert-manager, middlewares de sécurité et routage des Ingress. Déployer aussi la Spring Cloud Gateway dans Kubernetes créerait un composant et un saut réseau supplémentaires alors que Traefik assure déjà le rôle de gateway d'entrée.
- **Décision :** sur Kubernetes, Traefik route directement `/api/clients/**` vers le Service Clients et `/api/catalogue/**` vers le Service Catalogue, après retrait du préfixe public `/api`. Le middleware CORS autorise uniquement l'origine frontend ; rate limit, buffering et headers restent appliqués à l'entrée.
- **Sécurité :** Traefik ne se substitue pas aux contrôles métier. Clients et Catalogue vérifient chacun la signature/issuer du JWT Keycloak et leurs rôles. Catalogue vérifie aussi la propriété de l'article. Les NetworkPolicies n'autorisent que Traefik et Prometheus sur les ports HTTP des services.
- **Conséquences :** le chart et les manifests Kubernetes de la Spring Cloud Gateway sont supprimés. Une étape de migration désinstalle l'ancienne release Helm et ses NetworkPolicies historiques. Le code Gateway, ses tests, son image et son utilisation dans Docker Compose sont conservés.
- **Fichiers correspondants :** `k8s/securite/ingress.yaml`, `middlewares.yaml`, `network-policies.yaml`, `k8s/securite/Makefile`, `services/clients/`, `services/catalogue/`, `gateway/`.

Cette décision s'applique à Kubernetes uniquement. Docker Compose conserve la Spring Cloud Gateway comme point d'entrée de l'environnement local.
