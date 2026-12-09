package com.collector.clients.integration;

import com.collector.clients.TestcontainersConfiguration;
import com.collector.clients.config.KeycloakRoleConverter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Base64;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.startsWith;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Teste l'API de bout en bout (sécurité, validation, base PostgreSQL réelle via Testcontainers).
 * Le JWT est simulé : la vérification de signature auprès de Keycloak est testée à l'étape de validation manuelle.
 */
@SpringBootTest(properties = "publicite.token-secret=test-key-not-secret-test-key-not-secret")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class ProfilApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void sansTokenLaRequeteEstRefusee() throws Exception {
        mockMvc.perform(get("/clients/me"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void sansRoleAcheteurLaRequeteEstInterdite() throws Exception {
        mockMvc.perform(get("/clients/me").with(utilisateur(UUID.randomUUID())))
                .andExpect(status().isForbidden());
    }

    @Test
    void laSanteDuServiceEstPublique() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk());
    }

    @Test
    void premiereVisiteCreeLeProfilAPartirDuToken() throws Exception {
        UUID id = UUID.randomUUID();

        mockMvc.perform(get("/clients/me").with(utilisateur(id, "ACHETEUR", "VENDEUR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.pseudo").value(startsWith("collector-")))
                .andExpect(jsonPath("$.prenom").value("Julie"))
                .andExpect(jsonPath("$.email").value("julie@collector.test"))
                .andExpect(jsonPath("$.langue").value("fr"))
                .andExpect(jsonPath("$.consentementPublicite").value(false))
                .andExpect(jsonPath("$.dateConsentementPublicite").value(nullValue()))
                .andExpect(jsonPath("$.estVendeur").value(true))
                .andExpect(jsonPath("$.roles", containsInAnyOrder("ACHETEUR", "VENDEUR")));

        // deuxième visite : même profil, pas de doublon
        mockMvc.perform(get("/clients/me").with(utilisateur(id, "ACHETEUR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.estVendeur").value(false));
    }

    @Test
    void modifierSonProfil() throws Exception {
        UUID id = UUID.randomUUID();
        String pseudo = "julie-" + id.toString().substring(0, 4).replaceAll("\\d", "x");

        mockMvc.perform(put("/clients/me").with(utilisateur(id, "ACHETEUR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"pseudo": "%s", "prenom": "Julie", "nom": "Martin", "langue": "en"}
                                """.formatted(pseudo)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pseudo").value(pseudo))
                .andExpect(jsonPath("$.nom").value("Martin"))
                .andExpect(jsonPath("$.langue").value("en"));
    }

    @Test
    void unPseudoContenantUnEmailOuUnTelephoneEstRefuse() throws Exception {
        UUID id = UUID.randomUUID();
        for (String pseudoInterdit : new String[]{"julie@mail.fr", "julie0612345678", "ab"}) {
            mockMvc.perform(put("/clients/me").with(utilisateur(id, "ACHETEUR"))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"pseudo": "%s", "langue": "fr"}
                                    """.formatted(pseudoInterdit)))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    void unPseudoDejaPrisEstRefuseSansTenirCompteDeLaCasse() throws Exception {
        String pseudo = "unique-" + UUID.randomUUID().toString().substring(0, 6).replaceAll("\\d", "z");

        mockMvc.perform(put("/clients/me").with(utilisateur(UUID.randomUUID(), "ACHETEUR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pseudo\": \"%s\", \"langue\": \"fr\"}".formatted(pseudo)))
                .andExpect(status().isOk());

        mockMvc.perform(put("/clients/me").with(utilisateur(UUID.randomUUID(), "ACHETEUR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pseudo\": \"%s\", \"langue\": \"fr\"}".formatted(pseudo.toUpperCase())))
                .andExpect(status().isConflict());
    }

    @Test
    void modifierSesCentresDInteret() throws Exception {
        UUID id = UUID.randomUUID();

        mockMvc.perform(put("/clients/me/interets").with(utilisateur(id, "ACHETEUR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"interets\": [\"baskets\", \"star-wars\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.interets", containsInAnyOrder("baskets", "star-wars")));

        // remplacement complet de la liste
        mockMvc.perform(put("/clients/me/interets").with(utilisateur(id, "ACHETEUR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"interets\": [\"posters\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.interets", containsInAnyOrder("posters")));
    }

    @Test
    void aucunJetonPublicitaireSansConsentement() throws Exception {
        mockMvc.perform(post("/clients/me/jeton-publicite")
                        .with(utilisateur(UUID.randomUUID(), "ACHETEUR")))
                .andExpect(status().isForbidden());
    }

    @Test
    void unConsentementExplicitePermetUnJetonTemporaireSansIdentite() throws Exception {
        UUID id = UUID.randomUUID();
        mockMvc.perform(put("/clients/me/interets").with(utilisateur(id, "ACHETEUR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"interets\": [\"baskets\", \"star-wars\"]}"))
                .andExpect(status().isOk());

        mockMvc.perform(put("/clients/me/consentement-publicite").with(utilisateur(id, "ACHETEUR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"autorise\": true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.consentementPublicite").value(true))
                .andExpect(jsonPath("$.dateConsentementPublicite").isNotEmpty());

        String reponse = mockMvc.perform(post("/clients/me/jeton-publicite")
                        .with(utilisateur(id, "ACHETEUR")))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", containsString("no-store")))
                .andReturn().getResponse().getContentAsString();
        String jeton = com.jayway.jsonpath.JsonPath.read(reponse, "$.jeton");
        String[] segments = jeton.split("\\.");
        String charge = new String(Base64.getUrlDecoder().decode(segments[1]), StandardCharsets.UTF_8);

        org.junit.jupiter.api.Assertions.assertEquals(3, segments.length);
        org.junit.jupiter.api.Assertions.assertTrue(charge.contains("\"aud\":\"collector-publicite\""));
        org.junit.jupiter.api.Assertions.assertTrue(charge.contains("\"baskets\""));
        org.junit.jupiter.api.Assertions.assertTrue(charge.contains("\"star-wars\""));
        org.junit.jupiter.api.Assertions.assertFalse(charge.contains(id.toString()));
        org.junit.jupiter.api.Assertions.assertFalse(charge.contains("julie@collector.test"));
    }

    @Test
    void leConsentementPublicitairePeutEtreRetire() throws Exception {
        UUID id = UUID.randomUUID();
        mockMvc.perform(put("/clients/me/consentement-publicite").with(utilisateur(id, "ACHETEUR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"autorise\": true}"))
                .andExpect(status().isOk());

        mockMvc.perform(put("/clients/me/consentement-publicite").with(utilisateur(id, "ACHETEUR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"autorise\": false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.consentementPublicite").value(false))
                .andExpect(jsonPath("$.dateConsentementPublicite").value(nullValue()));

        mockMvc.perform(post("/clients/me/jeton-publicite").with(utilisateur(id, "ACHETEUR")))
                .andExpect(status().isForbidden());
    }

    @Test
    void unCodeDInteretInvalideEstRefuse() throws Exception {
        mockMvc.perform(put("/clients/me/interets").with(utilisateur(UUID.randomUUID(), "ACHETEUR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"interets\": [\"<script>\"]}"))
                .andExpect(status().isBadRequest());
    }

    /** Simule un JWT Keycloak valide pour l'utilisateur donné, avec ses rôles. */
    private static JwtRequestPostProcessor utilisateur(UUID id, String... roles) {
        return jwt()
                .jwt(j -> j.subject(id.toString())
                        .claim("email", "julie@collector.test")
                        .claim("given_name", "Julie")
                        .claim("family_name", "Durand")
                        .claim("realm_access", Map.of("roles", List.of(roles))))
                // même conversion des rôles qu'en production
                .authorities(new KeycloakRoleConverter());
    }
}
