package com.collector.clients.evenement;

import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Comportement du publicateur quand Kafka répond ou non (Kafka simulé). */
class PublicateurEvenementsTest {

    @SuppressWarnings("unchecked")
    private final KafkaTemplate<String, String> kafka = mock(KafkaTemplate.class);
    private final EvenementSortantRepository repository = mock(EvenementSortantRepository.class);
    private final PublicateurEvenements publicateur = new PublicateurEvenements(repository, kafka, 1000);

    private final EvenementSortant premier = new EvenementSortant("clients.profils", "a", "{}");
    private final EvenementSortant second = new EvenementSortant("clients.profils", "b", "{}");

    @Test
    void lesEvenementsPubliesSontMarquesEnvoyes() {
        when(repository.verrouillerEnAttente(anyInt())).thenReturn(List.of(premier, second));
        when(kafka.send(any(ProducerRecord.class))).thenReturn(succes());

        assertThat(publicateur.publierEnAttente()).isEqualTo(2);
        assertThat(premier.getEnvoyeLe()).isNotNull();
        assertThat(second.getEnvoyeLe()).isNotNull();
    }

    @Test
    void kafkaIndisponibleLesEvenementsRestentEnAttenteDansLOrdre() {
        when(repository.verrouillerEnAttente(anyInt())).thenReturn(List.of(premier, second));
        when(kafka.send(any(ProducerRecord.class)))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("broker arrêté")));

        assertThat(publicateur.publierEnAttente()).isZero();
        // Le premier est noté en échec, le second n'est même pas tenté (ordre conservé)
        assertThat(premier.getEnvoyeLe()).isNull();
        assertThat(premier.getTentatives()).isEqualTo(1);
        assertThat(second.getTentatives()).isZero();
        verify(kafka, times(1)).send(any(ProducerRecord.class));
    }

    @Test
    void lesEvenementsPubliesDepuisPlusDeSeptJoursSontPurges() {
        when(repository.supprimerEnvoyesAvant(any(Instant.class))).thenReturn(3);

        publicateur.purgerEnvoyes();

        verify(repository).supprimerEnvoyesAvant(any(Instant.class));
    }

    private static CompletableFuture<SendResult<String, String>> succes() {
        return CompletableFuture.completedFuture(null);
    }
}
