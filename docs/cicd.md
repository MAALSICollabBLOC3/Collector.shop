# CI/CD

> **Statut : chaîne cible.** Aucun workflow GitHub Actions n'est actuellement présent dans le dépôt. Les étapes ci-dessous décrivent la chaîne prévue.

Le workflow cible devrait se trouver dans `.github/workflows/ci-cd.yml`.

## Déclencheurs et étapes prévus

- Pull request vers `main` : tests backend et front, puis analyse SonarCloud et contrôle du quality gate.
- Push vers `main` : mêmes vérifications, construction des images Docker, lancement de Docker Compose puis tests E2E.
- Exécution manuelle depuis l’onglet **Actions**.

Dans l'implémentation cible, le workflow pourra être limité ou non aux filtres de chemins selon les besoins de maintenance. Le build des images ne doit pas s’exécuter sur une pull request. Le job de déploiement Compose doit être réservé aux pushes sur `main`.

## Configuration GitHub

Dans **Settings > Secrets and variables > Actions** :

- Secret `SONAR_TOKEN` : jeton SonarCloud.
- Variable `SONAR_ORGANIZATION` : clé de l’organisation SonarCloud.
- Variable `SONAR_PROJECT_KEY` : clé du projet SonarCloud.
- Variable `CONTAINER_REGISTRY` : si elle est renseignée, le workflow cible pourra publier les images dans le registre configuré. Cette étape n'est pas encore implémentée.

Le workflow cible utilisera aussi `GITHUB_TOKEN` pour l’analyse. Les noms de variables seront référencés sous `vars.*`, et le jeton Sonar sous `secrets.SONAR_TOKEN`.

## Ordre d’exécution local

```bash
./scripts/run-all-tests.sh
export SONAR_TOKEN="..."
export SONAR_ORGANIZATION="organisation"
export SONAR_PROJECT_KEY="cle-du-projet"
./scripts/sonar-analyse.sh
./scripts/build-images.sh
```

Les scripts de tests, d’analyse et de construction sont prévus dans `scripts/`. Ils sont actuellement tous vides ; les composants dont les fichiers de build ne sont pas initialisés ne peuvent pas être construits ou ignorés automatiquement avec fiabilité.

## Écart entre le PDF et la configuration actuelle

Le choix retenu est explicitement **SonarCloud**. L'analyse locale ou CI doit utiliser [scripts/sonar-analyse.sh](../scripts/sonar-analyse.sh) avec les variables `SONAR_TOKEN`, `SONAR_ORGANIZATION` et `SONAR_PROJECT_KEY`. Une instance locale SonarQube n'est pas retenue.

Le workflow CI/CD n'est pas encore créé. Les POM Maven, les manifestes Compose, les configurations de composants et les scripts d'E2E et de déploiement sont également vides. Le dépôt ne constitue donc pas encore une chaîne de livraison opérationnelle de bout en bout. La publication dans un registre et le déploiement Minikube ne sont pas implémentés.
