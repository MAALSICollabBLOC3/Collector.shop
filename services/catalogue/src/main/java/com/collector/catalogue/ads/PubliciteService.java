package com.collector.catalogue.ads;

import com.collector.catalogue.model.Article;
import com.collector.catalogue.model.StatutArticle;
import com.collector.catalogue.repository.ArticleRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Génère les créations publicitaires à la demande depuis le catalogue.
 * Les articles retirés et l'identité des vendeurs ne sont jamais exposés.
 */
@Service
@Transactional(readOnly = true)
public class PubliciteService {

    private static final int LIMITE_MAX_ANNONCES = 10;

    private final ArticleRepository articles;
    private final JetonAudienceVerifier jetons;
    private final String partenaireAutorise;
    private final String clePartenaire;
    private final String urlFrontend;

    public PubliciteService(
            ArticleRepository articles,
            JetonAudienceVerifier jetons,
            @Value("${publicite.partenaire.id:collector-demo}") String partenaireAutorise,
            @Value("${publicite.partenaire.api-key:}") String clePartenaire,
            @Value("${publicite.frontend-url:http://localhost:4200}") String urlFrontend) {
        this.articles = articles;
        this.jetons = jetons;
        this.partenaireAutorise = partenaireAutorise;
        this.clePartenaire = clePartenaire;
        this.urlFrontend = urlFrontend.replaceAll("/+$", "");
    }

    public PublicitesPartenairesResponse generer(
            String partenaire, String cle, String jetonAudience, int limite) {
        verifierPartenaire(partenaire, cle);
        Set<String> interets = jetons.verifier(jetonAudience);
        // Défense en profondeur : l'API est bornée à 1..10, et le service
        // applique lui aussi une limite avant toute pagination.
        int nombreAnnonces = Math.max(1, Math.min(limite, LIMITE_MAX_ANNONCES));
        var pagination = PageRequest.of(0, nombreAnnonces, Sort.by(Sort.Direction.DESC, "creeLe"));
        LinkedHashMap<UUID, PubliciteAnnonceResponse> selection = new LinkedHashMap<>();

        // Un jeton signé ne suffit pas : il doit contenir au moins une catégorie et
        // au moins un article encore en vente doit correspondre pour être personnalisé.
        if (!interets.isEmpty()) {
            articles.findByStatutAndCategorieCodeIn(StatutArticle.EN_VENTE, interets, pagination)
                    .forEach(article -> selection.put(article.getId(), versAnnonce(article)));
        }
        boolean personnalise = !selection.isEmpty();

        // Complète avec des annonces contextuelles si aucune catégorie ne correspond
        // ou si le nombre d'articles ciblés est inférieur à la taille demandée.
        if (selection.size() < nombreAnnonces) {
            // Fenêtre fixe bornée : assez de candidats pour dédupliquer les annonces
            // déjà ciblées sans additionner la taille contrôlée par l'appelant.
            articles.findByStatut(StatutArticle.EN_VENTE, PageRequest.of(0,
                            LIMITE_MAX_ANNONCES, Sort.by(Sort.Direction.DESC, "creeLe")))
                    .forEach(article -> {
                        if (selection.size() < nombreAnnonces) {
                            selection.putIfAbsent(article.getId(), versAnnonce(article));
                        }
                    });
        }

        List<PubliciteAnnonceResponse> annonces = new ArrayList<>(selection.values());
        return new PublicitesPartenairesResponse(
                partenaire,
                personnalise ? "CENTRES_INTERET" : "CONTEXTUEL",
                List.copyOf(annonces));
    }

    private void verifierPartenaire(String partenaire, String cle) {
        if (clePartenaire == null || clePartenaire.getBytes(StandardCharsets.UTF_8).length < 32
                || clePartenaire.startsWith("change-me")) {
            throw new ConfigurationPubliciteIndisponibleException();
        }
        if (!partenaireAutorise.equals(partenaire)) {
            throw new PartenaireInconnuException();
        }
        if (cle == null || !MessageDigest.isEqual(
                clePartenaire.getBytes(StandardCharsets.UTF_8),
                cle.getBytes(StandardCharsets.UTF_8))) {
            throw new ClePartenaireInvalideException();
        }
    }

    private PubliciteAnnonceResponse versAnnonce(Article article) {
        String description = article.getDescription();
        if (description.length() > 180) {
            description = description.substring(0, 177) + "...";
        }
        return new PubliciteAnnonceResponse(
                article.getId(),
                article.getTitre(),
                description,
                article.getPrixCentimes(),
                article.getCategorie().getCode(),
                article.getCategorie().getLibelle(),
                "Voir l'article",
                urlFrontend + "/catalogue");
    }
}
