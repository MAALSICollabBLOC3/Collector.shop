package com.collector.chat.service;

import com.collector.chat.catalogue.ArticleParticipants;
import com.collector.chat.catalogue.CatalogueParticipantsClient;
import com.collector.chat.domain.ChatConversation;
import com.collector.chat.domain.ChatMessage;
import com.collector.chat.domain.ModerationEvent;
import com.collector.chat.domain.PiiType;
import com.collector.chat.dto.ConversationResponse;
import com.collector.chat.dto.MessageResponse;
import com.collector.chat.dto.MessagesPageResponse;
import com.collector.chat.dto.SendMessageResponse;
import com.collector.chat.exception.ChatForbiddenException;
import com.collector.chat.exception.ConversationNotFoundException;
import com.collector.chat.repository.ChatConversationRepository;
import com.collector.chat.repository.ChatMessageRepository;
import com.collector.chat.repository.ModerationEventRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class ChatService {
    private static final int MAX_MESSAGE_SIZE = 2000;
    private static final int MAX_PAGE_SIZE = 100;

    private final ChatConversationRepository conversations;
    private final ChatMessageRepository messages;
    private final ModerationEventRepository moderationEvents;
    private final CatalogueParticipantsClient catalogue;
    private final PiiDetector piiDetector;

    public ChatService(ChatConversationRepository conversations,
                       ChatMessageRepository messages,
                       ModerationEventRepository moderationEvents,
                       CatalogueParticipantsClient catalogue,
                       PiiDetector piiDetector) {
        this.conversations = conversations;
        this.messages = messages;
        this.moderationEvents = moderationEvents;
        this.catalogue = catalogue;
        this.piiDetector = piiDetector;
    }

    /** Seul un acheteur peut initier un chat, et le vendeur est résolu via Catalogue. */
    @Transactional
    public ConversationResponse ouvrir(UUID buyerId, Set<String> roles, UUID articleId) {
        if (!roles.contains("ACHETEUR")) {
            throw new ChatForbiddenException("Seul un compte acheteur peut démarrer une conversation.");
        }
        ArticleParticipants article = catalogue.participants(articleId);
        if (article.sellerId().equals(buyerId)) {
            throw new ChatForbiddenException("Vous ne pouvez pas démarrer une conversation avec vous-même.");
        }

        ChatConversation conversation = conversations.findByArticleIdAndBuyerId(articleId, buyerId)
                .orElseGet(() -> conversations.save(ChatConversation.ouvrir(
                        article.articleId(), article.articleTitle(), buyerId, article.sellerId(), Instant.now())));
        return versConversation(conversation, buyerId);
    }

    @Transactional(readOnly = true)
    public List<ConversationResponse> lister(UUID userId) {
        return conversations.findAllForParticipant(userId).stream()
                .map(conversation -> versConversation(conversation, userId))
                .toList();
    }

    @Transactional
    public MessagesPageResponse historique(UUID userId, UUID conversationId, int page, int requestedSize) {
        ChatConversation conversation = conversationPourParticipant(userId, conversationId);
        conversation.marquerLu(userId, Instant.now());

        int safePage = Math.max(page, 0);
        int safeSize = Math.clamp(requestedSize, 1, MAX_PAGE_SIZE);
        Page<ChatMessage> resultat = messages.findByConversationIdOrderBySentAtDesc(
                conversationId, PageRequest.of(safePage, safeSize));

        List<MessageResponse> historique = new ArrayList<>(resultat.getContent().stream()
                .map(message -> versMessage(message, userId))
                .toList());
        Collections.reverse(historique);
        return new MessagesPageResponse(historique, resultat.getNumber(), resultat.getSize(), resultat.hasNext());
    }

    @Transactional
    public SendMessageResponse envoyer(UUID userId, UUID conversationId, String rawContent) {
        ChatConversation conversation = conversationPourParticipant(userId, conversationId);
        String content = rawContent == null ? "" : rawContent.strip();
        if (content.isBlank() || content.length() > MAX_MESSAGE_SIZE) {
            throw new IllegalArgumentException("Le message doit contenir entre 1 et 2000 caractères.");
        }

        Set<PiiType> detections = piiDetector.detect(content);
        if (!detections.isEmpty()) {
            Instant now = Instant.now();
            moderationEvents.saveAll(detections.stream()
                    .map(type -> ModerationEvent.bloquer(conversationId, userId, type.name(), content.length(), now))
                    .toList());
            // Le contenu refusé n'est ni conservé en base, ni ajouté aux logs.
            return SendMessageResponse.blocked(detections.stream().sorted().toList());
        }

        Instant now = Instant.now();
        ChatMessage message = messages.save(ChatMessage.envoyer(conversationId, userId, content, now));
        conversation.nouvelleActivite(now);
        return SendMessageResponse.accepted(versMessage(message, userId));
    }

    @Transactional(readOnly = true)
    public long nombreNonLus(UUID userId) {
        return messages.countUnreadForParticipant(userId);
    }

    private ChatConversation conversationPourParticipant(UUID userId, UUID conversationId) {
        return conversations.findForParticipant(conversationId, userId)
                .orElseThrow(ConversationNotFoundException::new);
    }

    private ConversationResponse versConversation(ChatConversation conversation, UUID userId) {
        return new ConversationResponse(
                conversation.getId(),
                conversation.getArticleId(),
                conversation.getArticleTitle(),
                conversation.getLastActivityAt(),
                messages.countUnreadInConversation(conversation.getId(), userId),
                conversation.estVendeur(userId));
    }

    private static MessageResponse versMessage(ChatMessage message, UUID userId) {
        return new MessageResponse(message.getId(), message.getContent(),
                message.getSentAt(), message.getSenderId().equals(userId));
    }
}
