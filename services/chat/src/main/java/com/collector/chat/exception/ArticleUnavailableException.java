package com.collector.chat.exception;

public class ArticleUnavailableException extends RuntimeException {
    public ArticleUnavailableException() {
        super("Cet article n'est plus disponible pour démarrer une conversation.");
    }
}
