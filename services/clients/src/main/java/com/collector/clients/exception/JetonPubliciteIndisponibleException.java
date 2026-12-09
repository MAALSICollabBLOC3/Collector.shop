package com.collector.clients.exception;

public class JetonPubliciteIndisponibleException extends RuntimeException {
    public JetonPubliciteIndisponibleException() {
        super("Le service de personnalisation publicitaire n'est pas configuré.");
    }
}
