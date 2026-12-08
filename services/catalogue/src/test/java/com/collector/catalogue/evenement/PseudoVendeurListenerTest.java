package com.collector.catalogue.evenement;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/** Le listener ne transmet au service que des événements complets et conformes aux limites du pseudo. */
class PseudoVendeurListenerTest {

    private static final UUID ID = UUID.fromString("00000000-0000-0000-0000-000000000001");

    private final PseudoVendeurService service = mock(PseudoVendeurService.class);
    private final PseudoVendeurListener listener = new PseudoVendeurListener(JsonMapper.builder().build(), service);

    @Test
    void unEvenementValideEstApplique() {
        listener.recevoir("""
                {"clientId": "%s", "pseudo": "julie", "modifieLe": "2026-12-08T10:00:00Z"}""".formatted(ID));

        verify(service).appliquer(new PseudoVendeurModifie(ID, "julie", Instant.parse("2026-12-08T10:00:00Z")));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"pseudo\": \"julie\", \"modifieLe\": \"2026-12-08T10:00:00Z\"}",
            "{\"clientId\": \"00000000-0000-0000-0000-000000000001\", \"modifieLe\": \"2026-12-08T10:00:00Z\"}",
            "{\"clientId\": \"00000000-0000-0000-0000-000000000001\", \"pseudo\": \"  \", \"modifieLe\": \"2026-12-08T10:00:00Z\"}",
            "{\"clientId\": \"00000000-0000-0000-0000-000000000001\", \"pseudo\": \"julie\"}",
            "{\"clientId\": \"00000000-0000-0000-0000-000000000001\", \"pseudo\": \"un-pseudo-beaucoup-trop-long-pour-la-colonne\", \"modifieLe\": \"2026-12-08T10:00:00Z\"}"
    })
    void unEvenementIncompletOuTropLongEstIgnore(String message) {
        listener.recevoir(message);

        verify(service, never()).appliquer(any());
    }

    @Test
    void unJsonIllisibleEstRejetePourLeGestionnaireDErreurs() {
        assertThatThrownBy(() -> listener.recevoir("pas du json")).isInstanceOf(JacksonException.class);
        verify(service, never()).appliquer(any());
    }

    @Test
    void leGestionnaireDErreursEstConfigure() {
        assertThat(new KafkaConsumerConfig().kafkaErrorHandler()).isNotNull();
    }
}
