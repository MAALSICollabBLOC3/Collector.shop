package com.collector.chat.dto;

import java.util.List;

public record MessagesPageResponse(List<MessageResponse> messages, int page, int size, boolean hasNext) {
}
