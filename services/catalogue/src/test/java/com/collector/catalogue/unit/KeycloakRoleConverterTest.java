package com.collector.catalogue.unit;

import com.collector.catalogue.config.KeycloakRoleConverter;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class KeycloakRoleConverterTest {

    private final KeycloakRoleConverter converter = new KeycloakRoleConverter();

    @Test
    void convertitLesRolesMetierKeycloakEnRolesSpring() {
        Jwt jwt = jwtAvecClaims(Map.of("realm_access",
                Map.of("roles", List.of("ACHETEUR", "VENDEUR", "offline_access", "default-roles-collector"))));

        assertThat(converter.convert(jwt))
                .extracting(GrantedAuthority::getAuthority)
                .containsExactlyInAnyOrder("ROLE_ACHETEUR", "ROLE_VENDEUR");
    }

    @Test
    void renvoieAucunRoleSiLeClaimEstAbsent() {
        Jwt jwt = jwtAvecClaims(Map.of("email", "x@collector.test"));

        assertThat(converter.convert(jwt)).isEmpty();
    }

    private static Jwt jwtAvecClaims(Map<String, Object> claims) {
        Jwt.Builder builder = Jwt.withTokenValue("token").header("alg", "RS256").subject("sujet");
        claims.forEach(builder::claim);
        return builder.build();
    }
}
