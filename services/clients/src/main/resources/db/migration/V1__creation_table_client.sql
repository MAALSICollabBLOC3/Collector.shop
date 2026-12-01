-- Profil métier d'un client. L'identité (email, mot de passe, rôles) reste dans Keycloak.
CREATE TABLE client (
    id               UUID         PRIMARY KEY,                -- = "sub" du JWT Keycloak
    pseudo           VARCHAR(30)  NOT NULL,                   -- seul nom affiché publiquement
    prenom           VARCHAR(100),
    nom              VARCHAR(100),
    langue           VARCHAR(5)   NOT NULL DEFAULT 'fr',
    statut           VARCHAR(20)  NOT NULL DEFAULT 'ACTIF',
    date_inscription TIMESTAMPTZ  NOT NULL DEFAULT now(),
    date_mise_a_jour TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT ck_client_statut CHECK (statut IN ('ACTIF', 'SUSPENDU')),
    CONSTRAINT ck_client_langue CHECK (langue IN ('fr', 'en'))
);

-- Pseudo unique sans tenir compte de la casse ("Bob" et "bob" ne peuvent coexister)
CREATE UNIQUE INDEX ux_client_pseudo ON client (lower(pseudo));

-- Centres d'intérêt (codes de catégories, gérées plus tard par le service catalogue)
CREATE TABLE client_interet (
    client_id UUID        NOT NULL REFERENCES client (id) ON DELETE CASCADE,
    interet   VARCHAR(50) NOT NULL,
    PRIMARY KEY (client_id, interet)
);
