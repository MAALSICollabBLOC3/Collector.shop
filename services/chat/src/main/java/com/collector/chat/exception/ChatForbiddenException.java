package com.collector.chat.exception;

public class ChatForbiddenException extends RuntimeException {
    public ChatForbiddenException(String message) {
        super(message);
    }
}
