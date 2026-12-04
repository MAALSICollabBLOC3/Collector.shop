-- Catalogue : catégories d'objets de collection et articles mis en vente.

-- Catégories : liste fermée, gérée par l'équipe (codes identiques aux centres
-- d'intérêt des clients).
CREATE TABLE categorie (
    code    VARCHAR(50)  PRIMARY KEY CHECK (code ~ '^[a-z0-9-]{2,50}$'),
    libelle VARCHAR(100) NOT NULL,
    ordre   INTEGER      NOT NULL
);

INSERT INTO categorie (code, libelle, ordre) VALUES
    ('baskets',                'Baskets en édition limitée', 1),
    ('figurines',              'Figurines',                  2),
    ('star-wars',              'Star Wars',                  3),
    ('posters',                'Posters dédicacés',          4),
    ('vinyles',                'Vinyles',                    5),
    ('cassettes-video',        'Cassettes vidéo',            6),
    ('jeux-video',             'Jeux vidéo rétro',           7),
    ('bandes-dessinees',       'Bandes dessinées',           8),
    ('cartes-a-collectionner', 'Cartes à collectionner',     9),
    ('lego',                   'LEGO',                      10);

-- Articles. Le vendeur est identifié par son identifiant Keycloak (sub du JWT) :
-- pas de clé étrangère vers le service clients (une base par service).
CREATE TABLE article (
    id             UUID          PRIMARY KEY,
    vendeur_id     UUID          NOT NULL,
    titre          VARCHAR(100)  NOT NULL,
    description    VARCHAR(2000) NOT NULL,
    -- Prix en centimes : jamais de nombre à virgule pour de l'argent
    prix_centimes  INTEGER       NOT NULL CHECK (prix_centimes BETWEEN 1 AND 10000000),
    categorie_code VARCHAR(50)   NOT NULL REFERENCES categorie (code),
    etat           VARCHAR(20)   NOT NULL CHECK (etat IN ('NEUF', 'TRES_BON', 'BON', 'CORRECT')),
    statut         VARCHAR(20)   NOT NULL DEFAULT 'EN_VENTE' CHECK (statut IN ('EN_VENTE', 'RETIRE')),
    cree_le        TIMESTAMPTZ   NOT NULL,
    modifie_le     TIMESTAMPTZ   NOT NULL
);

-- Liste publique : articles en vente, par catégorie, du plus récent au plus ancien
CREATE INDEX idx_article_liste ON article (statut, categorie_code, cree_le DESC);
-- « Mes articles » d'un vendeur
CREATE INDEX idx_article_vendeur ON article (vendeur_id);
