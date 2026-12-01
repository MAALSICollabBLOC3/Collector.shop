# Organisation du développement sur GitHub

## Configuration GitHub

> **Statut : organisation cible proposée.** Cette page décrit la configuration souhaitée ; aucun dépôt séparé, workflow, règle de branche ou environnement GitHub n'est actuellement configuré dans le dépôt observé.

Cette organisation est proposée pour développer Collector.shop sur GitHub avec une équipe de 5 personnes. Elle vise à livrer une application de qualité, sécurisée, notamment pour les transactions financières, et facile à faire évoluer, tout en restant légère pour une petite équipe.

### Objectifs

- **Qualité** : code relu, testé et analysé avant toute fusion.
- **Sécurité** : contrôles automatiques intégrés dès le dépôt (Dev(Sec)Ops).
- **Rapidité** : branches courtes, déploiements automatisés et retours rapides.
- **Traçabilité** : chaque changement est lié à une issue, une revue et un déploiement.

### Structure des dépôts

Avec une douzaine de services et 5 développeurs, un dépôt par service alourdirait le travail entre la synchronisation, les versions et les droits. Nous retenons un monorepo applicatif et un dépôt séparé pour les déploiements.

| Dépôt | Contenu |
| --- | --- |
| `collector-platform` (monorepo) | `services/` (un dossier par service métier), `frontend/` (portail utilisateur et administration), `libs/` (code partagé), `docs/` (ADR, schémas, plan de sécurité), `.github/` (workflows, modèles) |
| `collector-gitops` | Manifestes de déploiement par environnement (dev, staging, prod), lus par l’outil de déploiement continu. Droits d’accès restreints et historique des déploiements. |

### Stratégie de branches et de commits

Nous appliquons un trunk-based development allégé, adapté à une petite équipe.

- `main` : toujours déployable et protégée.
- Branches courtes : 1 à 3 jours maximum, nommées `feat/123-description`, `fix/145-description` ou `chore/...` ; le numéro correspond à celui de l’issue.
- Commits : format Conventional Commits (`feat:`, `fix:`, `docs:`, `chore:`).
- Fusion : squash pour conserver un historique linéaire et lisible.
- Versions : tags SemVer (`v1.0.0`) déclenchant les releases.

### Protection de la branche `main`

- Pull request obligatoire avec au moins 2 validateurs.
- Contrôles CI obligatoires (tests, lint, scans) avant la fusion.
- Pas de push direct ni de force-push.
- Conversations résolues avant fusion.
- Modèle de pull request avec checklist : tests ajoutés, impact sécurité, documentation à jour.

### Pipelines CI/CD

Dans le monorepo, chaque workflow ne s’exécute que pour les dossiers modifiés grâce aux filtres de chemin.

| Workflow | Déclencheur | Rôle |
| --- | --- | --- |
| `ci.yml` | Pull request | Lint, tests unitaires, build et tests d’intégration |
| `security.yml` | Pull request et hebdomadaire | Analyse SonarCloud, revue des dépendances, détection de secrets et scan d’image (Trivy) |
| `build-push.yml` | Fusion sur `main` | Construction de l’image, signature et publication dans le registre (GHCR) |
| `deploy.yml` | Fin du build | Mise à jour du tag d’image dans `collector-gitops` |
| `release.yml` | Tag `v*` | Notes de version et promotion vers la production |
| `perf.yml` | Nocturne ou manuel | Tests de charge et de performance sur la pré-production |

Les environnements GitHub (dev, staging, prod) portent chacun leurs secrets. Le déploiement en dev est automatique, en staging après réussite des tests, et en prod après validation manuelle du lead et du référent sécurité.

### Sécurité du dépôt

- Dependabot pour les dépendances et les actions GitHub.
- Secret scanning avec push protection.
- Authentification à deux facteurs obligatoire pour tous les membres.
- Permissions minimales dans les workflows, avec `permissions:` explicites, et actions épinglées par version.
- Secrets uniquement dans les environnements GitHub ou le coffre-fort, jamais dans le code.

### Pilotage du travail

- GitHub Project (kanban) : Backlog, Prêt, En cours, En revue, Terminé.
- Issues : modèles pour user story, bug et tâche technique.
- Labels : `service:paiement`, `sécurité`, `V1`, `V2`.
- Jalons : V1 et V2.
- Définition de « terminé » : code relu, tests verts, scans sans vulnérabilité critique, documentation à jour et déploiement en dev.
- Rituels : daily de 15 minutes, revue hebdomadaire et rétrospective.

### Répartition des rôles

| # | Rôle principal | Périmètre | Responsabilité GitHub |
| --- | --- | --- | --- |
| 1 | Lead developer / architecte | Architecture et choix techniques | Propriétaire des dépôts, ADR et arbitrage des pull requests |
| 2 | Développeur backend | Commandes, paiement et catalogue | CODEOWNERS des services métier |
| 3 | Développeur backend / frontend | Portails, chat et notifications | CODEOWNERS du frontend |
| 4 | DevOps | Plateforme et déploiement | Workflows, registre, `collector-gitops` et cluster |
| 5 | Sécurité / QA | Sécurité applicative et tests | `security.yml`, stratégie de tests, revue des accès et gestion des risques |

Chacun reste développeur : les rôles 4 et 5 sont des référents, pas des silos. Les relectures de pull requests sont croisées et les rôles de relecteur tournent pour partager les connaissances.

### Outils collaboratifs

- GitHub : code, issues, projet, actions et wiki.
- Teams (Microsoft 365) : communication quotidienne et visioconférences, avec notifications GitHub pour les pull requests et les pipelines.
- Draw.io : schémas d’architecture versionnés dans `docs/`.
- OneDrive / SharePoint : supports de présentation et documents non techniques.

### Risques et amélioration continue

| Risque / difficulté anticipée | Réponse |
| --- | --- |
| Conflits de fusion fréquents | Branches courtes, rebase régulier et découpage fin des tickets |
| Relectures qui bloquent le flux | Objectif de relecture sous 24 h et pull requests de petite taille |
| Pipelines lents | Filtres par chemin, cache et tests lourds en nocturne |
| Connaissance concentrée sur un membre | Rotation des relecteurs, documentation dans `docs/` et binômage |
| Fuite de secret ou dépendance vulnérable | Secret scanning, Dependabot et scans à chaque pull request |

La rétrospective hebdomadaire permet d’ajuster ces règles : taille des PR, délais et règles de protection. Elle alimente la capitalisation de l’expérience présentée en fin de soutenance.