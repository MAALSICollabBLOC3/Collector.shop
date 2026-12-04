package com.collector.clients.evenement;

import com.collector.clients.TestcontainersConfiguration;
import com.collector.clients.config.KeycloakRoleConverter;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.kafka.autoconfigure.KafkaConnectionDetails;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.IllegalTransactionStateException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Parcours complet : modification du profil → outbox (PostgreSQL) → publication sur un vrai
 * Kafka (Testcontainers) → message lu sur le topic « clients.profils ».
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class EvenementsProfilTest {

    private static final Duration ATTENTE_MAX = Duration.ofSeconds(20);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private KafkaConnectionDetails kafka;

    @Autowired
    private EvenementSortantRepository outbox;

    @Autowired
    private Outbox outboxService;

    @Autowired
    private JsonMapper json;

    private KafkaConsumer<String, String> consommateur;

    @BeforeEach
    void abonnement() {
        consommateur = new KafkaConsumer<>(Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, String.join(",", kafka.getBootstrapServers()),
                ConsumerConfig.GROUP_ID_CONFIG, "test-" + UUID.randomUUID(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest",
                ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class,
                ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class));
        consommateur.subscribe(List.of(ProfilMisAJour.TOPIC));
    }

    @AfterEach
    void fermeture() {
        consommateur.close();
    }

    @Test
    void laCreationPuisLeChangementDePseudoSontPubliesDansLOrdre() throws Exception {
        UUID id = UUID.randomUUID();
        mockMvc.perform(get("/clients/me").with(acheteur(id))).andExpect(status().isOk());
        modifierPseudo(id, "nouveau-pseudo-" + lettres());

        List<JsonNode> evenements = attendreEvenements(id, 2);

        assertThat(evenements.get(0).get("pseudo").asString()).startsWith("collector-");
        assertThat(evenements.get(1).get("pseudo").asString()).startsWith("nouveau-pseudo-");
        assertThat(evenements.get(1).get("clientId").asString()).isEqualTo(id.toString());
        // Aucune donnée personnelle dans l'événement : uniquement le pseudo public
        assertThat(evenements.get(1).propertyNames()).containsExactlyInAnyOrder("clientId", "pseudo", "date");
    }

    @Test
    void sansChangementDePseudoAucunEvenementNEstAjoute() throws Exception {
        UUID id = UUID.randomUUID();
        String pseudo = "stable-" + lettres();
        modifierPseudo(id, pseudo); // création + changement de pseudo : 2 événements
        long avant = outbox.count();

        // Même pseudo, seule la langue change
        mockMvc.perform(put("/clients/me").with(acheteur(id))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pseudo\": \"%s\", \"langue\": \"en\"}".formatted(pseudo)))
                .andExpect(status().isOk());

        assertThat(outbox.count()).isEqualTo(avant);
    }

    @Test
    void unPseudoRefuseNePublieRien() throws Exception {
        String pris = "pris-" + lettres();
        modifierPseudo(UUID.randomUUID(), pris);
        UUID id = UUID.randomUUID();
        mockMvc.perform(get("/clients/me").with(acheteur(id))).andExpect(status().isOk());
        long avant = outbox.count();

        mockMvc.perform(put("/clients/me").with(acheteur(id))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pseudo\": \"%s\", \"langue\": \"fr\"}".formatted(pris)))
                .andExpect(status().isConflict());

        // Transaction annulée : ni pseudo, ni événement
        assertThat(outbox.count()).isEqualTo(avant);
    }

    @Test
    void lOutboxRefuseDEcrireHorsDUneTransactionMetier() {
        ProfilMisAJour evenement = new ProfilMisAJour(UUID.randomUUID(), "isole", Instant.now());

        assertThatThrownBy(() -> outboxService.profilMisAJour(evenement))
                .isInstanceOf(IllegalTransactionStateException.class);
    }

    private void modifierPseudo(UUID id, String pseudo) throws Exception {
        mockMvc.perform(put("/clients/me").with(acheteur(id))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pseudo\": \"%s\", \"langue\": \"fr\"}".formatted(pseudo)))
                .andExpect(status().isOk());
    }

    /** Lit le topic jusqu'à trouver {@code nombre} événements de cette personne (clé = son id). */
    private List<JsonNode> attendreEvenements(UUID id, int nombre) {
        List<JsonNode> trouves = new ArrayList<>();
        Instant limite = Instant.now().plus(ATTENTE_MAX);
        while (trouves.size() < nombre && Instant.now().isBefore(limite)) {
            for (ConsumerRecord<String, String> message : consommateur.poll(Duration.ofMillis(500))) {
                if (id.toString().equals(message.key())) {
                    trouves.add(json.readTree(message.value()));
                }
            }
        }
        assertThat(trouves).as("événements reçus pour %s", id).hasSize(nombre);
        return trouves;
    }

    /** Suffixe aléatoire en lettres (un pseudo ne peut pas contenir 6 chiffres d'affilée). */
    private static String lettres() {
        return UUID.randomUUID().toString().replaceAll("[^a-f]", "").substring(0, 6);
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
