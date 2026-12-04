-- Projection locale des pseudos des vendeurs : copie tenue à jour par les événements
-- ProfilMisAJour du service clients (topic Kafka « clients.profils »).
-- Le service clients reste la seule source de vérité ; le catalogue n'a pas accès à sa base.
-- Pas de clé étrangère depuis article : un vendeur peut publier un article avant que
-- son événement soit arrivé (le pseudo s'affichera dès sa réception).
CREATE TABLE vendeur (
    id            UUID        PRIMARY KEY,   -- = vendeur_id des articles (sub Keycloak)
    pseudo        VARCHAR(30) NOT NULL,
    mis_a_jour_le TIMESTAMPTZ NOT NULL       -- date de l'événement : un plus ancien est ignoré
);
