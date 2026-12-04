package com.collector.catalogue.exception;

public class PasVotreArticleException extends RuntimeException {

    public PasVotreArticleException() {
        super("Seul le vendeur de cet article peut le modifier ou le retirer");
    }
}
