# ADR 005 — Kafka pour les événements entre microservices

- **Statut :** accepté (premier flux)
- **Date :** 2026-12-08
- **Contexte :** chaque service a sa propre base (ADR 002). Le catalogue doit afficher le pseudo du vendeur, qui appartient au service clients. Un appel REST du catalogue vers clients à chaque affichage couplerait les deux services : catalogue indisponible si clients l'est, latence ajoutée à chaque liste d'articles.
- **Décision :** les services échangent des événements métier via Kafka (mode KRaft, un broker en local). Premier flux : clients publie sur `clients.pseudo.v1` un événement `{clientId, pseudo, modifieLe}` à la création d'un profil et à chaque changement de pseudo. Le catalogue le consomme, garde une copie locale (table `vendeur`) et recopie le pseudo sur les articles (`article.vendeur_pseudo`).
- **Règles retenues :**
  - Le service propriétaire de la donnée crée son topic (`NewTopic`) ; l'auto-création est désactivée sur le broker.
  - Clé du message = identifiant de l'entité : ordre garanti par client.
  - Topic compacté : Kafka garde le dernier pseudo de chaque client, un nouveau consommateur reconstruit sa copie en relisant le topic depuis le début.
  - Consommateur idempotent : un événement rejoué ou plus ancien que la version connue (`modifieLe`) est ignoré.
  - Contrat minimal : uniquement des données déjà publiques (identifiant Keycloak, pseudo), jamais l'email, le nom ou le prénom.
  - Publication après validation de la transaction (`@TransactionalEventListener`) : un pseudo annulé n'est jamais publié.
- **Conséquences :**
  - Cohérence à terme : un article créé avant la réception du pseudo s'affiche sans pseudo, puis le reçoit automatiquement.
  - Limite de ce premier jet : si Kafka est indisponible au moment de la publication, l'événement est perdu (journalisé) jusqu'au prochain changement de pseudo. Évolution prévue : *transactional outbox*.
  - Sur Kubernetes : un broker unique (`k8s/app/kafka.yaml`), joignable seulement par Clients et Catalogue (NetworkPolicies). Trafic PLAINTEXT dans le cluster : TLS et ACL par service restent à prévoir.
- **Fichiers correspondants :** `docker/docker-compose.yml`, `services/clients/.../evenement/`, `services/catalogue/.../evenement/`, `services/catalogue/src/main/resources/db/migration/V2__pseudo_vendeur.sql`.
