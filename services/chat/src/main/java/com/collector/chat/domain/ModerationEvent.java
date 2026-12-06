package com.collector.chat.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * Trace de modération sans contenu ni fragment du message : évite de conserver
 * les coordonnées que le filtre vient précisément de bloquer.
 */
@Entity
@Table(name = "chat_moderation_event")
public class ModerationEvent {
    @Id
    private UUID id;
    @Column(name = "conversation_id", nullable = false, updatable = false)
    private UUID conversationId;
    @Column(name = "sender_id", nullable = false, updatable = false)
    private UUID senderId;
    @Column(name = "detected_type", nullable = false, length = 20, updatable = false)
    private String detectedType;
    @Column(name = "content_length", nullable = false, updatable = false)
    private int contentLength;
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected ModerationEvent() { }

    public static ModerationEvent bloquer(UUID conversationId, UUID senderId, String type, int length, Instant now) {
        ModerationEvent event = new ModerationEvent();
        event.id = UUID.randomUUID();
        event.conversationId = conversationId;
        event.senderId = senderId;
        event.detectedType = type;
        event.contentLength = length;
        event.createdAt = now;
        return event;
    }

    public UUID getId() { return id; }
    public UUID getConversationId() { return conversationId; }
    public UUID getSenderId() { return senderId; }
    public String getDetectedType() { return detectedType; }
    public int getContentLength() { return contentLength; }
    public Instant getCreatedAt() { return createdAt; }
}
