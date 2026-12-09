package com.collector.clients.dto;

import java.time.Instant;

/** Jeton temporaire d'audience : catégories uniquement, sans identifiant ni donnée de compte. */
public record JetonPubliciteResponse(
        String jeton,
        Instant expireLe
) {
}
