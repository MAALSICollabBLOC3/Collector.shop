package com.collector.clients.integration;

import com.collector.clients.TestcontainersConfiguration;
import com.collector.clients.config.KeycloakRoleConverter;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Création du profil et changement de pseudo publiés sur Kafka (Kafka réel via Testcontainers). */
@SpringBootTest(properties = "publicite.token-secret=test-key-not-secret-test-key-not-secret")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class PseudoKafkaTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ConsumerFactory<String, String> consumerFactory;

    @Autowired
    private ObjectMapper json;

    @Value("${collector.kafka.topic-pseudos}")
    private String topic;

    private Consumer<String, String> consumer;
    private final List<ConsumerRecord<String, String>> recus = new ArrayList<>();

    @BeforeEach
    void ecouterLeTopic() {
        Properties props = new Properties();
        props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        consumer = consumerFactory.createConsumer("test-" + UUID.randomUUID(), null, null, props);
        consumer.subscribe(List.of(topic));
    }

    @AfterEach
    void fermer() {
        consumer.close();
    }

    @Test
    void laCreationDuProfilPublieLePseudoParDefaut() throws Exception {
        UUID id = UUID.randomUUID();
        mockMvc.perform(get("/clients/me").with(acheteur(id))).andExpect(status().isOk());

        JsonNode evenement = attendreEvenement(id, "collector-");
        assertThat(evenement.get("modifieLe").asString()).isNotBlank();
    }

    @Test
    void unChangementDePseudoEstPublieSansDonneesPersonnelles() throws Exception {
        UUID id = UUID.randomUUID();
        String pseudo = "kafka-" + id.toString().substring(0, 6).replaceAll("[0-9]", "k");
        mockMvc.perform(put("/clients/me").with(acheteur(id))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"pseudo": "%s", "prenom": "Julie", "nom": "Martin", "langue": "fr"}
                                """.formatted(pseudo)))
                .andExpect(status().isOk());

        JsonNode evenement = attendreEvenement(id, pseudo);
        // Contrat minimal : ni email, ni nom, ni prénom ne quittent le service clients
        assertThat(evenement.propertyNames()).containsExactlyInAnyOrder("clientId", "pseudo", "modifieLe");
    }

    @Test
    void modifierLeProfilSansChangerDePseudoNePubliePasDeNouvelEvenement() throws Exception {
        UUID id = UUID.randomUUID();
        String pseudo = "stable-" + id.toString().substring(0, 6).replaceAll("[0-9]", "s");
        String profil = """
                {"pseudo": "%s", "prenom": "%s", "nom": "Martin", "langue": "fr"}
                """;
        mockMvc.perform(put("/clients/me").with(acheteur(id))
                        .contentType(MediaType.APPLICATION_JSON).content(profil.formatted(pseudo, "Julie")))
                .andExpect(status().isOk());
        attendreEvenement(id, pseudo);

        // Même pseudo, autre prénom : rien à publier (le prénom ne quitte jamais le service clients)
        mockMvc.perform(put("/clients/me").with(acheteur(id))
                        .contentType(MediaType.APPLICATION_JSON).content(profil.formatted(pseudo, "Juliette")))
                .andExpect(status().isOk());
        for (int i = 0; i < 4; i++) {
            consumer.poll(Duration.ofMillis(500)).forEach(recus::add);
        }
        // Un événement à la création du profil (pseudo par défaut), un au changement de pseudo
        assertThat(recus.stream().filter(r -> id.toString().equals(r.key()))).hasSize(2);
    }

    /** Attend un événement de ce client dont le pseudo commence par le préfixe donné. */
    private JsonNode attendreEvenement(UUID id, String prefixePseudo) {
        return await().atMost(Duration.ofSeconds(30)).until(() -> {
            consumer.poll(Duration.ofMillis(500)).forEach(recus::add);
            return recus.stream()
                    .filter(r -> id.toString().equals(r.key()))
                    .map(r -> json.readTree(r.value()))
                    .filter(e -> e.get("pseudo").asString().startsWith(prefixePseudo))
                    .findFirst().orElse(null);
        }, e -> e != null);
    }

    private static JwtRequestPostProcessor acheteur(UUID id) {
        return jwt()
                .jwt(j -> j.subject(id.toString())
                        .claim("email", "julie@collector.test")
                        .claim("given_name", "Julie")
                        .claim("family_name", "Durand")
                        .claim("realm_access", Map.of("roles", List.of("ACHETEUR"))))
                .authorities(new KeycloakRoleConverter());
    }
}
