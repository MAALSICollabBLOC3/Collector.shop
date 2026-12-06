package com.collector.chat.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "chat_conversation", uniqueConstraints = {
        @UniqueConstraint(name = "uk_chat_article_buyer", columnNames = {"article_id", "buyer_id"})
})
public class ChatConversation {
    @Id
    private UUID id;
    @Column(name = "article_id", nullable = false, updatable = false)
    private UUID articleId;
    @Column(name = "article_title", nullable = false, length = 100, updatable = false)
    private String articleTitle;
    @Column(name = "buyer_id", nullable = false, updatable = false)
    private UUID buyerId;
    @Column(name = "seller_id", nullable = false, updatable = false)
    private UUID sellerId;
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
    @Column(name = "last_activity_at", nullable = false)
    private Instant lastActivityAt;
    @Column(name = "buyer_last_read_at")
    private Instant buyerLastReadAt;
    @Column(name = "seller_last_read_at")
    private Instant sellerLastReadAt;

    protected ChatConversation() { }

    public static ChatConversation ouvrir(UUID articleId, String articleTitle, UUID buyerId, UUID sellerId, Instant now) {
        ChatConversation conversation = new ChatConversation();
        conversation.id = UUID.randomUUID();
        conversation.articleId = articleId;
        conversation.articleTitle = articleTitle;
        conversation.buyerId = buyerId;
        conversation.sellerId = sellerId;
        conversation.createdAt = now;
        conversation.lastActivityAt = now;
        return conversation;
    }

    public boolean estParticipant(UUID userId) {
        return buyerId.equals(userId) || sellerId.equals(userId);
    }

    public boolean estVendeur(UUID userId) {
        return sellerId.equals(userId);
    }

    public void marquerLu(UUID userId, Instant when) {
        if (buyerId.equals(userId)) {
            buyerLastReadAt = when;
        } else if (sellerId.equals(userId)) {
            sellerLastReadAt = when;
        }
    }

    public void nouvelleActivite(Instant when) {
        lastActivityAt = when;
    }

    public UUID getId() { return id; }
    public UUID getArticleId() { return articleId; }
    public String getArticleTitle() { return articleTitle; }
    public UUID getBuyerId() { return buyerId; }
    public UUID getSellerId() { return sellerId; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getLastActivityAt() { return lastActivityAt; }
    public Instant getBuyerLastReadAt() { return buyerLastReadAt; }
    public Instant getSellerLastReadAt() { return sellerLastReadAt; }
}
