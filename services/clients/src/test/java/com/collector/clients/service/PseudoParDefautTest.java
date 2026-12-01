package com.collector.clients.service;

import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class PseudoParDefautTest {

    /** Même règle que ModifierProfilRequest : le pseudo par défaut doit pouvoir être renvoyé tel quel. */
    private static final String REGLE_PSEUDO = "^(?!.*\\d{6})[A-Za-z0-9_-]{3,30}$";

    @RepeatedTest(50)
    void pseudoParDefautRespecteLaRegleDesPseudos() {
        assertThat(ClientService.pseudoParDefaut(UUID.randomUUID())).matches(REGLE_PSEUDO);
    }

    @Test
    void pseudoParDefautEstStablePourUnMemeClient() {
        UUID id = UUID.randomUUID();
        assertThat(ClientService.pseudoParDefaut(id)).isEqualTo(ClientService.pseudoParDefaut(id));
    }
}
