# Politique de sécurité — Collector.shop

**Périmètre :** POC Collector.shop, dépôt GitHub, pipeline CI, Docker Compose et déploiement local Minikube.  
**Responsabilité :** équipe projet ; la personne en charge de la sécurité coordonne les contrôles, le suivi des risques et la qualification des vulnérabilités.

## 1. Principes

1. **Moindre privilège :** chaque composant et compte ne reçoit que les droits nécessaires.
2. **Défense en profondeur :** authentification au niveau des services, segmentation réseau Kubernetes, TLS à l'entrée, contrôles CI et scan des images.
3. **Refus par défaut :** les routes applicatives non explicitement autorisées sont refusées par Spring Security.
4. **Minimisation des données :** ne pas transmettre ou journaliser de données personnelles lorsqu'elles ne sont pas nécessaires.
5. **Secrets hors du code :** mots de passe, clés et jetons sont fournis par variables d'environnement, fichiers locaux ignorés par Git, Secrets Kubernetes ou secrets GitHub Actions.
6. **Traçabilité :** chaque modification de sécurité doit être associée à une issue, une PR, un résultat de test et, lorsqu'il s'agit d'un scan, à un rapport daté.

## 2. Identités, authentification et autorisation

Keycloak est le fournisseur OIDC. Les services Clients et Catalogue valident chacun les JWT (signature, issuer et clés publiques JWKS) et traduisent les rôles Keycloak en autorités Spring.

| Ressource | Autorisation attendue |
|---|---|
| Profil `/clients/me/**` | rôle `ACHETEUR` |
| Consultation du catalogue | publique, selon les routes explicitement configurées |
| Gestion des articles du vendeur | rôle `VENDEUR` |
| Modification / retrait d'un article | rôle `VENDEUR` et contrôle de propriété de l'article |
| Route inconnue/non déclarée | refusée |

Kubernetes utilise Traefik comme reverse proxy et point d'entrée API. Il ne se substitue pas à la validation JWT métier : chaque service conserve ses propres règles d'autorisation. Dans Docker Compose, Spring Cloud Gateway réalise un contrôle supplémentaire avant le routage.

Les tokens sont transmis dans l'en-tête `Authorization: Bearer`. Les endpoints métier ne doivent pas utiliser d'authentification par cookie de session, sauf réévaluation explicite de la protection CSRF.

## 3. Transport et exposition réseau

- En local Kubernetes, Traefik force la redirection HTTP vers HTTPS et utilise un certificat TLS émis par cert-manager à partir d'une CA de démonstration.
- La CA locale doit être approuvée manuellement sur les postes de démonstration. Elle n'est pas une PKI publique et ne constitue pas une configuration de production.
- Le dashboard Traefik, les endpoints Actuator et l'administration Keycloak ne doivent pas être exposés publiquement.
- Les API Kubernetes sont publiées par Traefik sur des chemins dédiés ; les Services restent de type ClusterIP.
- Les middlewares appliquent HSTS, protection MIME, anti-framing, Referrer-Policy, CSP, CORS limité à l'origine du frontend, limitation de débit et taille maximale des requêtes.
- Calico applique les NetworkPolicies d'entrée. **L'egress des pods n'est pas encore restreint** et fait l'objet d'un risque suivi.

## 4. Données personnelles et journaux

- Ne jamais inclure de mot de passe, secret, token JWT, clé privée ou contenu intégral de requête sensible dans les logs.
- Éviter les adresses email, coordonnées, identifiants de session et données de paiement dans les événements de diagnostic.
- Masquer ou exclure les champs personnels dans les réponses et exports qui n'en ont pas besoin.
- Conserver les données de test fictives distinctes des données réelles.
- Toute collecte ou partage de données personnelles doit avoir une finalité, une base légale, une durée de conservation et un contrôle d'accès documentés.

## 5. Secrets et configuration

- `docker/.env` est local et ne doit jamais être commité ; utiliser `docker/.env.example` avec des valeurs factices.
- En Kubernetes, injecter les secrets par Secret référencé dans les workloads ; ne pas déposer de valeur secrète dans les fichiers YAML ou Helm values.
- Dans GitHub, utiliser Actions Secrets pour les jetons de publication et d'analyse.
- Gitleaks scanne l'historique Git complet. En cas de fuite, supprimer la valeur du dépôt ne suffit pas : révoquer ou renouveler immédiatement le secret auprès de son fournisseur.
- La valeur d'un secret ne doit jamais apparaître dans les logs du pipeline ou les artefacts.

Les Secrets Kubernetes sont encodés en base64 dans l'API Kubernetes ; cet encodage n'est pas un chiffrement. Un cluster de production doit ajouter le chiffrement au repos, un contrôle RBAC strict et, idéalement, un gestionnaire de secrets dédié.

## 6. Durcissement des conteneurs

Les workloads Kubernetes doivent utiliser des utilisateurs non-root, un système de fichiers racine en lecture seule lorsque compatible, un profil seccomp RuntimeDefault, aucune élévation de privilèges, aucune capability Linux non nécessaire, des probes et des limites de ressources. Les volumes temporaires inscriptibles doivent être explicitement montés.

Les images doivent être construites depuis des images de base maintenues et scannées avant publication/déploiement.

## 7. Contrôles DevSecOps

| Étape | Contrôle obligatoire |
|---|---|
| Développement | validations, tests unitaires et revue des changements sensibles |
| Pull request | tests clients/catalogue/gateway/frontend |
| Pull request | Gitleaks, Trivy dépendances, CodeQL et Sonar Quality Gate |
| Pull request | Helm lint/template, Kustomize et tests statiques de sécurité Kubernetes |
| Construction d'images | scan Trivy des images |
| E2E | exécution du smoke test Docker Compose |
| Déploiement Minikube | TLS, routes, CORS, auth, NetworkPolicies et endpoints non exposés |
| Exploitation du POC | revue des vulnérabilités, mise à jour des dépendances et procédure d'incident |

Les scans doivent être répétés périodiquement même sans modification du dépôt, car les bases CVE évoluent. Les rapports et leur contexte (SHA, date, version des outils) doivent être conservés.

## 8. Gestion des vulnérabilités

Une alerte suit le cycle : **détection → qualification → priorisation → correction → test de non-régression → re-scan → clôture documentée**.

La criticité est évaluée en tenant compte de la sévérité technique, de l'exploitabilité, de l'exposition du composant, de la présence de données personnelles et de la disponibilité d'un correctif. Une vulnérabilité exploitable sur un service exposé est traitée avant un défaut de faible impact en environnement isolé.

## 9. Limites connues du POC

- Le déploiement réel Minikube, la confiance de la CA sur un poste, les flux inter-pods Calico et les réponses HTTP(S) doivent être prouvés par le smoke test local ; leur réussite ne peut pas être déduite d'un simple rendu YAML.
- Le filtrage réseau actuel porte sur l'entrée ; l'egress reste ouvert.
- Les Secrets Kubernetes natifs ne remplacent pas un coffre-fort chiffré et audité.
- La CA auto-signée est réservée à la démonstration.
- Aucun service de paiement réel n'est actuellement déployé ; le paiement reste un risque de conception à traiter avant intégration.
