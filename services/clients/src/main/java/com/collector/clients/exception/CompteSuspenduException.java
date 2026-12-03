package com.collector.clients.exception;

public class CompteSuspenduException extends RuntimeException {

    public CompteSuspenduException() {
        super("Ce compte est suspendu");
    }
}
