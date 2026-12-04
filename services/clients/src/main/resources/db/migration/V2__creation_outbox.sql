-- Outbox : événements à publier sur Kafka. Ils sont écrits dans la MÊME transaction
-- que la modification métier (pseudo), puis envoyés par PublicateurEvenements.
-- Ainsi aucun événement n'est perdu, même si Kafka est arrêté au moment de la modification.
CREATE TABLE evenement_sortant (
    id         UUID         PRIMARY KEY,
    topic      VARCHAR(100) NOT NULL,
    cle        VARCHAR(100) NOT NULL,                 -- clé Kafka (ordre garanti par clé)
    contenu    TEXT         NOT NULL,                 -- événement au format JSON
    cree_le    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    envoye_le  TIMESTAMPTZ,                           -- NULL tant qu'il n'est pas publié
    tentatives INTEGER      NOT NULL DEFAULT 0
);

-- Recherche rapide des événements en attente, du plus ancien au plus récent
CREATE INDEX ix_evenement_sortant_en_attente ON evenement_sortant (cree_le) WHERE envoye_le IS NULL;
