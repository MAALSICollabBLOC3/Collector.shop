-- Conversations acheteur-vendeur : les participants sont des IDs Keycloak,
-- l'article et le vendeur sont résolus côté serveur auprès du Catalogue.
CREATE TABLE chat_conversation (
    id UUID PRIMARY KEY,
    article_id UUID NOT NULL,
    article_title VARCHAR(100) NOT NULL,
    buyer_id UUID NOT NULL,
    seller_id UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    last_activity_at TIMESTAMPTZ NOT NULL,
    buyer_last_read_at TIMESTAMPTZ,
    seller_last_read_at TIMESTAMPTZ,
    CONSTRAINT ck_chat_distinct_participants CHECK (buyer_id <> seller_id),
    CONSTRAINT uk_chat_article_buyer UNIQUE (article_id, buyer_id)
);

CREATE INDEX idx_chat_conversation_buyer_activity ON chat_conversation (buyer_id, last_activity_at DESC);
CREATE INDEX idx_chat_conversation_seller_activity ON chat_conversation (seller_id, last_activity_at DESC);

CREATE TABLE chat_message (
    id UUID PRIMARY KEY,
    conversation_id UUID NOT NULL REFERENCES chat_conversation(id) ON DELETE CASCADE,
    sender_id UUID NOT NULL,
    content VARCHAR(2000) NOT NULL,
    sent_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX idx_chat_message_history ON chat_message (conversation_id, sent_at DESC);

-- Journal de modération minimal : ne jamais persister le message refusé ni les coordonnées détectées.
CREATE TABLE chat_moderation_event (
    id UUID PRIMARY KEY,
    conversation_id UUID NOT NULL REFERENCES chat_conversation(id) ON DELETE CASCADE,
    sender_id UUID NOT NULL,
    detected_type VARCHAR(20) NOT NULL CHECK (detected_type IN ('EMAIL', 'PHONE')),
    content_length INTEGER NOT NULL CHECK (content_length BETWEEN 1 AND 2000),
    created_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX idx_chat_moderation_conversation_date ON chat_moderation_event (conversation_id, created_at DESC);
