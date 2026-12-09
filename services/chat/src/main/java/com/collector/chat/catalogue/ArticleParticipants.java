package com.collector.chat.catalogue;

import java.util.UUID;

/** Données internes renvoyées par Catalogue, jamais exposées dans l'API publique du catalogue. */
public record ArticleParticipants(UUID articleId, UUID sellerId, String articleTitle) {
}
