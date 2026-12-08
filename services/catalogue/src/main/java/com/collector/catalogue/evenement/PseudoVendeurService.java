package com.collector.catalogue.evenement;

import com.collector.catalogue.repository.ArticleRepository;
import com.collector.catalogue.repository.VendeurRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Applique un changement de pseudo reçu du service clients. */
@Service
public class PseudoVendeurService {

    private final VendeurRepository vendeurs;
    private final ArticleRepository articles;

    public PseudoVendeurService(VendeurRepository vendeurs, ArticleRepository articles) {
        this.vendeurs = vendeurs;
        this.articles = articles;
    }

    /** Mémorise le pseudo (pour les futurs articles) et le recopie sur les articles existants. */
    @Transactional
    public void appliquer(PseudoVendeurModifie evenement) {
        int enregistre = vendeurs.enregistrerSiPlusRecent(
                evenement.clientId(), evenement.pseudo(), evenement.modifieLe());
        if (enregistre > 0) {
            articles.changerPseudoVendeur(evenement.clientId(), evenement.pseudo());
        }
    }
}
