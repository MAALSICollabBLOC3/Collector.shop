package com.collector.chat.repository;

import com.collector.chat.domain.ModerationEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ModerationEventRepository extends JpaRepository<ModerationEvent, UUID> {
}
