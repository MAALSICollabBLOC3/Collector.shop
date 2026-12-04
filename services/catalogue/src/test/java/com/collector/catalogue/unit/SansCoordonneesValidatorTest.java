package com.collector.catalogue.unit;

import com.collector.catalogue.dto.SansCoordonneesValidator;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class SansCoordonneesValidatorTest {

    private final SansCoordonneesValidator validateur = new SansCoordonneesValidator();

    @ParameterizedTest
    @ValueSource(strings = {
            "Nike Air Jordan 1 Chicago, taille 42",
            "Faucon Millenium LEGO 75192, 7541 pièces, boîte d'origine",
            "Vinyle 33 tours de 1977, pochette en très bon état",
            "Prix : 1 200 €, remise en main propre possible"
    })
    void unTexteSansCoordonneesEstAccepte(String texte) {
        assertThat(validateur.isValid(texte, null)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Contactez-moi : julie.durand@mail.fr",
            "écrivez à julie (at) mail.fr",
            "Appelez le 06 12 34 56 78",
            "tel 0612345678",
            "WhatsApp +33612345678",
            "mon numéro : 06.12.34.56.78",
            "mon numéro : 06-12-34-56-78",
            "plus de photos sur https://exemple.com/annonce",
            "voir www.exemple.com"
    })
    void unTexteAvecDesCoordonneesEstRefuse(String texte) {
        assertThat(validateur.isValid(texte, null)).isFalse();
    }

    @org.junit.jupiter.api.Test
    void unTexteTresLongEstAnalyseRapidement() {
        // Protection contre le déni de service par expression régulière (ReDoS) :
        // un texte piégé de 200 000 caractères doit être analysé en moins d'une seconde.
        String piege = "a.".repeat(50_000) + "1 ".repeat(50_000);
        org.junit.jupiter.api.Assertions.assertTimeoutPreemptively(java.time.Duration.ofSeconds(1),
                () -> validateur.isValid(piege, null));
    }

    @org.junit.jupiter.api.Test
    void uneValeurAbsenteEstLaisseeANotBlank() {
        assertThat(validateur.isValid(null, null)).isTrue();
    }
}
