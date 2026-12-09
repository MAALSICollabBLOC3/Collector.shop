package com.collector.catalogue.dto;

import com.collector.catalogue.model.EtatArticle;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Mise en vente ou modification d'un article. */
public record ArticleRequest(

        @NotBlank
        @Size(min = 3, max = 100)
        @SansCoordonnees
        String titre,

        @NotBlank
        @Size(min = 10, max = 2000)
        @SansCoordonnees
        String description,

        /** Prix en centimes (ex. 4990 = 49,90 €), de 0,01 € à 100 000 €. */
        @Min(1)
        @Max(10_000_000)
        int prixCentimes,

        @NotBlank
        @Pattern(regexp = "^[a-z0-9-]{2,50}$", message = "code de catégorie invalide")
        String categorie,

        @NotNull
        EtatArticle etat
) {
}
