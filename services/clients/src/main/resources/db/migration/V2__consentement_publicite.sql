-- Le ciblage publicitaire est désactivé par défaut pour tous les profils existants.
ALTER TABLE client
    ADD COLUMN consentement_publicite BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN date_consentement_publicite TIMESTAMPTZ;

ALTER TABLE client
    ADD CONSTRAINT ck_client_consentement_publicite_date
    CHECK (
        (consentement_publicite = FALSE AND date_consentement_publicite IS NULL)
        OR (consentement_publicite = TRUE AND date_consentement_publicite IS NOT NULL)
    );
