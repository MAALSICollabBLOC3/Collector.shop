# Gestion des incidents de sécurité

## Objectif et périmètre

Cette procédure s'applique au dépôt GitHub, à la CI, aux images, à l'environnement Docker Compose, au cluster Minikube et aux données du POC Collector.shop.

## 1. Détection

Sources à surveiller :
- alertes Gitleaks et secrets détectés dans une PR ;
- alertes Trivy sur les dépendances, les images ou le système de fichiers ;
- alertes CodeQL et défauts Sonar ;
- échecs répétés d'authentification, accès 401/403 inattendus, activité anormale sur les API ;
- alertes Prometheus, logs des pods et journaux Keycloak ;
- signalement d'un membre de l'équipe ou d'un utilisateur de démonstration.

## 2. Qualification et gravité

| Niveau | Exemples | Délai de réaction visé |
|---|---|---|
| Critique | clé privée/secret privilégié exposé, compromission d'un compte admin, fuite importante de données | immédiat |
| Élevé | CVE exploitable sur un service exposé, contournement de rôle, accès inter-comptes | le jour même |
| Modéré | configuration faible, exposition limitée ou déni de service partiel | sous 3 jours ouvrés |
| Faible | défaut sans voie d'exploitation identifiée | planifié dans le sprint |

Ces délais sont des objectifs internes du POC, pas un engagement contractuel.

Documenter : heure UTC, personne ayant signalé, composant, environnement, actifs concernés, symptômes, impact potentiel, preuves et premières mesures.

## 3. Confinement

- **Secret exposé :** révoquer/renouveler la clé chez son émetteur ; invalider les sessions ou tokens associés lorsque possible ; mettre à jour le Secret / GitHub Actions Secret. Supprimer la valeur du code ne neutralise pas une clé déjà compromise.
- **Compte suspect :** désactiver ou verrouiller le compte Keycloak, invalider ses sessions et réinitialiser ses identifiants.
- **API abusée :** réduire temporairement les limites, bloquer la source au niveau réseau ou arrêter le composant touché si cela réduit le risque.
- **Image vulnérable :** suspendre sa publication et son déploiement jusqu'à mise à jour et re-scan.
- **Fuite de données :** limiter l'accès, préserver les éléments de preuve, identifier les données et personnes concernées.

Ne pas supprimer les journaux ou modifier l'environnement avant d'avoir préservé les éléments nécessaires à l'analyse, sauf action urgente indispensable pour protéger les personnes ou les systèmes.

## 4. Éradication et reprise

1. Identifier la cause racine et le périmètre.
2. Corriger le code, la configuration ou le secret.
3. Ajouter un test de non-régression.
4. Rejouer les scans et vérifier le retour à un état sain.
5. Restaurer les services / données depuis une sauvegarde vérifiée si nécessaire.
6. Contrôler les routes, les rôles, les logs et la disponibilité après reprise.

## 5. Communication et suivi

Le responsable de l'incident informe l'équipe projet et le responsable sécurité. Une suspicion de violation de données personnelles doit être escaladée immédiatement afin d'évaluer les obligations de notification applicables ; aucune notification réglementaire ne doit être décidée sur la seule base d'une hypothèse non vérifiée.

Chaque incident fait l'objet d'un compte rendu : chronologie, périmètre, impact, décision, action corrective, tests, responsable, date de clôture et enseignements.

## 6. Exercice de simulation conseillé

Scénario : un faux secret de test est détecté par Gitleaks dans une branche temporaire. L'équipe doit :
- bloquer la PR ;
- identifier le type de secret et son éventuelle validité ;
- simuler sa révocation/rotation ;
- supprimer la valeur de l'historique si nécessaire ;
- vérifier le scan Gitleaks à nouveau ;
- consigner la chronologie et les preuves.

Utiliser exclusivement des secrets factices lors de cet exercice.
