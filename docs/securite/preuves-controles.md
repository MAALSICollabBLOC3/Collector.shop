# Preuves des contrôles de sécurité

Ce document associe chaque contrôle à son emplacement de code, son test et sa source de preuve. Les résultats dynamiques doivent être archivés avec la date UTC, le SHA du commit et la version des outils.

## Contrôles applicatifs

| Contrôle | Implémentation | Test / preuve |
|---|---|---|
| JWT et rôle ACHETEUR sur le profil | `services/clients/.../config/SecurityConfig.java` | `ProfilApiTest` : sans token 401, rôle absent 403, token avec rôle accès autorisé |
| JWT et rôle VENDEUR | `services/catalogue/.../config/SecurityConfig.java` | `CatalogueApiTest` : sans token 401, acheteur 403, vendeur autorisé |
| Propriété d'un article | Service Catalogue | `CatalogueApiTest` : un vendeur ne modifie/supprime pas l'article d'un autre vendeur |
| JWT, CORS et premier contrôle | `gateway/src/main/java/.../SecurityConfig.java` | `GatewayRoutageSecuriteTest` en environnement Docker Compose |
| Consentement publicitaire et minimisation | service Clients + API partenaires Catalogue | tests dédiés du use case publicitaire dans PR #78 |
| Authentification et participation Chat | services/chat SecurityConfig et ChatService | ChatApiTest : 401 sans JWT, création réservée ACHETEUR, accès historique réservé aux participants (404 pour un tiers) |
| Résolution de l'identité vendeur | CatalogueParticipantsClient + ChatInternalController, jeton serveur-à-serveur | CatalogueApiTest : jeton absent/incorrect 401, jeton valide retourne le vendeur ; le DTO Catalogue public ne révèle pas le vendeur |
| Protection PII dans les messages | PiiDetector, ChatService, ModerationEvent | PiiDetectorTest et ChatApiTest : formats email/téléphone normalisés bloqués en 422, contenu brut non stocké |
| Filtrage réseau du service Chat | NetworkPolicies Chat, Traefik, Catalogue, Keycloak et PostgreSQL | tests statiques + probes egress Calico ; smoke test runtime Minikube à archiver après déploiement |

## Contrôles d'infrastructure

| Contrôle | Implémentation | Preuve automatisée / manuelle |
|---|---|---|
| TLS local | cert-manager et CA locale dans `k8s/securite/` | `kubectl get certificate`, `cmctl status certificate`, smoke test HTTPS sur Minikube |
| Point d'entrée et middlewares | chart Traefik, Ingress et Middlewares | rendu Helm/Kustomize + tests statiques + smoke test HTTP |
| Accès réseau ingress/egress | `k8s/securite/network-policies.yaml`, Calico | `scripts/test-k8s-security.sh` + `scripts/smoke-test-k8s-egress.sh` : DNS, JWKS, API Kubernetes, PostgreSQL, ports interdits et egress Internet ; rendu Kustomize |
| Durcissement Clients/Catalogue | UID 10001, non-root, read-only rootfs, seccomp, capabilities supprimées | test statique YAML/Dockerfile, puis `kubectl get pod -o yaml` en runtime |
| Secrets | `.env` local, Secrets Kubernetes et GitHub Actions Secrets | Gitleaks sur l'historique complet ; revue des paramètres et rotation en cas d'exposition |

## Scans de sécurité et qualité

| Outil | Périmètre | Workflow |
|---|---|---|
| Gitleaks | secrets dans l'historique Git complet | `.github/workflows/securite.yml` |
| Trivy | dépendances et systèmes de fichiers | `.github/workflows/securite.yml` |
| CodeQL | Java/Kotlin et JavaScript/TypeScript, requêtes security-extended | `.github/workflows/securite.yml` |
| Trivy | images Clients, Catalogue, Chat, Gateway et Frontend | `.github/workflows/images.yml` |
| SonarQube Cloud | bugs, vulnérabilités, hotspots, couverture et Quality Gate | `.github/workflows/sonar.yml` |
| Helm / Kustomize | rendu des charts cert-manager/Traefik et manifests | job `helm-kubernetes` du pipeline |

Les résultats de scan sont publiés dans GitHub Security lorsque le workflow le permet. Les rapports JSON/SARIF, métadonnées (SHA, date UTC, versions des scanners) et logs nécessaires à l'audit doivent être conservés comme artefacts GitHub Actions pour une période de 90 jours. Un rapport vert ne prouve pas l'absence de vulnérabilité : les alertes détectées doivent être qualifiées, corrigées ou acceptées formellement avec justification.

## Commandes de vérification

```bash
# Tests applicatifs
(cd services/clients && ./mvnw -B verify)
(cd services/catalogue && ./mvnw -B verify)
(cd services/chat && ./mvnw -B verify)
(cd gateway && ./mvnw -B verify)
(cd frontend && npm ci && npx ng test --watch=false)

# Contrôles de configuration Kubernetes
bash scripts/test-k8s-security.sh
kubectl kustomize k8s/securite
kubectl kustomize k8s/app
bash -n scripts/smoke-test-k8s-egress.sh

# Sur Minikube réellement déployé (après export de la CA)
make -C k8s/securite export-ca
bash scripts/smoke-test-k8s.sh
bash scripts/smoke-test-k8s-egress.sh
```

## Limites des preuves

La CI peut vérifier les tests logiciels, les scans et le rendu des manifestes. Elle ne démarre pas de cluster Minikube ; par conséquent, l'émission/renouvellement TLS, la confiance du navigateur, les chemins Traefik en runtime et l'application effective des NetworkPolicies ne sont considérés comme prouvés qu'après exécution du smoke test sur le cluster local et archivage de ses résultats.
