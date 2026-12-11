# CI/CD et DevSecOps

## Pipeline GitHub Actions

Le workflow `.github/workflows/pipeline.yml` se déclenche sur les pull requests vers `dev` et `main`. Il orchestre en parallèle les tests Clients, Catalogue, Gateway (mode Docker Compose), Frontend, les contrôles de sécurité, SonarQube et les validations Helm/Kustomize.

Le job **Images** ne démarre que si tous ces contrôles réussissent. Il construit les images Docker, les scanne avec Trivy, démarre Docker Compose et exécute `scripts/smoke-test.sh`. Sur une PR vers `dev`, les images sont testées mais pas publiées ; la publication GHCR est réservée aux PR vers `main`.

Le déploiement Kubernetes Minikube reste une opération locale/manuelle. La CI ne prétend pas avoir validé un cluster Minikube en runtime.

## Contrôles de sécurité

Le workflow réutilisable `.github/workflows/securite.yml` comprend :
- **Gitleaks** : recherche de secrets sur tout l'historique Git ;
- **Trivy** : scan des dépendances du dépôt, rapport SARIF et échec sur les vulnérabilités HIGH/CRITICAL corrigibles ;
- **CodeQL** : analyse `security-extended` du Java/Kotlin et JavaScript/TypeScript.

Le workflow `.github/workflows/images.yml` scanne aussi les images Clients, Catalogue, Gateway (toujours utilisée dans Compose) et Frontend avec Trivy. Les rapports SARIF et les métadonnées de scan sont archivés comme artefacts GitHub Actions pendant 90 jours ; les rapports SARIF pris en charge sont publiés dans l'onglet Security.

Les métadonnées d'un scan contiennent le SHA du commit, la date UTC et les versions exactes des outils. Les résultats doivent être consultés et qualifiés : un scan vert ne démontre pas à lui seul l'absence de vulnérabilité.

## Validation Kubernetes

Le job `helm-kubernetes` vérifie le rendu des charts épinglés cert-manager et Traefik, construit les manifests Kustomize et exécute les assertions statiques sur les routes et NetworkPolicies. Le chart Spring Cloud Gateway n'est plus présent : Traefik est l'API gateway du déploiement Kubernetes. La Gateway applicative reste dans Docker Compose et la CI.

Le smoke test `scripts/smoke-test-k8s.sh` est une validation runtime locale séparée. Il doit être exécuté après le déploiement Minikube pour prouver le comportement réel TLS, les routes et les politiques réseau.

## Exécution locale

```bash
./scripts/run-all-tests.sh
bash scripts/test-k8s-security.sh
```

Pour la politique, le registre des risques, la procédure d'incident, les preuves et le schéma de soutenance, consulter le dossier [Sécurité](./securite/).

## CI alternative : Jenkins en local

En plus de GitHub Actions (la CI officielle, qui protège les merges), le projet peut être construit et testé par un **Jenkins local** lancé dans Docker Desktop. Les deux sont indépendants : Jenkins ne remplace aucun check de pull request.

**Périmètre** : le `Jenkinsfile` (racine du dépôt) lance les builds et tous les tests des services Java (clients, catalogue, chat, gateway : `./mvnw -B verify`, Testcontainers compris) et du front (tests puis build de production). La sécurité (Gitleaks, Trivy, CodeQL), la Quality Gate Sonar, les images, le bout en bout et la publication restent dans GitHub Actions.

**Prérequis** : Docker Desktop en conteneurs Linux, 8 Go de mémoire pour Docker conseillés, port 8085 libre. Rien d'autre à installer : Java 25 et Node 26 sont dans l'image Jenkins.

**Lancement** (Windows) :

```powershell
.\scripts\jenkins-up.ps1                        # suit la branche dev
.\scripts\jenkins-up.ps1 -Branche feat/ma-branche
.\scripts\jenkins-up.ps1 -Arreter               # arrête (configuration conservée)
.\scripts\jenkins-up.ps1 -Supprimer             # supprime tout (conteneur, image, historique)
```

Le script construit l'image, démarre Jenkins sur http://localhost:8085, crée le job `collector-shop` et lance un premier build. Il affiche l'identifiant et le mot de passe admin, générés dans `jenkins/.env` (ignoré par git). Ensuite, Jenkins vérifie GitHub toutes les 5 minutes et relance un build à chaque nouveau commit de la branche suivie. Jenkins lit le `Jenkinsfile` sur GitHub : la branche doit être poussée.

**Fichiers** :
- `jenkins/Dockerfile` : image officielle Jenkins + Java 25 + Node 26 + plugins ;
- `jenkins/plugins.txt` : plugins installés à la construction de l'image ;
- `jenkins/casc.yaml` : Configuration as Code (compte admin, job), aucun réglage à la main ;
- `Jenkinsfile` : la pipeline ;
- `scripts/jenkins-up.ps1` : lancement en une commande.

Jenkins tourne en `root` avec le socket Docker monté, pour que Testcontainers lance PostgreSQL et Kafka sur Docker Desktop (joignables par `host.docker.internal`). Ce réglage est réservé à un usage local.
