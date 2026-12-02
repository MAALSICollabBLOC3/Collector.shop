package com.collector.clients.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.Set;

/**
 * Codes des catégories qui intéressent le client (ex. "baskets", "star-wars").
 * Les catégories seront plus tard vérifiées auprès du service catalogue.
 */
public record ModifierInteretsRequest(

        @NotNull
        @Size(max = 20, message = "20 centres d'intérêt maximum")
        Set<@Pattern(regexp = "^[a-z0-9-]{2,50}$",
                message = "code de catégorie invalide (minuscules, chiffres, -)") String> interets
) {
}
