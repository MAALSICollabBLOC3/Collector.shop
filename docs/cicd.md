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
