package com.collector.clients.dto;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

/**
 * Profil renvoyé au client connecté.
 * email et roles viennent du JWT (Keycloak) : ils ne sont pas stockés ici.
 */
public record ProfilResponse(
        UUID id,
        String pseudo,
        String prenom,
        String nom,
        String email,
        String langue,
        Set<String> interets,
        Set<String> roles,
        boolean estVendeur,
        Instant dateInscription,
        boolean consentementPublicite,
        Instant dateConsentementPublicite
) {
}
