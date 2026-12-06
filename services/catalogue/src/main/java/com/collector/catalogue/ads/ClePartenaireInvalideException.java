package com.collector.catalogue.ads;

public class ClePartenaireInvalideException extends RuntimeException {
    public ClePartenaireInvalideException() {
        super("La clé du partenaire est absente ou invalide.");
    }
}
