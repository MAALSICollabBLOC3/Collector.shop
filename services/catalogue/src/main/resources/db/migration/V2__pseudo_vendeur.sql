-- Pseudo des vendeurs, recopié depuis le service clients via Kafka (topic clients.pseudo.v1).
-- Une base par service : le catalogue garde sa propre copie au lieu d'appeler le service clients.
CREATE TABLE vendeur (
    id          UUID         PRIMARY KEY,   -- identifiant Keycloak (sub du JWT), comme article.vendeur_id
    pseudo      VARCHAR(30)  NOT NULL,
    modifie_le  TIMESTAMPTZ  NOT NULL       -- date de l'événement : ignore un événement plus ancien arrivé en retard
);

-- Pseudo affiché sur l'article. NULL tant que le catalogue n'a pas reçu le pseudo du vendeur.
ALTER TABLE article ADD COLUMN vendeur_pseudo VARCHAR(30);
