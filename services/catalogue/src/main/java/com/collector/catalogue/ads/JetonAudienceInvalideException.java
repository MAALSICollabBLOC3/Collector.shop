package com.collector.catalogue.ads;

public class JetonAudienceInvalideException extends RuntimeException {
    public JetonAudienceInvalideException() {
        super("Le jeton d'audience est invalide ou expiré.");
    }
}
