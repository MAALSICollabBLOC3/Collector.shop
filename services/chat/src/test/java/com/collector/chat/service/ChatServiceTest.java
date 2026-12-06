package com.collector.chat.service;

import com.collector.chat.catalogue.ArticleParticipants;
import com.collector.chat.catalogue.CatalogueParticipantsClient;
import com.collector.chat.domain.ChatConversation;
import com.collector.chat.exception.ChatForbiddenException;
import com.collector.chat.repository.ChatConversationRepository;
import com.collector.chat.repository.ChatMessageRepository;
import com.collector.chat.repository.ModerationEventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ChatServiceTest {
    private ChatConversationRepository conversations;
    private ChatMessageRepository messages;
    private ModerationEventRepository moderationEvents;
    private CatalogueParticipantsClient catalogue;
    private ChatService service;

    @BeforeEach
    void initialiser() {
        conversations = mock(ChatConversationRepository.class);
        messages = mock(ChatMessageRepository.class);
        moderationEvents = mock(ModerationEventRepository.class);
        catalogue = mock(CatalogueParticipantsClient.class);
        service = new ChatService(conversations, messages, moderationEvents, catalogue, new PiiDetector());
    }

    @Test
    void refuseLaCreationSiLeCompteNEstPasAcheteur() {
        UUID buyerId = UUID.randomUUID();

        assertThrows(ChatForbiddenException.class,
                () -> service.ouvrir(buyerId, Set.of("VENDEUR"), UUID.randomUUID()));

        verifyNoInteractions(catalogue, conversations, messages);
    }

    @Test
    void refuseUneConversationAvecSonPropreArticle() {
        UUID userId = UUID.randomUUID();
        UUID articleId = UUID.randomUUID();
        when(catalogue.participants(articleId))
                .thenReturn(new ArticleParticipants(articleId, userId, "Mon article"));

        assertThrows(ChatForbiddenException.class,
                () -> service.ouvrir(userId, Set.of("ACHETEUR"), articleId));

        verifyNoInteractions(conversations, messages);
    }

    @Test
    void refuseUnMessageVideOuTropLongAvantToutePersistance() {
        UUID buyerId = UUID.randomUUID();
        UUID conversationId = UUID.randomUUID();
        UUID sellerId = UUID.randomUUID();
        ChatConversation conversation = ChatConversation.ouvrir(
                UUID.randomUUID(), "Vinyle rare", buyerId, sellerId, Instant.now());
        when(conversations.findForParticipant(conversationId, buyerId)).thenReturn(Optional.of(conversation));

        assertThrows(IllegalArgumentException.class, () -> service.envoyer(buyerId, conversationId, "   "));
        assertThrows(IllegalArgumentException.class,
                () -> service.envoyer(buyerId, conversationId, "x".repeat(2001)));

        verifyNoInteractions(messages, moderationEvents);
    }
}
