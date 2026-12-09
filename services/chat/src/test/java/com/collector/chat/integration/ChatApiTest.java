package com.collector.chat.integration;

import com.collector.chat.TestcontainersConfiguration;
import jakarta.servlet.http.Cookie;
import com.collector.chat.catalogue.ArticleParticipants;
import com.collector.chat.catalogue.CatalogueParticipantsClient;
import com.collector.chat.config.KeycloakRoleConverter;
import com.collector.chat.repository.ChatConversationRepository;
import com.collector.chat.repository.ChatMessageRepository;
import com.collector.chat.repository.ModerationEventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "chat.catalogue-internal-token=collector-chat-internal-test-secret-32chars",
        "spring.datasource.password="
})
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class ChatApiTest {
    private static final String INTERNAL_TOKEN = "collector-chat-internal-test-secret-32chars";

    @Autowired MockMvc mockMvc;
    @Autowired ChatConversationRepository conversations;
    @Autowired ChatMessageRepository messages;
    @Autowired ModerationEventRepository moderationEvents;

    @MockitoBean
    CatalogueParticipantsClient catalogue;

    @BeforeEach
    void nettoyer() {
        messages.deleteAll();
        moderationEvents.deleteAll();
        conversations.deleteAll();
    }

    @Test
    void leTokenCsrfEstInitialiseSansAuthentificationEtMisEnCookie() throws Exception {
        mockMvc.perform(get("/chat/csrf"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", containsString("no-store")))
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie()
                        .exists("XSRF-TOKEN"))
                .andExpect(result -> {
                    Cookie cookie = result.getResponse().getCookie("XSRF-TOKEN");
                    assertTrue(cookie != null && cookie.isHttpOnly(),
                            "Le cookie CSRF doit rester inaccessible au JavaScript");
                });
    }

    @Test
    void uneMutationAuthentifieeExigeUnTokenCsrf() throws Exception {
        UUID buyerId = UUID.randomUUID();
        mockMvc.perform(post("/chat/conversations")
                        .with(user(buyerId, "ACHETEUR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/chat/conversations")
                        .with(user(buyerId, "ACHETEUR"))
                        .with(csrfToken("cookie-token", "different-header-token"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/chat/conversations")
                        .with(user(buyerId, "ACHETEUR"))
                        .with(csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void toutesLesRoutesPriveesExigentUnJwt() throws Exception {
        mockMvc.perform(get("/chat/conversations")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/chat/unread-count")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/chat/conversations")
                        .with(csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"articleId\":\"" + UUID.randomUUID() + "\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void seulUnAcheteurPeutOuvrirEtLeVendeurVientDuCatalogue() throws Exception {
        UUID articleId = UUID.randomUUID();
        UUID buyerId = UUID.randomUUID();
        UUID sellerId = UUID.randomUUID();
        when(catalogue.participants(articleId))
                .thenReturn(new ArticleParticipants(articleId, sellerId, "Figurine de collection"));

        mockMvc.perform(post("/chat/conversations")
                        .with(user(sellerId, "VENDEUR"))
                        .with(csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"articleId\":\"" + articleId + "\"}"))
                .andExpect(status().isForbidden());

        String response = mockMvc.perform(post("/chat/conversations")
                        .with(user(buyerId, "ACHETEUR"))
                        .with(csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        // Aucun sellerId n'est accepté dans le contrat HTTP.
                        .content("{\"articleId\":\"" + articleId + "\"}"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Cache-Control", containsString("no-store")))
                .andExpect(jsonPath("$.articleTitle").value("Figurine de collection"))
                .andExpect(jsonPath("$.currentUserIsSeller").value(false))
                .andExpect(jsonPath("$.sellerId").doesNotExist())
                .andReturn().getResponse().getContentAsString();

        String conversationId = com.jayway.jsonpath.JsonPath.read(response, "$.id");
        assertEquals(1, conversations.count());

        mockMvc.perform(get("/chat/conversations").with(user(buyerId, "ACHETEUR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(conversationId));
    }

    @Test
    void conversationEtMessagesSontReservesAuxDeuxParticipantsEtLesNonLusSontComptes() throws Exception {
        UUID articleId = UUID.randomUUID();
        UUID buyerId = UUID.randomUUID();
        UUID sellerId = UUID.randomUUID();
        when(catalogue.participants(articleId))
                .thenReturn(new ArticleParticipants(articleId, sellerId, "Vinyle rare"));
        String conversationId = ouvrir(buyerId, articleId);

        mockMvc.perform(post("/chat/conversations/" + conversationId + "/messages")
                        .with(user(buyerId, "ACHETEUR"))
                        .with(csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"Bonjour, l'article est-il toujours disponible ?\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accepted").value(true))
                .andExpect(jsonPath("$.message.mine").value(true));

        mockMvc.perform(get("/chat/unread-count").with(user(sellerId, "VENDEUR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(1));

        mockMvc.perform(get("/chat/conversations/" + conversationId + "/messages")
                        .with(user(sellerId, "VENDEUR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.messages[0].content")
                        .value("Bonjour, l'article est-il toujours disponible ?"))
                .andExpect(jsonPath("$.messages[0].mine").value(false));

        mockMvc.perform(get("/chat/unread-count").with(user(sellerId, "VENDEUR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(0));

        UUID attackerId = UUID.randomUUID();
        mockMvc.perform(get("/chat/conversations/" + conversationId + "/messages")
                        .with(user(attackerId, "ACHETEUR")))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/chat/conversations/" + conversationId + "/messages")
                        .with(user(attackerId, "ACHETEUR"))
                        .with(csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"message frauduleux\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void coordonneesSontBloqueesEtSeuleLaTraceDeModerationEstConservee() throws Exception {
        UUID articleId = UUID.randomUUID();
        UUID buyerId = UUID.randomUUID();
        UUID sellerId = UUID.randomUUID();
        when(catalogue.participants(articleId))
                .thenReturn(new ArticleParticipants(articleId, sellerId, "Baskets"));
        String conversationId = ouvrir(buyerId, articleId);
        String forbidden = "Contactez-moi au julie [at] exemple [dot] fr ou 06 12 34 56 78";

        mockMvc.perform(post("/chat/conversations/" + conversationId + "/messages")
                        .with(user(buyerId, "ACHETEUR"))
                        .with(csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"" + forbidden + "\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.accepted").value(false))
                .andExpect(jsonPath("$.warning").exists())
                .andExpect(jsonPath("$.detectedTypes", org.hamcrest.Matchers.hasItems("EMAIL", "PHONE")));

        assertEquals(0, messages.count(), "Le message refusé ne doit jamais être persisté.");
        assertEquals(2, moderationEvents.count(), "Une trace par type détecté, sans contenu.");
        assertTrue(moderationEvents.findAll().stream()
                .noneMatch(event -> event.getDetectedType().contains(forbidden)));
    }

    private String ouvrir(UUID buyerId, UUID articleId) throws Exception {
        String body = mockMvc.perform(post("/chat/conversations")
                        .with(user(buyerId, "ACHETEUR"))
                        .with(csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"articleId\":\"" + articleId + "\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return com.jayway.jsonpath.JsonPath.read(body, "$.id");
    }

    private static RequestPostProcessor csrfToken() {
        return csrfToken("test-csrf-token", "test-csrf-token");
    }

    private static RequestPostProcessor csrfToken(String cookieValue, String headerValue) {
        return request -> {
            request.setCookies(new Cookie("XSRF-TOKEN", cookieValue));
            request.addHeader("X-XSRF-TOKEN", headerValue);
            return request;
        };
    }

    /**
     * Crée l'authentification JWT Keycloak sans le JwtRequestPostProcessor de Spring Security Test,
     * qui désactive le filtre CSRF dans les requêtes MockMvc.
     */
    private static RequestPostProcessor user(UUID id, String... roles) {
        Jwt token = Jwt.withTokenValue("test-access-token")
                .header("alg", "none")
                .subject(id.toString())
                .claim("realm_access", Map.of("roles", List.of(roles)))
                .build();
        JwtAuthenticationToken jwtAuthentication = new JwtAuthenticationToken(
                token, new KeycloakRoleConverter().convert(token));
        return authentication(jwtAuthentication);
    }
}
