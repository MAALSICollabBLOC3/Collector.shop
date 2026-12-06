package com.collector.chat.service;

import com.collector.chat.domain.PiiType;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PiiDetectorTest {
    private final PiiDetector detector = new PiiDetector();

    @Test
    void detecteUneAdresseEmailStandard() {
        assertEquals(Set.of(PiiType.EMAIL), detector.detect("Écris-moi à julie.martin@example.fr"));
    }

    @Test
    void detecteLesEmailsObfusquesAvecAtEtDot() {
        assertTrue(detector.detect("julie [at] example [dot] fr").contains(PiiType.EMAIL));
        assertTrue(detector.detect("julie arobase example point fr").contains(PiiType.EMAIL));
    }

    @Test
    void detecteLesNumerosFrancaisEtInternationauxAvecSeparateurs() {
        assertTrue(detector.detect("Mon numéro : 06 12 34 56 78").contains(PiiType.PHONE));
        assertTrue(detector.detect("Appelez-moi au +33 (0)6-12-34-56-78").contains(PiiType.PHONE));
        assertTrue(detector.detect("06.12.34.56.78").contains(PiiType.PHONE));
    }

    @Test
    void detecteUnNumeroEcritEnLettres() {
        assertTrue(detector.detect("zéro six douze trois quatre cinq six sept huit neuf")
                .contains(PiiType.PHONE));
    }

    @Test
    void detecteUnNumeroDitAvecDesTiretsEtDesNombresComposes() {
        assertTrue(detector.detect("zéro-six-douze-trois-quatre-cinq-six-sept-huit-neuf")
                .contains(PiiType.PHONE));
        assertTrue(detector.detect("un deux trois quatre cinq six sept huit neuf")
                .contains(PiiType.PHONE));
    }

    @Test
    void traiteUneSequenceTresLongueSansDebordementDePile() {
        String sequence = "dix-sept ".repeat(1500);
        assertTrue(detector.detect(sequence).isEmpty(), "Une séquence bien trop longue ne doit pas être classée comme un numéro valide.");
    }

    @Test
    void neReconstruitPasDesMotsSeparesParUnSeparateurNonAutorise() {
        String sequence = "dix-sept;".repeat(150);
        assertTrue(detector.detect(sequence).isEmpty());
    }

    @Test
    void neBloquePasUnMessageSansCoordonnees() {
        assertTrue(detector.detect("Bonjour, l'article est disponible. Le prix est de 189,90 euros.")
                .isEmpty());
    }

    @Test
    void detecteEmailEtTelephoneDansLeMemeMessage() {
        assertEquals(Set.of(PiiType.EMAIL, PiiType.PHONE),
                detector.detect("julie[at]example[dot]fr ou 06 12 34 56 78"));
    }
}
