package com.collector.catalogue.service;

import com.collector.catalogue.dto.ArticleRequest;
import com.collector.catalogue.dto.ChatArticleParticipantsResponse;
import com.collector.catalogue.dto.ArticleResponse;
import com.collector.catalogue.dto.CategorieResponse;
import com.collector.catalogue.dto.PageResponse;
import com.collector.catalogue.exception.ArticleIntrouvableException;
import com.collector.catalogue.exception.CategorieInconnueException;
import com.collector.catalogue.exception.PasVotreArticleException;
import com.collector.catalogue.mapper.ArticleMapper;
import com.collector.catalogue.model.Article;
import com.collector.catalogue.model.Categorie;
import com.collector.catalogue.model.StatutArticle;
import com.collector.catalogue.model.Vendeur;
import com.collector.catalogue.repository.ArticleRepository;
import com.collector.catalogue.repository.CategorieRepository;
import com.collector.catalogue.repository.VendeurRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class CatalogueService {

    /** Taille maximale d'une page : protège la base contre les demandes démesurées. */
    static final int TAILLE_MAX = 50;

    private final ArticleRepository articles;
    private final CategorieRepository categories;
    private final VendeurRepository vendeurs;

    public CatalogueService(ArticleRepository articles, CategorieRepository categories,
                            VendeurRepository vendeurs) {
        this.articles = articles;
        this.categories = categories;
        this.vendeurs = vendeurs;
    }

    public List<CategorieResponse> categories() {
        return categories.findAllByOrderByOrdre().stream().map(ArticleMapper::versReponse).toList();
    }

    /** Articles en vente, du plus récent au plus ancien, éventuellement d'une seule catégorie. */
    public PageResponse<ArticleResponse> articlesEnVente(String categorie, int page, int taille) {
        PageRequest pagination = PageRequest.of(Math.max(page, 0), Math.clamp(taille, 1, TAILLE_MAX),
                Sort.by(Sort.Direction.DESC, "creeLe"));
        Page<Article> resultat = (categorie == null || categorie.isBlank())
                ? articles.findByStatut(StatutArticle.EN_VENTE, pagination)
                : articles.findByStatutAndCategorieCode(StatutArticle.EN_VENTE, categorie, pagination);
        return ArticleMapper.versPage(resultat);
    }

    /** Un article retiré n'est plus visible du public. */
    /** Endpoint strictement interne : le vendeur n'est jamais ajouté aux DTO publics. */
    public ChatArticleParticipantsResponse participantsPourChat(UUID id) {
        Article article = articles.findById(id)
                .filter(Article::estEnVente)
                .orElseThrow(ArticleIntrouvableException::new);
        return new ChatArticleParticipantsResponse(article.getId(), article.getVendeurId(), article.getTitre());
    }

    public ArticleResponse articleEnVente(UUID id) {
        return articles.findById(id)
                .filter(Article::estEnVente)
                .map(ArticleMapper::versReponse)
                .orElseThrow(ArticleIntrouvableException::new);
    }

    public List<ArticleResponse> articlesDuVendeur(UUID vendeur) {
        return articles.findByVendeurIdOrderByCreeLeDesc(vendeur).stream()
                .map(ArticleMapper::versReponse).toList();
    }

    @Transactional
    public ArticleResponse mettreEnVente(UUID vendeur, ArticleRequest demande) {
        // Pseudo connu grâce aux événements Kafka du service clients ; null s'il n'est pas encore arrivé
        String pseudo = vendeurs.findById(vendeur).map(Vendeur::getPseudo).orElse(null);
        Article article = Article.mettreEnVente(vendeur, pseudo, demande.titre(), demande.description(),
                demande.prixCentimes(), categorie(demande.categorie()), demande.etat());
        return ArticleMapper.versReponse(articles.save(article));
    }

    @Transactional
    public ArticleResponse modifier(UUID vendeur, UUID id, ArticleRequest demande) {
        Article article = articleDuVendeur(vendeur, id);
        article.modifier(demande.titre(), demande.description(), demande.prixCentimes(),
                categorie(demande.categorie()), demande.etat());
        return ArticleMapper.versReponse(article);
    }

    @Transactional
    public void retirer(UUID vendeur, UUID id) {
        articleDuVendeur(vendeur, id).retirer();
    }

    private Article articleDuVendeur(UUID vendeur, UUID id) {
        Article article = articles.findById(id).orElseThrow(ArticleIntrouvableException::new);
        if (!article.appartientA(vendeur)) {
            throw new PasVotreArticleException();
        }
        return article;
    }

    private Categorie categorie(String code) {
        return categories.findById(code).orElseThrow(() -> new CategorieInconnueException(code));
    }
}
