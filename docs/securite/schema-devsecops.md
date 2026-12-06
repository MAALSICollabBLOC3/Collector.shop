# Schéma DevSecOps — support de soutenance

## Cycle de livraison sécurisé

```mermaid
flowchart TD
    A["Développement<br/>règles de sécurité + tests"] --> B["Pull request<br/>revue et traçabilité"]
    B --> C["CI applicative<br/>Clients · Catalogue · Gateway · Frontend"]
    B --> D["Scans sécurité<br/>Gitleaks · Trivy · CodeQL"]
    B --> E["Qualité & infrastructure<br/>Sonar Quality Gate · Helm · Kustomize"]
    C --> F{"Tous les contrôles passent ?"}
    D --> F
    E --> F
    F -- Non --> G["Blocage PR<br/>qualification et correction"]
    G --> B
    F -- Oui --> H["Build des images<br/>Trivy sur les images"]
    H --> I["E2E Docker Compose<br/>smoke tests"]
    I --> J["Artefacts de preuve<br/>SARIF · versions · SHA · date"]
    J --> K["Revue humaine et fusion"]
    K --> L["Déploiement manuel Minikube"]
    L --> M["Contrôles runtime<br/>TLS · CORS · JWT · réseau · routes"]
    M --> N["Suivi des vulnérabilités<br/>incidents · mises à jour · re-scans"]
    N --> A
```

## Explication orale

La sécurité commence dès le développement avec les règles d'accès, la validation des entrées et les tests. À chaque pull request, la CI lance les tests de tous les composants, les scans Gitleaks, Trivy et CodeQL, l'analyse Sonar et le rendu des charts/manifests Kubernetes. Si un contrôle échoue, la PR est bloquée, le risque est qualifié et le code est corrigé.

Quand les contrôles passent, les images sont construites et scannées, puis l'application est testée en bout en bout avec Docker Compose. Les rapports et métadonnées sont archivés comme preuves. La fusion reste une décision humaine. Le déploiement Minikube est ensuite vérifié séparément : la CI ne prétend pas avoir testé un cluster local qu'elle n'a pas démarré.

Enfin, les alertes et incidents alimentent le registre des risques et les prochains cycles de développement. Les scans sont relancés régulièrement, même sans changement de code, pour prendre en compte les nouvelles CVE.
