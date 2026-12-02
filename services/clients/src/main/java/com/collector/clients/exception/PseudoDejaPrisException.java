package com.collector.clients.exception;

public class PseudoDejaPrisException extends RuntimeException {

    public PseudoDejaPrisException(String pseudo) {
        super("Le pseudo '" + pseudo + "' est déjà utilisé");
    }
}
