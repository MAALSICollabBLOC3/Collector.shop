package com.collector.catalogue.mapper;

import com.collector.catalogue.dto.ArticleResponse;
import com.collector.catalogue.dto.CategorieResponse;
import com.collector.catalogue.dto.PageResponse;
import com.collector.catalogue.model.Article;
import com.collector.catalogue.model.Categorie;
import org.springframework.data.domain.Page;

public final class ArticleMapper {

    private ArticleMapper() {
    }

    public static ArticleResponse versReponse(Article article) {
        return new ArticleResponse(
                article.getId(),
                article.getTitre(),
                article.getDescription(),
                article.getPrixCentimes(),
                article.getCategorie().getCode(),
                article.getCategorie().getLibelle(),
                article.getVendeurPseudo(),
                article.getEtat(),
                article.getStatut(),
                article.getCreeLe(),
                article.getModifieLe());
    }

    public static CategorieResponse versReponse(Categorie categorie) {
        return new CategorieResponse(categorie.getCode(), categorie.getLibelle());
    }

    public static PageResponse<ArticleResponse> versPage(Page<Article> page) {
        return new PageResponse<>(
                page.getContent().stream().map(ArticleMapper::versReponse).toList(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages());
    }
}
