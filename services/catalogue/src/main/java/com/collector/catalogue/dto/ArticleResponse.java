package com.collector.catalogue.dto;

import com.collector.catalogue.model.EtatArticle;
import com.collector.catalogue.model.StatutArticle;

import java.time.Instant;
import java.util.UUID;

/**
 * Article tel que renvoyé par l'API. L'identifiant du vendeur n'est pas exposé
 * (donnée personnelle) : seul le vendeur voit ses articles dans « mes articles ».
 */
public record ArticleResponse(
        UUID id,
        String titre,
        String description,
        int prixCentimes,
        String categorie,
        String categorieLibelle,
        EtatArticle etat,
        StatutArticle statut,
        Instant creeLe,
        Instant modifieLe
) {
}
