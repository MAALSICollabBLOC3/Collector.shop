package com.collector.clients.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Le pseudo est public : on y interdit "@", les points et les suites de 6 chiffres
 * ou plus, pour empêcher d'y glisser un email ou un numéro de téléphone
 * (exigence du sujet : pas de contact hors plateforme).
 */
public record ModifierProfilRequest(

        @NotBlank
        @Pattern(regexp = "^(?!.*\\d{6})[A-Za-z0-9_-]{3,30}$",
                message = "3 à 30 caractères (lettres, chiffres, _ ou -), sans suite de 6 chiffres")
        String pseudo,

        @Size(max = 100)
        String prenom,

        @Size(max = 100)
        String nom,

        @NotBlank
        @Pattern(regexp = "^(fr|en)$", message = "langue supportée : fr ou en")
        String langue
) {
}
