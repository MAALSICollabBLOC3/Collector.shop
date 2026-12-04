package com.collector.catalogue.controller;

import com.collector.catalogue.dto.ArticleRequest;
import com.collector.catalogue.dto.ArticleResponse;
import com.collector.catalogue.dto.CategorieResponse;
import com.collector.catalogue.dto.PageResponse;
import com.collector.catalogue.service.CatalogueService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;
import java.util.UUID;

/**
 * Consultation publique du catalogue, gestion de ses articles par le vendeur.
 * Les droits sont vérifiés dans SecurityConfig ; la propriété d'un article
 * (seul son vendeur le modifie) est vérifiée par le service.
 */
@RestController
@RequestMapping("/catalogue")
public class CatalogueController {

    private final CatalogueService catalogue;

    public CatalogueController(CatalogueService catalogue) {
        this.catalogue = catalogue;
    }

    // ----- Public (sans compte) ------------------------------------------------

    @GetMapping("/categories")
    public List<CategorieResponse> categories() {
        return catalogue.categories();
    }

    @GetMapping("/articles")
    public PageResponse<ArticleResponse> articles(@RequestParam(required = false) String categorie,
                                                  @RequestParam(defaultValue = "0") int page,
                                                  @RequestParam(defaultValue = "20") int taille) {
        return catalogue.articlesEnVente(categorie, page, taille);
    }

    @GetMapping("/articles/{id}")
    public ArticleResponse article(@PathVariable UUID id) {
        return catalogue.articleEnVente(id);
    }

    // ----- Vendeur ---------------------------------------------------------------

    @GetMapping("/mes-articles")
    public List<ArticleResponse> mesArticles(JwtAuthenticationToken authentification) {
        return catalogue.articlesDuVendeur(vendeur(authentification));
    }

    @PostMapping("/articles")
    public ResponseEntity<ArticleResponse> mettreEnVente(JwtAuthenticationToken authentification,
                                                         @Valid @RequestBody ArticleRequest demande) {
        ArticleResponse article = catalogue.mettreEnVente(vendeur(authentification), demande);
        return ResponseEntity.created(URI.create("/catalogue/articles/" + article.id())).body(article);
    }

    @PutMapping("/articles/{id}")
    public ArticleResponse modifier(JwtAuthenticationToken authentification, @PathVariable UUID id,
                                    @Valid @RequestBody ArticleRequest demande) {
        return catalogue.modifier(vendeur(authentification), id, demande);
    }

    @DeleteMapping("/articles/{id}")
    public ResponseEntity<Void> retirer(JwtAuthenticationToken authentification, @PathVariable UUID id) {
        catalogue.retirer(vendeur(authentification), id);
        return ResponseEntity.noContent().build();
    }

    private static UUID vendeur(JwtAuthenticationToken authentification) {
        return UUID.fromString(authentification.getToken().getSubject());
    }
}
