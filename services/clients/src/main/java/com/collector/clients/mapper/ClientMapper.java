package com.collector.clients.mapper;

import com.collector.clients.dto.ProfilResponse;
import com.collector.clients.model.Client;
import com.collector.clients.service.IdentiteConnectee;

/** Assemble le profil stocké (base) et l'identité du JWT (Keycloak). */
public final class ClientMapper {

    private ClientMapper() {
    }

    public static ProfilResponse versProfil(Client client, IdentiteConnectee identite) {
        return new ProfilResponse(
                client.getId(),
                client.getPseudo(),
                client.getPrenom(),
                client.getNom(),
                identite.email(),
                client.getLangue(),
                client.getInterets(),
                identite.roles(),
                identite.estVendeur(),
                client.getDateInscription(),
                client.isConsentementPublicite(),
                client.getDateConsentementPublicite());
    }
}
