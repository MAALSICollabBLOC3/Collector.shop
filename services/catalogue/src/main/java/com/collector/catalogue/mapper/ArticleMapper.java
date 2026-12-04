package com.collector.catalogue.mapper;

import com.collector.catalogue.dto.ArticleResponse;
import com.collector.catalogue.dto.CategorieResponse;
import com.collector.catalogue.dto.PageResponse;
import com.collector.catalogue.model.Article;
import com.collector.catalogue.model.Categorie;
import org.springframework.data.domain.Page;

import java.util.Map;
import java.util.UUID;

public final class ArticleMapper {

    private ArticleMapper() {
    }

    /** @param vendeurPseudo pseudo du vendeur, ou null s'il n'est pas encore connu */
    public static ArticleResponse versReponse(Article article, String vendeurPseudo) {
        return new ArticleResponse(
                article.getId(),
                article.getTitre(),
                article.getDescription(),
                article.getPrixCentimes(),
                article.getCategorie().getCode(),
                article.getCategorie().getLibelle(),
                vendeurPseudo,
                article.getEtat(),
                article.getStatut(),
                article.getCreeLe(),
                article.getModifieLe());
    }

    public static CategorieResponse versReponse(Categorie categorie) {
        return new CategorieResponse(categorie.getCode(), categorie.getLibelle());
    }

    /** @param pseudos pseudo de chaque vendeur connu, par identifiant */
    public static PageResponse<ArticleResponse> versPage(Page<Article> page, Map<UUID, String> pseudos) {
        return new PageResponse<>(
                page.getContent().stream()
                        .map(article -> versReponse(article, pseudos.get(article.getVendeurId())))
                        .toList(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages());
    }
}
