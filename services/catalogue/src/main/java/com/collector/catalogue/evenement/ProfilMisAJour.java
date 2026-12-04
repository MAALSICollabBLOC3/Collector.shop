package com.collector.catalogue.evenement;

import java.time.Instant;
import java.util.UUID;

/**
 * Événement publié par le service clients sur « clients.profils » (contrat d'échange :
 * mêmes champs que com.collector.clients.evenement.ProfilMisAJour).
 */
public record ProfilMisAJour(UUID clientId, String pseudo, Instant date) {

    public static final String TOPIC = "clients.profils";

    /** Rejette un message incomplet ou hors des règles du pseudo (30 caractères maximum). */
    public void verifier() {
        if (clientId == null || date == null || pseudo == null || pseudo.isBlank() || pseudo.length() > 30) {
            throw new MessageInvalideException("ProfilMisAJour incomplet ou invalide");
        }
    }
}
