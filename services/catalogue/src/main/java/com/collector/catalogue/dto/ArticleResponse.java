package com.collector.catalogue.dto;

import com.collector.catalogue.model.EtatArticle;
import com.collector.catalogue.model.StatutArticle;

import java.time.Instant;
import java.util.UUID;

/**
 * Article tel que renvoyé par l'API. L'identifiant du vendeur n'est pas exposé
 * (donnée personnelle) : seul le vendeur voit ses articles dans « mes articles ».
 * vendeurPseudo : nom public du vendeur, copie tenue à jour par les événements du service
 * clients ; null tant que son premier événement n'est pas arrivé.
 */
public record ArticleResponse(
        UUID id,
        String titre,
        String description,
        int prixCentimes,
        String categorie,
        String categorieLibelle,
        String vendeurPseudo,
        EtatArticle etat,
        StatutArticle statut,
        Instant creeLe,
        Instant modifieLe
) {
}
