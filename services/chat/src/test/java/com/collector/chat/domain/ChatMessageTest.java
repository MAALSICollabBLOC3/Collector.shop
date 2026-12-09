package com.collector.chat.domain;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class ChatMessageTest {
    @Test
    void creeUnMessageImmuableAssocieAUneConversationEtUnExpediteur() {
        UUID conversationId = UUID.randomUUID();
        UUID senderId = UUID.randomUUID();
        Instant sentAt = Instant.parse("2026-12-06T12:00:00Z");

        ChatMessage message = ChatMessage.envoyer(conversationId, senderId, "Bonjour", sentAt);

        assertNotNull(message.getId());
        assertEquals(conversationId, message.getConversationId());
        assertEquals(senderId, message.getSenderId());
        assertEquals("Bonjour", message.getContent());
        assertEquals(sentAt, message.getSentAt());
    }
}
