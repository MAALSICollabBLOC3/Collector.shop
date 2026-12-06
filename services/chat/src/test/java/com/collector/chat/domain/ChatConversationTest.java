package com.collector.chat.domain;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChatConversationTest {
    @Test
    void conserveLesDeuxParticipantsEtMetAJourLesDatesDeLecture() {
        UUID articleId = UUID.randomUUID();
        UUID buyerId = UUID.randomUUID();
        UUID sellerId = UUID.randomUUID();
        UUID strangerId = UUID.randomUUID();
        Instant createdAt = Instant.parse("2026-12-01T10:00:00Z");
        Instant buyerReadAt = createdAt.plusSeconds(10);
        Instant sellerReadAt = createdAt.plusSeconds(20);
        Instant activityAt = createdAt.plusSeconds(30);

        ChatConversation conversation = ChatConversation.ouvrir(
                articleId, "Vinyle rare", buyerId, sellerId, createdAt);

        assertNotNull(conversation.getId());
        assertEquals(articleId, conversation.getArticleId());
        assertEquals("Vinyle rare", conversation.getArticleTitle());
        assertEquals(buyerId, conversation.getBuyerId());
        assertEquals(sellerId, conversation.getSellerId());
        assertEquals(createdAt, conversation.getCreatedAt());
        assertEquals(createdAt, conversation.getLastActivityAt());
        assertTrue(conversation.estParticipant(buyerId));
        assertTrue(conversation.estParticipant(sellerId));
        assertFalse(conversation.estParticipant(strangerId));
        assertTrue(conversation.estVendeur(sellerId));
        assertFalse(conversation.estVendeur(buyerId));

        conversation.marquerLu(buyerId, buyerReadAt);
        conversation.marquerLu(sellerId, sellerReadAt);
        conversation.marquerLu(strangerId, activityAt);
        conversation.nouvelleActivite(activityAt);

        assertEquals(buyerReadAt, conversation.getBuyerLastReadAt());
        assertEquals(sellerReadAt, conversation.getSellerLastReadAt());
        assertEquals(activityAt, conversation.getLastActivityAt());
    }
}
