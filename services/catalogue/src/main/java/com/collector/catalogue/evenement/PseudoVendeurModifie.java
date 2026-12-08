package com.collector.catalogue.evenement;

import java.time.Instant;
import java.util.UUID;

/**
 * Événement lu sur le topic clients.pseudo.v1, publié par le service clients
 * quand un profil est créé ou que son pseudo change. Même forme JSON que
 * PseudoClientModifie côté clients (chaque service garde sa propre copie du contrat).
 */
public record PseudoVendeurModifie(UUID clientId, String pseudo, Instant modifieLe) {

    /** Mêmes limites que la colonne et que la validation du pseudo côté clients. */
    boolean estValide() {
        return clientId != null && modifieLe != null
                && pseudo != null && !pseudo.isBlank() && pseudo.length() <= 30;
    }
}
