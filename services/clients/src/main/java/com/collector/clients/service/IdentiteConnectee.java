package com.collector.clients.service;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Ce que le JWT Keycloak nous apprend sur la personne connectée.
 * Ces informations ne sont pas stockées : elles sont relues à chaque requête.
 */
public record IdentiteConnectee(
        UUID id,
        String email,
        String prenom,
        String nom,
        String locale,
        Set<String> roles
) {

    public static IdentiteConnectee depuis(JwtAuthenticationToken authentification) {
        var jwt = authentification.getToken();
        Set<String> roles = authentification.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(a -> a.startsWith("ROLE_"))
                .map(a -> a.substring("ROLE_".length()))
                .collect(Collectors.toUnmodifiableSet());
        return new IdentiteConnectee(
                UUID.fromString(jwt.getSubject()),
                jwt.getClaimAsString("email"),
                jwt.getClaimAsString("given_name"),
                jwt.getClaimAsString("family_name"),
                jwt.getClaimAsString("locale"),
                roles);
    }

    public boolean estVendeur() {
        return roles.contains("VENDEUR");
    }
}
