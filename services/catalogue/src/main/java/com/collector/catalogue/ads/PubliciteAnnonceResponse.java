package com.collector.catalogue.ads;

import java.util.UUID;

/** Création publicitaire éphémère dérivée d'un article actuellement en vente. */
public record PubliciteAnnonceResponse(
        UUID articleId,
        String titre,
        String description,
        int prixCentimes,
        String categorie,
        String categorieLibelle,
        String callToAction,
        String urlDestination
) {
}
