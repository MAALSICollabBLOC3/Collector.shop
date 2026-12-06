package com.collector.chat.repository;

import com.collector.chat.domain.ChatMessage;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.UUID;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, UUID> {
    Page<ChatMessage> findByConversationIdOrderBySentAtDesc(UUID conversationId, Pageable pageable);

    @Query(value = """
            select count(*)
            from chat_message m
            join chat_conversation c on c.id = m.conversation_id
            where c.id = :conversationId
              and m.sender_id <> :userId
              and m.sent_at > coalesce(
                case when c.buyer_id = :userId then c.buyer_last_read_at else c.seller_last_read_at end,
                c.created_at)
            """, nativeQuery = true)
    long countUnreadInConversation(@Param("conversationId") UUID conversationId, @Param("userId") UUID userId);

    @Query(value = """
            select count(*)
            from chat_message m
            join chat_conversation c on c.id = m.conversation_id
            where (c.buyer_id = :userId or c.seller_id = :userId)
              and m.sender_id <> :userId
              and m.sent_at > coalesce(
                case when c.buyer_id = :userId then c.buyer_last_read_at else c.seller_last_read_at end,
                c.created_at)
            """, nativeQuery = true)
    long countUnreadForParticipant(@Param("userId") UUID userId);
}
