package com.collector.chat.dto;

import java.time.Instant;
import java.util.UUID;

public record ConversationResponse(
        UUID id,
        UUID articleId,
        String articleTitle,
        Instant lastActivityAt,
        long unreadCount,
        boolean currentUserIsSeller
) {
}
