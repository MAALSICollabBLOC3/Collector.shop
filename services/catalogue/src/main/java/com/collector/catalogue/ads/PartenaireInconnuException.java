package com.collector.catalogue.ads;

public class PartenaireInconnuException extends RuntimeException {
    public PartenaireInconnuException() {
        super("Le partenaire publicitaire n'est pas autorisé.");
    }
}
