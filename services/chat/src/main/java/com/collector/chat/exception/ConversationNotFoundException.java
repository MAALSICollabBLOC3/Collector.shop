package com.collector.chat.exception;

public class ConversationNotFoundException extends RuntimeException {
    public ConversationNotFoundException() {
        super("Conversation introuvable.");
    }
}
