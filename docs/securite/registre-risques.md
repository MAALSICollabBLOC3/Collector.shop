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

| ID | Actif | Menace | Vulnérabilité / faiblesse | Impact | P initiale | I initial | Criticité initiale | Mesure de traitement | P résiduelle | I résiduel | Criticité résiduelle |
|---|---|---|---|---|---:|---:|---:|---|---:|---:|---|
| R-01 | Comptes et profils clients | Vol de compte ou réutilisation d'un jeton | Session compromise, token volé ou politique de session trop permissive | Accès non autorisé aux profils | 3 | 4 | 12 — Critique | Keycloak OIDC, validation JWT dans Clients, rôle ACHETEUR, routes /me, tests 401/403 ; ajouter MFA, politique de session et révocation adaptée avant production | 2 | 3 | 6 — Modéré |
| R-02 | Articles et données vendeurs | Un vendeur tente d'altérer l'article d'un autre | IDOR/BOLA si le contrôle de propriété est absent ou contournable | Altération frauduleuse du catalogue | 3 | 4 | 12 — Critique | Rôle VENDEUR et vérification de propriété côté Catalogue ; test d'accès croisé | 1 | 4 | 4 — Modéré |
| R-03 | Données personnelles | Exposition de données via API, logs, exports ou ciblage publicitaire | Sur-collecte, filtrage insuffisant, journaux trop détaillés ou consentement absent | Atteinte à la vie privée et conformité | 3 | 4 | 12 — Critique | Contrôles de réponse, minimisation du use case publicitaire, consentement réversible, revue des journaux ; formaliser durées de conservation et droits RGPD | 2 | 4 | 8 — Élevé |
| R-04 | Secrets / clés / tokens | Un attaquant réutilise un secret divulgué | Valeur secrète commise, logguée ou déposée dans un artefact | Prise de contrôle de services | 3 | 4 | 12 — Critique | Fichiers .env ignorés, GitHub Actions Secrets, Secrets Kubernetes et Gitleaks sur tout l'historique ; révoquer tout secret suspect | 1 | 4 | 4 — Modéré |
| R-05 | API publique | Abus de débit, payload trop volumineux ou scan de routes | Limitation absente, route trop permissive ou validation insuffisante des paramètres | Déni de service ou dégradation | 3 | 3 | 9 — Élevé | Rate limit et buffering Traefik, chemins explicites, Services ClusterIP, validation des entrées ; tester les seuils en runtime | 2 | 3 | 6 — Modéré |
| R-06 | Communications | Interception ou altération de trafic sur le point d'entrée | HTTP non redirigé ou certificat non approuvé / mal renouvelé | Vol de session ou modification de requêtes | 2 | 4 | 8 — Élevé | HTTPS Traefik et certificats cert-manager ; CA locale auto-signée à approuver manuellement. Vérifier TLS réel avec le smoke test | 1 | 4 | 4 — Modéré |
| R-07 | Images et dépendances | Exploitation d'une CVE connue dans une librairie ou image de base | Composant vulnérable présent et non mis à jour | Exécution de code, fuite ou indisponibilité | 3 | 4 | 12 — Critique | Trivy dépendances et images, CodeQL, Sonar, mises à jour régulières ; qualifier toute alerte et conserver le rapport | 2 | 3 | 6 — Modéré |
| R-08 | Données PostgreSQL | Accès réseau non autorisé à la base | Port DB exposé ou règles réseau trop larges | Fuite ou altération des données | 2 | 4 | 8 — Élevé | Service interne, NetworkPolicy n'autorisant que Clients/Catalogue/Keycloak ; vérifier les règles et les sauvegardes | 1 | 4 | 4 — Modéré |
| R-09 | Pods Kubernetes | Compromission d'un processus et mouvement latéral ou exfiltration | Conteneur privilégié, root, capabilities excessives ou flux sortants trop permissifs | Prise de contrôle de workloads voisins ou exfiltration | 2 | 4 | 8 — Élevé | non-root, UID fixe, readOnlyRootFilesystem, seccomp RuntimeDefault, capabilities supprimées ; egress refusé par défaut dans collector et Traefik limité aux backends/DNS ; namespaces cert-manager et monitoring hors périmètre de cette policy | 2 | 3 | 6 — Modéré |
| R-11 | Conversations et messages privés | Un participant divulgue ses coordonnées ou un tiers lit/écrit dans une conversation | Contrôle d'accès insuffisant, coordonnées dans un message, ID vendeur fourni par le client ou journalisation du contenu bloqué | Fuite de données personnelles et contournement de la plateforme | 3 | 4 | 12 — Critique | JWT obligatoire, création par ACHETEUR, participants figés depuis Catalogue, contrôle participant sur lecture/écriture, normalisation email/téléphone, blocage 422, contenu refusé non persisté et trace de modération sans contenu ; tests unitaires et Testcontainers | 2 | 3 | 6 — Modéré |
| R-10 | Paiement (futur) | Falsification de transaction, rejeu ou vol de données de carte | Intégration future sans validation serveur-à-serveur, idempotence ou tokenisation | Perte financière et obligations réglementaires | 2 | 4 | 8 — Élevé | Aucun traitement de paiement réel n'est déployé dans ce POC. Avant intégration : prestataire adapté, tokenisation, vérification serveur-à-serveur, idempotence, journal d'audit et revue conformité | Non évaluée | — | À traiter avant mise en service |

## Plan d'action

| Priorité | Action | Preuve attendue |
|---|---|---|
| P1 | Exécuter le smoke test TLS / auth / CORS sur Minikube avec Calico | Rapport daté, SHA et sorties de commandes |
| P1 | Qualifier les alertes Trivy, CodeQL, Sonar et corriger celles exploitables | Ticket, PR de correction et re-scan |
| P1 | Vérifier les secrets et révoquer immédiatement toute valeur exposée | Rapport Gitleaks et preuve de rotation |
| P2 | Appliquer les policies egress minimales par workload et valider sur Minikube/Calico | matrice docs/securite/flux-egress.md, assertions statiques et scripts/smoke-test-k8s-egress.sh ; exécution runtime encore à archiver |
| P2 | Formaliser les durées de conservation, purge et demandes RGPD | registre de traitement et tests de purge |
| P2 | Élargir le corpus de tests PII aux variantes d'obfuscation rencontrées et vérifier les faux positifs | jeux de tests anonymes, rapport des cas détectés/non détectés et revue de modération |
| P2 | Mettre en place une stratégie de sauvegarde/restauration PostgreSQL | preuve de restauration |
| P3 | Définir les exigences avant ajout d'un prestataire de paiement | dossier de sécurité / architecture |

**État de validation :** les tests applicatifs et la CI peuvent démontrer les contrôles automatisés. Ils ne prouvent pas à eux seuls le comportement d'un cluster Minikube réel, ni l'acceptation de la CA par un navigateur. Ces vérifications doivent être exécutées manuellement et archivées avant de déclarer les critères runtime terminés.
