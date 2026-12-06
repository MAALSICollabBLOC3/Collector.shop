package com.collector.chat.config;

import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KeycloakRoleConverterTest {
    private final KeycloakRoleConverter converter = new KeycloakRoleConverter();

    @Test
    void convertitLesRolesKeycloakValidesEtIgnoreLesValeursMalFormees() {
        Jwt jwt = Jwt.withTokenValue("token")
                .header("alg", "none")
                .claim("realm_access", Map.of("roles",
                        List.of("ACHETEUR", "VENDEUR", "ROLE_ADMIN", "mauvais-role", 42)))
                .build();

        Collection<GrantedAuthority> authorities = converter.convert(jwt);

        assertEquals(List.of("ROLE_ACHETEUR", "ROLE_VENDEUR", "ROLE_ROLE_ADMIN"),
                authorities.stream().map(GrantedAuthority::getAuthority).toList());
    }

    @Test
    void retourneUneListeVideQuandLesRolesRealmSontAbsentsOuInvalides() {
        Jwt withoutRealmAccess = Jwt.withTokenValue("token").header("alg", "none").claim("sub", "user-1").build();
        Jwt withoutRoles = Jwt.withTokenValue("token")
                .header("alg", "none")
                .claim("realm_access", Map.of("other", "value"))
                .build();
        Jwt invalidRoles = Jwt.withTokenValue("token")
                .header("alg", "none")
                .claim("realm_access", Map.of("roles", "ACHETEUR"))
                .build();

        assertTrue(converter.convert(withoutRealmAccess).isEmpty());
        assertTrue(converter.convert(withoutRoles).isEmpty());
        assertTrue(converter.convert(invalidRoles).isEmpty());
    }
}
