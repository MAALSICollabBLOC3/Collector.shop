package com.collector.clients.exception;

public class ConsentementPubliciteRequisException extends RuntimeException {
    public ConsentementPubliciteRequisException() {
        super("Le consentement à la publicité personnalisée est nécessaire.");
    }
}
