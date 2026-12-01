package com.collector.clients.controller;

import com.collector.clients.dto.ModifierInteretsRequest;
import com.collector.clients.dto.ModifierProfilRequest;
import com.collector.clients.dto.ProfilResponse;
import com.collector.clients.service.ClientService;
import com.collector.clients.service.IdentiteConnectee;
import jakarta.validation.Valid;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Espace personnel du client connecté. "me" = la personne identifiée par le JWT :
 * impossible de lire ou modifier le profil de quelqu'un d'autre par cette API.
 */
@RestController
@RequestMapping("/clients/me")
public class ProfilController {

    private final ClientService clientService;

    public ProfilController(ClientService clientService) {
        this.clientService = clientService;
    }

    @GetMapping
    public ProfilResponse monProfil(JwtAuthenticationToken authentification) {
        return clientService.monProfil(IdentiteConnectee.depuis(authentification));
    }

    @PutMapping
    public ProfilResponse modifierProfil(JwtAuthenticationToken authentification,
                                         @Valid @RequestBody ModifierProfilRequest demande) {
        return clientService.modifierProfil(IdentiteConnectee.depuis(authentification), demande);
    }

    @PutMapping("/interets")
    public ProfilResponse modifierInterets(JwtAuthenticationToken authentification,
                                           @Valid @RequestBody ModifierInteretsRequest demande) {
        return clientService.modifierInterets(IdentiteConnectee.depuis(authentification), demande);
    }
}
