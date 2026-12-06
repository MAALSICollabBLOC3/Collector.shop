# Registre des risques — Collector.shop

Ce registre décrit les risques connus du POC. Il est révisé à chaque changement d'architecture, nouvelle alerte de scan ou incident.

## Méthode de cotation

La probabilité (P) et l'impact (I) sont évalués de 1 à 4. Le score est calculé par **P × I**.

| Score | Niveau |
|---:|---|
| 1–3 | Faible |
| 4–7 | Modéré |
| 8–11 | Élevé |
| 12–16 | Critique |

Les cotes résiduelles sont des estimations après les contrôles décrits ; elles ne sont pas des mesures statistiques. Le niveau d'impact peut rester élevé même lorsque les contrôles réduisent la probabilité.

## Registre

| ID | Actif | Menace / vulnérabilité | Impact | P initiale | I initial | Score initial | Contrôles / traitement | P résiduelle | I résiduel | Score résiduel |
|---|---|---|---|---:|---:|---:|---|---:|---:|---:|
| R-01 | Comptes et profils clients | Vol de compte, réutilisation de token, mauvaise attribution d'identité | Accès non autorisé aux profils | 3 | 4 | 12 Critique | Keycloak OIDC, validation JWT dans Clients, rôle ACHETEUR, routes /me, tests 401/403 ; ajouter MFA/politique de session et révocation adaptée avant production | 2 | 3 | 6 Modéré |
| R-02 | Articles et données vendeurs | IDOR/BOLA : un vendeur modifie l'article d'un autre | Altération frauduleuse du catalogue | 3 | 4 | 12 Critique | Rôle VENDEUR et vérification de propriété côté Catalogue ; test d'accès croisé | 1 | 4 | 4 Modéré |
| R-03 | Données personnelles | Exposition via API, logs, exports ou ciblage publicitaire | Atteinte à la vie privée et conformité | 3 | 4 | 12 Critique | Contrôles de réponse, minimisation du use case publicitaire, consentement réversible, revue des journaux ; formaliser durées de conservation et droits RGPD | 2 | 4 | 8 Élevé |
| R-04 | Secrets / clés / tokens | Secret commité, divulgué dans un log ou un artefact | Prise de contrôle de services | 3 | 4 | 12 Critique | Fichiers .env ignorés, GitHub Actions Secrets, Secrets Kubernetes et Gitleaks sur tout l'historique ; révoquer tout secret suspect | 1 | 4 | 4 Modéré |
| R-05 | API publique | Abus de débit, payload trop volumineux, scan de routes | Déni de service ou dégradation | 3 | 3 | 9 Élevé | Rate limit et buffering Traefik, chemins explicites, Services ClusterIP ; tester les seuils en runtime | 2 | 3 | 6 Modéré |
| R-06 | Communications | Interception ou altération de trafic sur le point d'entrée | Vol de session ou modification de requêtes | 2 | 4 | 8 Élevé | HTTPS Traefik et certificats cert-manager ; CA locale auto-signée à approuver manuellement. Vérifier TLS réel avec le smoke test | 1 | 4 | 4 Modéré |
| R-07 | Images et dépendances | CVE connue dans une librairie ou image de base | Exécution de code, fuite ou indisponibilité | 3 | 4 | 12 Critique | Trivy dépendances et images, CodeQL, Sonar, mises à jour régulières ; qualifier toute alerte et conserver le rapport | 2 | 3 | 6 Modéré |
| R-08 | Données PostgreSQL | Accès réseau non autorisé ou exposition du port DB | Fuite ou altération des données | 2 | 4 | 8 Élevé | Service interne, NetworkPolicy n'autorisant que Clients/Catalogue/Keycloak ; vérifier les règles et les sauvegardes | 1 | 4 | 4 Modéré |
| R-09 | Pods Kubernetes | Compromission d'un processus ou élévation de privilèges | Mouvement latéral dans le cluster | 2 | 4 | 8 Élevé | non-root, UID fixe, readOnlyRootFilesystem, seccomp RuntimeDefault, capabilities supprimées, Calico ingress policies ; l'egress n'est pas restreint | 2 | 3 | 6 Modéré |
| R-10 | Paiement (futur) | Falsification de transaction, rejeu, vol de données de carte | Perte financière et obligations réglementaires | 2 | 4 | 8 Élevé | Aucun traitement de paiement réel n'est déployé dans ce POC. Avant intégration : prestataire adapté, tokenisation, vérification serveur-à-serveur, idempotence, journal d'audit et revue conformité | Non évaluée | — | À traiter avant mise en service |

## Plan d'action

| Priorité | Action | Preuve attendue |
|---|---|---|
| P1 | Exécuter le smoke test TLS / auth / CORS sur Minikube avec Calico | Rapport daté, SHA et sorties de commandes |
| P1 | Qualifier les alertes Trivy, CodeQL, Sonar et corriger celles exploitables | Ticket, PR de correction et re-scan |
| P1 | Vérifier les secrets et révoquer immédiatement toute valeur exposée | Rapport Gitleaks et preuve de rotation |
| P2 | Concevoir une politique egress Calico par service | matrice de flux, tests DNS/JWKS/DB et PR |
| P2 | Formaliser les durées de conservation, purge et demandes RGPD | registre de traitement et tests de purge |
| P2 | Mettre en place une stratégie de sauvegarde/restauration PostgreSQL | preuve de restauration |
| P3 | Définir les exigences avant ajout d'un prestataire de paiement | dossier de sécurité / architecture |

**État de validation :** les tests applicatifs et la CI peuvent démontrer les contrôles automatisés. Ils ne prouvent pas à eux seuls le comportement d'un cluster Minikube réel, ni l'acceptation de la CA par un navigateur. Ces vérifications doivent être exécutées manuellement et archivées avant de déclarer les critères runtime terminés.
