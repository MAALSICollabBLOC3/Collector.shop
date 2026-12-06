package com.collector.catalogue.ads;

import java.util.List;

/** Réponse minimale destinée au site partenaire : aucune identité ni catégorie d'audience n'est renvoyée. */
public record PublicitesPartenairesResponse(
        String partenaire,
        String modeCiblage,
        List<PubliciteAnnonceResponse> annonces
) {
}
