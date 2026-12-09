# Stratégie et exécution des tests

## Tests applicatifs

| Composant | Commande | Contrôles utiles |
|---|---|---|
| Clients | `cd services/clients && ./mvnw -B verify` | JWT absent = 401, rôle ACHETEUR absent = 403, profil et données personnelles |
| Catalogue | `cd services/catalogue && ./mvnw -B verify` | lecture publique, vendeur obligatoire, rôle insuffisant = 403, contrôle de propriété |
| Gateway (mode Docker Compose) | `cd gateway && ./mvnw -B verify` | JWT, CORS, routage et refus des chemins inconnus |
| Frontend | `cd frontend && npm ci && npx ng test --watch=false` | tests unitaires Angular |
| E2E Docker Compose | `./scripts/smoke-test.sh` | Keycloak, Gateway, Clients, Catalogue, PostgreSQL, CORS et parcours fonctionnels |

Les tests d'intégration Java utilisent PostgreSQL Testcontainers. Les JWT simulés par Spring Security test permettent d'exercer les autorisations HTTP ; ils ne remplacent pas un test de signature réelle avec Keycloak dans le cluster.

## Tests statiques Kubernetes

```bash
bash scripts/test-k8s-security.sh
bash -n scripts/smoke-test-k8s.sh
kubectl kustomize k8s/securite
kubectl kustomize k8s/app
```

Le test statique vérifie notamment :
- l'absence du chart/deployment Kubernetes Spring Cloud Gateway ;
- les chemins Traefik directs vers Clients et Catalogue ;
- la suppression de `/api` avant l'arrivée au contrôleur métier ;
- les middlewares CORS, sécurité, rate limit et buffering ;
- les NetworkPolicies d'entrée ;
- l'absence de routes publiques vers `/admin`, `/actuator` et le dashboard ;
- le durcissement non-root et read-only des workloads Clients/Catalogue.

## Tests de sécurité CI

Le pipeline GitHub Actions exécute :
- Gitleaks sur tout l'historique Git ;
- Trivy sur les dépendances et images ;
- CodeQL (Java/Kotlin et JavaScript/TypeScript) ;
- SonarQube Cloud et son Quality Gate ;
- lint/rendu Helm cert-manager et Traefik, rendu Kustomize et tests statiques Kubernetes ;
- tests applicatifs, build des images et smoke test Docker Compose.

Les rapports de scan et les métadonnées (SHA, date UTC, versions des scanners) sont conservés comme artefacts GitHub Actions pendant 90 jours et/ou publiés dans l'onglet Security selon le format du scanner.

## Vérification en environnement Minikube

Après `make -C k8s/app deploy`, `minikube tunnel` et l'export de la CA publique (`make -C k8s/securite export-ca`), lancer :

```bash
bash scripts/smoke-test-k8s.sh
```

Le script vérifie les redirections HTTPS, les en-têtes de sécurité, le CORS, les API publiques et protégées, l'API partenaire publicitaire (route active, clé obligatoire), les JWT absents/falsifiés et les routes d'administration non publiées. Pour exécuter aussi les scénarios authentifiés et les contrôles de rôles sur un vrai Keycloak, fournir les variables d'environnement décrites dans le script.

**Limite :** la CI ne démarre pas de cluster Minikube ; elle valide le code, les rendus et les règles statiques. Le smoke test Kubernetes doit être exécuté sur le cluster local pour constituer la preuve du comportement TLS/réseau en runtime.
