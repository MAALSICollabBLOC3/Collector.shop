package com.collector.clients.evenement;

import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Une panne Kafka ne doit jamais faire échouer la requête : le pseudo est déjà enregistré en base. */
class PseudoKafkaPublisherTest {

    private static final String TOPIC = "clients.pseudo.v1";

    @SuppressWarnings("unchecked")
    private final KafkaTemplate<String, String> kafka = mock(KafkaTemplate.class);
    private final PseudoKafkaPublisher publisher = new PseudoKafkaPublisher(kafka, JsonMapper.builder().build(), TOPIC);
    private final PseudoClientModifie evenement =
            new PseudoClientModifie(UUID.randomUUID(), "julie", Instant.parse("2026-12-08T10:00:00Z"));

    @Test
    void publieLeJsonAvecLIdDuClientCommeCle() {
        when(kafka.send(anyString(), anyString(), anyString()))
                .thenReturn(CompletableFuture.completedFuture(mock(SendResult.class)));

        publisher.publier(evenement);

        verify(kafka).send(eq(TOPIC), eq(evenement.clientId().toString()), argThat(json ->
                json.contains("\"pseudo\":\"julie\"") && json.contains(evenement.clientId().toString())));
    }

    @Test
    void unEchecAsynchroneEstJournaliseSansExceptionPropagee() {
        when(kafka.send(anyString(), anyString(), anyString()))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("broker absent")));

        assertThatCode(() -> publisher.publier(evenement)).doesNotThrowAnyException();
    }

    @Test
    void unEchecImmediatEstJournaliseSansExceptionPropagee() {
        when(kafka.send(anyString(), anyString(), any(String.class)))
                .thenThrow(new IllegalStateException("métadonnées indisponibles"));

        assertThatCode(() -> publisher.publier(evenement)).doesNotThrowAnyException();
    }
}
