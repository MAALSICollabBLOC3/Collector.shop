package com.collector.catalogue.integration;

import com.collector.catalogue.TestcontainersConfiguration;
import com.collector.catalogue.config.KeycloakRoleConverter;
import com.jayway.jsonpath.JsonPath;
import org.apache.kafka.clients.admin.NewTopic;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.awaitility.Awaitility.await;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Le pseudo du vendeur arrive par Kafka (topic du service clients) et s'affiche sur ses articles.
 * Kafka et PostgreSQL réels via Testcontainers ; les événements sont envoyés comme le ferait clients.
 */
@SpringBootTest(properties = {
        "publicite.token-secret=test-key-not-secret-test-key-not-secret",
        "publicite.partenaire.id=site-demo",
        "publicite.partenaire.api-key=partner-test-key-not-secret-partner-key",
        "publicite.frontend-url=http://localhost:4200",
        "chat.internal-token=collector-chat-internal-test-secret-32chars"
})
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, PseudoVendeurKafkaTest.Topic.class})
class PseudoVendeurKafkaTest {

    private static final Duration ATTENTE = Duration.ofSeconds(30);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private KafkaTemplate<String, String> kafka;

    @Value("${collector.kafka.topic-pseudos}")
    private String topic;

    @Test
    void unArticleCreeApresReceptionDuPseudoLAfficheTout() throws Exception {
        UUID vendeur = UUID.randomUUID();
        publierPseudo(vendeur, "marie-collection", Instant.now());
        attendrePseudoConnu(vendeur, "marie-collection");

        mockMvc.perform(post("/catalogue/articles").with(vendeur(vendeur))
                        .contentType(MediaType.APPLICATION_JSON).content(article("Vinyle Daft Punk")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.vendeurPseudo").value("marie-collection"));
    }

    @Test
    void unChangementDePseudoEstRecopieSurLesArticlesExistants() throws Exception {
        UUID vendeur = UUID.randomUUID();
        // Article créé avant que le catalogue ne connaisse le pseudo : affiché sans pseudo
        String id = mettreEnVente(vendeur, "Figurine Goldorak");
        mockMvc.perform(get("/catalogue/articles/" + id))
                .andExpect(jsonPath("$.vendeurPseudo").doesNotExist());

        publierPseudo(vendeur, "ancien-pseudo", Instant.now());
        attendrePseudoArticle(id, "ancien-pseudo");

        publierPseudo(vendeur, "nouveau-pseudo", Instant.now().plusSeconds(1));
        attendrePseudoArticle(id, "nouveau-pseudo");
    }

    @Test
    void unEvenementPlusAncienArriveEnRetardEstIgnore() throws Exception {
        UUID vendeur = UUID.randomUUID();
        Instant maintenant = Instant.now();
        String id = mettreEnVente(vendeur, "Carte Pikachu");

        publierPseudo(vendeur, "pseudo-recent", maintenant);
        attendrePseudoArticle(id, "pseudo-recent");

        publierPseudo(vendeur, "pseudo-perime", maintenant.minusSeconds(60));
        // Marqueur publié après l'événement périmé : une fois traité, le périmé l'a été aussi
        UUID temoin = UUID.randomUUID();
        publierPseudo(temoin, "temoin", maintenant);
        attendrePseudoConnu(temoin, "temoin");

        mockMvc.perform(get("/catalogue/articles/" + id))
                .andExpect(jsonPath("$.vendeurPseudo").value("pseudo-recent"));
    }

    // ----- Outils ------------------------------------------------------------------

    /** Même JSON que PseudoClientModifie publié par le service clients. */
    private void publierPseudo(UUID clientId, String pseudo, Instant modifieLe) throws Exception {
        String json = """
                {"clientId": "%s", "pseudo": "%s", "modifieLe": "%s"}
                """.formatted(clientId, pseudo, modifieLe);
        kafka.send(topic, clientId.toString(), json).get();
    }

    /** Le catalogue connaît le pseudo quand un nouvel article le porte dès sa création. */
    private void attendrePseudoConnu(UUID vendeur, String pseudo) {
        await().atMost(ATTENTE).untilAsserted(() -> {
            String id = mettreEnVente(vendeur, "Article témoin");
            mockMvc.perform(get("/catalogue/articles/" + id))
                    .andExpect(jsonPath("$.vendeurPseudo").value(pseudo));
        });
    }

    private void attendrePseudoArticle(String id, String pseudo) {
        await().atMost(ATTENTE).untilAsserted(() ->
                mockMvc.perform(get("/catalogue/articles/" + id))
                        .andExpect(jsonPath("$.vendeurPseudo").value(pseudo)));
    }

    private String mettreEnVente(UUID vendeur, String titre) throws Exception {
        String reponse = mockMvc.perform(post("/catalogue/articles").with(vendeur(vendeur))
                        .contentType(MediaType.APPLICATION_JSON).content(article(titre)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(reponse, "$.id");
    }

    private static String article(String titre) {
        return """
                {"titre": "%s", "description": "Objet de collection en très bon état.",
                 "prixCentimes": 2500, "categorie": "vinyles", "etat": "TRES_BON"}
                """.formatted(titre);
    }

    private static JwtRequestPostProcessor vendeur(UUID id) {
        return jwt()
                .jwt(j -> j.subject(id.toString())
                        .claim("realm_access", Map.of("roles", List.of("ACHETEUR", "VENDEUR"))))
                .authorities(new KeycloakRoleConverter());
    }

    /** En production le topic est créé par le service clients ; ici on le crée nous-mêmes. */
    @TestConfiguration(proxyBeanMethods = false)
    static class Topic {
        @Bean
        NewTopic topicPseudos(@Value("${collector.kafka.topic-pseudos}") String nom) {
            return TopicBuilder.name(nom).partitions(3).replicas(1).compact().build();
        }
    }
}
