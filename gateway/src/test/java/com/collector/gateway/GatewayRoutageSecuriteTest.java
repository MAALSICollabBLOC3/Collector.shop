package com.collector.gateway;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.mockJwt;
import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.springSecurity;

/**
 * Vérifie le routage, la sécurité et le CORS de la gateway.
 * Un faux service "clients" (mini serveur HTTP) renvoie le chemin reçu,
 * ce qui permet de vérifier que /api/clients/me arrive bien en /clients/me.
 */
@SpringBootTest
class GatewayRoutageSecuriteTest {

    private static final HttpServer FAUX_SERVICE_CLIENTS = demarrerFauxService();

    @Autowired
    private ApplicationContext contexte;

    private WebTestClient client;

    @DynamicPropertySource
    static void adresseDuFauxService(DynamicPropertyRegistry registry) {
        registry.add("collector.services.clients",
                () -> "http://localhost:" + FAUX_SERVICE_CLIENTS.getAddress().getPort());
        // Le même faux service joue aussi le rôle du catalogue
        registry.add("collector.services.catalogue",
                () -> "http://localhost:" + FAUX_SERVICE_CLIENTS.getAddress().getPort());
    }

    @BeforeEach
    void preparerClient() {
        client = WebTestClient.bindToApplicationContext(contexte)
                .apply(springSecurity())
                .configureClient()
                // URL complète : nécessaire pour que la vérification CORS compare bien les origines
                .baseUrl("http://localhost:8080")
                .build();
    }

    @AfterAll
    static void arreterFauxService() {
        FAUX_SERVICE_CLIENTS.stop(0);
    }

    @Test
    void laSanteEstPublique() {
        client.get().uri("/actuator/health").exchange()
                .expectStatus().isOk();
    }

    @Test
    void sansTokenLaGatewayBloqueAvantLeService() {
        client.get().uri("/api/clients/me").exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    void avecTokenLaRequeteEstRouteeSansLePrefixeApi() {
        // mockJwt() simule l'authentification sans en-tête Authorization réel :
        // la transmission du vrai token au service est vérifiée en test de bout en bout.
        client.mutateWith(mockJwt())
                .get().uri("/api/clients/me").exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.cheminRecu").isEqualTo("/clients/me");
    }

    @Test
    void leCatalogueEstConsultableSansCompte() {
        // Exigence du sujet : consultation du catalogue sans être connecté
        client.get().uri("/api/catalogue/articles").exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.cheminRecu").isEqualTo("/catalogue/articles");
    }

    @Test
    void vendreSurLeCatalogueExigeUnToken() {
        client.post().uri("/api/catalogue/articles").exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    void uneRouteInconnueHorsApiEstRefusee() {
        client.mutateWith(mockJwt())
                .get().uri("/admin/secret").exchange()
                .expectStatus().isForbidden();
    }

    @Test
    void corsAutoriseLeFrontAngular() {
        client.options().uri("/api/clients/me")
                .header(HttpHeaders.ORIGIN, "http://localhost:4200")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, HttpMethod.PUT.name())
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "Authorization, Content-Type")
                .exchange()
                .expectStatus().isOk()
                .expectHeader().valueEquals(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:4200");
    }

    @Test
    void corsRefuseUnSiteInconnu() {
        client.options().uri("/api/clients/me")
                .header(HttpHeaders.ORIGIN, "https://site-malveillant.example")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, HttpMethod.GET.name())
                .exchange()
                .expectStatus().isForbidden()
                .expectHeader().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN);
    }

    private static HttpServer demarrerFauxService() {
        try {
            HttpServer serveur = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            serveur.createContext("/", echange -> {
                boolean avecToken = echange.getRequestHeaders().containsKey("Authorization");
                byte[] corps = """
                        {"cheminRecu": "%s", "authorizationTransmis": %s}
                        """.formatted(echange.getRequestURI().getPath(), avecToken)
                        .getBytes(StandardCharsets.UTF_8);
                echange.getResponseHeaders().add("Content-Type", "application/json");
                echange.sendResponseHeaders(200, corps.length);
                try (OutputStream sortie = echange.getResponseBody()) {
                    sortie.write(corps);
                }
            });
            serveur.start();
            return serveur;
        } catch (IOException e) {
            throw new IllegalStateException("Impossible de démarrer le faux service", e);
        }
    }
}
