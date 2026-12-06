package com.collector.chat.exception;

public class CatalogueUnavailableException extends RuntimeException {
    public CatalogueUnavailableException() {
        super("Le catalogue est temporairement indisponible.");
    }
}
