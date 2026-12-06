package com.collector.catalogue.dto;

import java.util.UUID;

/** DTO interne réservé au service Chat ; non réutilisé par les endpoints publics. */
public record ChatArticleParticipantsResponse(UUID articleId, UUID sellerId, String articleTitle) {
}
