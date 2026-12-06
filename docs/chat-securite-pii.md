# Chat acheteur-vendeur — sécurité et protection des échanges

## Périmètre

Le service Chat fournit des conversations rattachées à un article entre un acheteur et le vendeur réel de cet article. Le navigateur ne choisit jamais l'identifiant du vendeur.

## Authentification et autorisation

- Toutes les routes /chat/** exigent un JWT Keycloak valide. Le service utilise le claim sub comme identifiant utilisateur UUID et convertit realm_access.roles en autorités Spring.
- Seul un utilisateur portant le rôle ACHETEUR peut créer une conversation.
- Le serveur demande au Catalogue l'article actif, son titre et l'identifiant du vendeur via GET /internal/chat/articles/{id}/participants.
- Catalogue n'accepte cet appel interne qu'avec X-Chat-Internal-Token (au moins 32 caractères, comparé en temps constant). Ce secret est conservé dans les secrets locaux/CI/Kubernetes, jamais dans le frontend.
- Les mutations Chat sont protégées par double-submit CSRF : cookie XSRF-TOKEN HttpOnly et SameSite=Lax, en-tête X-XSRF-TOKEN. Le token est remis au SPA via GET /chat/csrf en JSON ; Angular le garde en mémoire et ne lit jamais le cookie.
- Le point interne /internal/chat/** n'est pas publié par les routes Traefik ni par la Gateway. La NetworkPolicy n'autorise le pod Chat à appeler Catalogue et Keycloak que sur les ports nécessaires.
- Chaque lecture d'historique et chaque envoi est filtré par conversationId ET par buyerId ou sellerId. Une conversation absente et une conversation appartenant à un tiers renvoient toutes deux 404 pour ne pas révéler leur existence.
- Un utilisateur ne peut pas ouvrir une conversation avec son propre article. La paire article/acheteur est unique.

## API

| Méthode | Route | Règle |
|---|---|---|
| POST | /api/chat/conversations | JWT + rôle ACHETEUR ; corps limité à articleId |
| GET | /api/chat/conversations | JWT ; ne liste que les conversations du sujet |
| GET | /api/chat/conversations/{id}/messages | JWT + participant ; historique paginé |
| POST | /api/chat/conversations/{id}/messages | JWT + participant ; texte de 1 à 2 000 caractères |
| GET | /api/chat/unread-count | JWT ; compteur des messages reçus non lus |

Les réponses sont marquées Cache-Control: no-store. Le service n'expose pas sellerId dans la réponse destinée au navigateur.

## Filtrage des coordonnées personnelles

Avant toute persistance, le filtre normalise le texte et recherche :
- les adresses e-mail classiques ;
- des formes courantes comme [at], (at), arobase, [dot], (dot), point ;
- les numéros téléphoniques avec préfixes internationaux et séparateurs usuels ;
- des séquences de chiffres exprimées en mots français, lorsqu'elles correspondent aux motifs reconnus.

Un message détecté est refusé avec HTTP 422 et un avertissement destiné à l'utilisateur. Il n'est jamais inséré dans chat_message. Une ligne de modération conserve uniquement l'identifiant de conversation, l'auteur, le type détecté (EMAIL/PHONE), la longueur du contenu et la date ; le contenu et l'extrait personnel ne sont ni journalisés ni conservés.

Le filtre est basé sur des motifs déterministes, pas sur un moteur DLP ou une compréhension sémantique. Il réduit les contournements courants mais ne garantit pas la détection de toutes les transformations possibles (images, pièces jointes, vocabulaire codé, translittérations inédites). Le service ne permet pas l'envoi de pièces jointes dans ce périmètre.

## Historique, non-lus et notifications

L'interface affiche les conversations de l'utilisateur, l'historique et un compteur de non-lus. L'historique actif est rafraîchi périodiquement et le compteur de conversations est actualisé en arrière-plan. Il s'agit de notifications dans l'application ; aucun push navigateur/SMS/e-mail n'est implémenté dans cette version.

## Base de données et déploiement

Chat possède un rôle et une base PostgreSQL dédiés. chat-db-bootstrap est un Job idempotent : il attend PostgreSQL, crée le rôle/base s'ils n'existent pas et actualise le mot de passe à partir du secret. Il ne supprime pas le StatefulSet ni le volume PostgreSQL. Dans Docker Compose, un service de bootstrap équivalent s'exécute avant Chat.

L'image Chat fonctionne avec un utilisateur non-root (UID/GID 10001), un filesystem racine en lecture seule, seccompProfile RuntimeDefault, aucune capability Linux et un volume temporaire explicite.

## Tests associés

- PiiDetectorTest : e-mails normaux/obfusqués, numéros nationaux/internationaux, chiffres exprimés en mots et messages sans coordonnées.
- ChatApiTest avec PostgreSQL Testcontainers : 401 sans JWT, rôle acheteur obligatoire, accès limité aux participants, compteur non-lu, historique, blocage 422 et absence de persistance du message refusé.
- CatalogueApiTest : jeton interne manquant/incorrect → 401, jeton valide → identité vendeur ; DTO public sans vendeurId.
- scripts/smoke-test.sh : parcours Docker Compose acheteur/vendeur, message normal, non-lu, tentative PII et historique.
- scripts/test-k8s-security.sh : manifests, NetworkPolicies, secrets et conteneur durci.
- scripts/smoke-test-k8s-egress.sh et scripts/smoke-test-k8s.sh : validation runtime à exécuter sur Minikube/Calico après déploiement.

## Points restant à valider avant clôture

Les tests unitaires et d'intégration doivent passer dans la CI de la PR. Le parcours Docker Compose et les smoke tests sur cluster Minikube ne sont pas déclarés exécutés tant qu'un résultat de run réel n'est pas disponible. La détection PII doit rester suivie dans le cadre de la modération et de l'amélioration du corpus de tests.
