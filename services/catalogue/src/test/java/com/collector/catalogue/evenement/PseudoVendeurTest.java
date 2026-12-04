package com.collector.catalogue.evenement;

import com.collector.catalogue.TestcontainersConfiguration;
import com.collector.catalogue.config.KeycloakRoleConverter;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Pseudo des vendeurs : événements ProfilMisAJour reçus par Kafka (vrai Kafka via
 * Testcontainers) → table vendeur → champ vendeurPseudo de l'API.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class PseudoVendeurTest {

    private static final Duration ATTENTE_MAX = Duration.ofSeconds(30);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private KafkaTemplate<String, String> kafka;

    @Autowired
    private EcouteurProfils ecouteur;

    @Autowired
    private JsonMapper json;

    @Test
    void lePseudoRecuParKafkaApparaitSurLArticle() throws Exception {
        UUID vendeur = UUID.randomUUID();
        String id = mettreEnVente(vendeur);

        // Avant l'événement : pseudo inconnu, l'article reste affichable
        mockMvc.perform(get("/catalogue/articles/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vendeurPseudo").doesNotExist());

        publier(vendeur, "Julie92", Instant.now());

        attendrePseudo(id, "Julie92");
    }

    @Test
    void unMessageInvalideEstIgnoreSansBloquerLesSuivants() throws Exception {
        UUID vendeur = UUID.randomUUID();
        String id = mettreEnVente(vendeur);

        kafka.send(ProfilMisAJour.TOPIC, vendeur.toString(), "{\"test\":\"pas un événement\"}");
        kafka.send(ProfilMisAJour.TOPIC, vendeur.toString(), "ceci n'est pas du JSON");
        publier(vendeur, "ApresLesErreurs", Instant.now());

        attendrePseudo(id, "ApresLesErreurs");
    }

    @Test
    void unEvenementPlusAncienNEcrasePasUnPseudoRecent() throws Exception {
        UUID vendeur = UUID.randomUUID();
        String id = mettreEnVente(vendeur);
        Instant maintenant = Instant.now();

        ecouteur.recevoir(evenement(vendeur, "Recent", maintenant));
        ecouteur.recevoir(evenement(vendeur, "Ancien", maintenant.minusSeconds(60)));

        mockMvc.perform(get("/catalogue/articles/" + id))
                .andExpect(jsonPath("$.vendeurPseudo").value("Recent"));
    }

    @Test
    void lePseudoEstAussiDansMesArticlesEtLaListe() throws Exception {
        UUID vendeur = UUID.randomUUID();
        mettreEnVente(vendeur);
        ecouteur.recevoir(evenement(vendeur, "Vendeuse", Instant.now()));

        mockMvc.perform(get("/catalogue/mes-articles").with(vendeur(vendeur)))
                .andExpect(jsonPath("$[0].vendeurPseudo").value("Vendeuse"));
        mockMvc.perform(get("/catalogue/articles").param("taille", "50"))
                .andExpect(jsonPath("$.contenu[?(@.vendeurPseudo == 'Vendeuse')]").exists());
    }

    @Test
    void lesMessagesIncompletsSontRefuses() {
        UUID vendeur = UUID.randomUUID();
        String trop = "x".repeat(31);

        assertThatThrownBy(() -> ecouteur.recevoir("pas du JSON")).isInstanceOf(MessageInvalideException.class);
        assertThatThrownBy(() -> ecouteur.recevoir("{\"clientId\":\"" + vendeur + "\"}"))
                .isInstanceOf(MessageInvalideException.class);
        assertThatThrownBy(() -> ecouteur.recevoir(evenement(vendeur, trop, Instant.now())))
                .isInstanceOf(MessageInvalideException.class);
        assertThatThrownBy(() -> ecouteur.recevoir(evenement(vendeur, " ", Instant.now())))
                .isInstanceOf(MessageInvalideException.class);
    }

    private void publier(UUID vendeur, String pseudo, Instant date) {
        kafka.send(ProfilMisAJour.TOPIC, vendeur.toString(), evenement(vendeur, pseudo, date));
    }

    private String evenement(UUID vendeur, String pseudo, Instant date) {
        return json.writeValueAsString(new ProfilMisAJour(vendeur, pseudo, date));
    }

    private void attendrePseudo(String idArticle, String attendu) throws Exception {
        Instant limite = Instant.now().plus(ATTENTE_MAX);
        String pseudo = null;
        while (Instant.now().isBefore(limite)) {
            String corps = mockMvc.perform(get("/catalogue/articles/" + idArticle))
                    .andReturn().getResponse().getContentAsString();
            JsonNode valeur = json.readTree(corps).get("vendeurPseudo");
            pseudo = valeur == null || valeur.isNull() ? null : valeur.asString();
            if (attendu.equals(pseudo)) {
                return;
            }
            Thread.sleep(300);
        }
        assertThat(pseudo).as("pseudo affiché sur l'article").isEqualTo(attendu);
    }

    private String mettreEnVente(UUID vendeur) throws Exception {
        String corps = mockMvc.perform(post("/catalogue/articles").with(vendeur(vendeur))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"titre": "Figurine Boba Fett", "description": "Edition vintage, boite d'origine.",
                                 "prixCentimes": 4500, "categorie": "figurines", "etat": "BON"}"""))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(corps).get("id").asString();
    }

    private static JwtRequestPostProcessor vendeur(UUID id) {
        return jwt()
                .jwt(j -> j.subject(id.toString())
                        .claim("realm_access", Map.of("roles", List.of("ACHETEUR", "VENDEUR"))))
                .authorities(new KeycloakRoleConverter());
    }
}
