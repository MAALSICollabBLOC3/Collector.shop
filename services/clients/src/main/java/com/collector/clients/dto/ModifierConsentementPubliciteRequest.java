package com.collector.clients.dto;

import jakarta.validation.constraints.NotNull;

/** Choix explicite du client pour l'utilisation de ses centres d'intérêt à des fins publicitaires. */
public record ModifierConsentementPubliciteRequest(
        @NotNull Boolean autorise
) {
}
