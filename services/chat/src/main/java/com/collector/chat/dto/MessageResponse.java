package com.collector.chat.dto;

import java.time.Instant;
import java.util.UUID;

public record MessageResponse(UUID id, String content, Instant sentAt, boolean mine) {
}
