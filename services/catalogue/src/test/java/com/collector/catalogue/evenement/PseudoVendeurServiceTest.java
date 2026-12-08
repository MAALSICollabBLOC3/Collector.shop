package com.collector.catalogue.evenement;

import com.collector.catalogue.repository.ArticleRepository;
import com.collector.catalogue.repository.VendeurRepository;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PseudoVendeurServiceTest {

    private final VendeurRepository vendeurs = mock(VendeurRepository.class);
    private final ArticleRepository articles = mock(ArticleRepository.class);
    private final PseudoVendeurService service = new PseudoVendeurService(vendeurs, articles);
    private final PseudoVendeurModifie evenement =
            new PseudoVendeurModifie(UUID.randomUUID(), "julie", Instant.parse("2026-12-08T10:00:00Z"));

    @Test
    void unPseudoPlusRecentEstRecopieSurLesArticles() {
        when(vendeurs.enregistrerSiPlusRecent(evenement.clientId(), "julie", evenement.modifieLe())).thenReturn(1);

        service.appliquer(evenement);

        verify(articles).changerPseudoVendeur(evenement.clientId(), "julie");
    }

    @Test
    void unEvenementPerimeNeModifiePasLesArticles() {
        when(vendeurs.enregistrerSiPlusRecent(any(), any(), any())).thenReturn(0);

        service.appliquer(evenement);

        verify(articles, never()).changerPseudoVendeur(any(), any());
    }
}
