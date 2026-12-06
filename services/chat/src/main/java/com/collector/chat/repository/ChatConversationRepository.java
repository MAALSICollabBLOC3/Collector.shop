package com.collector.chat.repository;

import com.collector.chat.domain.ChatConversation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ChatConversationRepository extends JpaRepository<ChatConversation, UUID> {
    Optional<ChatConversation> findByArticleIdAndBuyerId(UUID articleId, UUID buyerId);

    @Query("""
            select c from ChatConversation c
            where c.id = :conversationId and (c.buyerId = :userId or c.sellerId = :userId)
            """)
    Optional<ChatConversation> findForParticipant(@Param("conversationId") UUID conversationId,
                                                  @Param("userId") UUID userId);

    @Query("""
            select c from ChatConversation c
            where c.buyerId = :userId or c.sellerId = :userId
            order by c.lastActivityAt desc
            """)
    List<ChatConversation> findAllForParticipant(@Param("userId") UUID userId);
}
