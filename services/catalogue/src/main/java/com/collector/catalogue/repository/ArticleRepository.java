package com.collector.catalogue.repository;

import com.collector.catalogue.model.Article;
import com.collector.catalogue.model.StatutArticle;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Set;
import java.util.UUID;

public interface ArticleRepository extends JpaRepository<Article, UUID> {

    // EntityGraph : la catégorie est chargée dans la même requête (pas de N+1)
    @EntityGraph(attributePaths = "categorie")
    Page<Article> findByStatut(StatutArticle statut, Pageable pageable);

    @EntityGraph(attributePaths = "categorie")
    Page<Article> findByStatutAndCategorieCode(StatutArticle statut, String categorie, Pageable pageable);

    @EntityGraph(attributePaths = "categorie")
    Page<Article> findByStatutAndCategorieCodeIn(StatutArticle statut, Set<String> categories, Pageable pageable);

    @EntityGraph(attributePaths = "categorie")
    List<Article> findByVendeurIdOrderByCreeLeDesc(UUID vendeurId);
}
