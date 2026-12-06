package com.collector.catalogue.ads;

public class ConfigurationPubliciteIndisponibleException extends RuntimeException {
    public ConfigurationPubliciteIndisponibleException() {
        super("L'intégration publicitaire n'est pas configurée pour ce partenaire.");
    }
}
