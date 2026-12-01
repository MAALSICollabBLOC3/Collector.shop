# Stratégie de tests

> **Statut : stratégie cible.** Les emplacements de tests sont présents, mais les fichiers de test et les manifestes de build associés sont actuellement vides.

## Niveaux de test et emplacements

| Niveau | Emplacement prévu | Outils/objectif |
| --- | --- | --- |
| Tests unitaires et web Angular | `frontend/src/**/*.spec.ts` | Tests Angular (`ng test`) |
| Tests backend unitaires, web, repository et intégration | `gateway/src/test/`, `services/*/src/test/` | JUnit, Mockito, Spring Test et Testcontainers selon le type de test |
| Tests de contrat | `services/*/src/test/java/.../contract/`, `tests/contract/pacts/` | Vérification des contrats Pact |
| Tests E2E | `tests/e2e/` | Playwright sur l’environnement Docker, avec fixture Keycloak |
| Tests fonctionnels | `tests/functional/features/` | Scénarios Gherkin/Cucumber prévus |
| Tests de performance | `tests/performance/` | Scripts k6 |
| Tests smoke Kubernetes | `tests/smoke/smoke-test.sh` | Vérifications de santé, jeton et API via l’Ingress |

Chaque service gère ses migrations Flyway sous `services/<service>/src/main/resources/db/migration/`. Les tests repository et intégration devraient utiliser PostgreSQL via Testcontainers, selon le découpage décrit dans le PDF.

## Exécution prévue

Le script `scripts/run-all-tests.sh` est prévu pour lancer `mvn verify` sur les POM présents puis les tests Angular. Le script `scripts/run-e2e.sh` est prévu pour lancer l’environnement Docker et les tests Playwright. Après déploiement Minikube, `scripts/smoke-test-k8s.sh` appellera le test smoke. Les tests de performance sont optionnels et se trouvent sous `tests/performance/`.

## État actuel et limites

`scripts/run-all-tests.sh`, `scripts/run-e2e.sh` et `scripts/smoke-test-k8s.sh` sont vides. Les POM Maven, les fichiers npm, les sources de tests backend, Angular et E2E sont également vides. Aucun niveau de test n'est donc exécutable de bout en bout.

## Ordre de validation

1. Tests unitaires et d’intégration backend et front.
2. Analyse SonarCloud et quality gate.
3. Construction des images.
4. Tests E2E sur Docker Compose.
5. Déploiement Minikube et tests smoke.
6. Tests k6 facultatifs, avec observation des résultats dans Grafana.

Voir aussi [CI/CD](./cicd.md) et [Déploiement](./deploiement.md).