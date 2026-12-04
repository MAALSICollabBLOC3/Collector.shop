package com.collector.catalogue.integration;

import com.collector.catalogue.TestcontainersConfiguration;
import com.collector.catalogue.config.KeycloakRoleConverter;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Teste l'API de bout en bout (sécurité, validation, base PostgreSQL réelle via Testcontainers).
 * Le JWT est simulé : la vérification de signature auprès de Keycloak est testée en bout en bout.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class CatalogueApiTest {

    private static final String ARTICLE = """
            {"titre": "%s", "description": "Paire portée deux fois, boîte d'origine.",
             "prixCentimes": 18990, "categorie": "baskets", "etat": "TRES_BON"}
            """;

    @Autowired
    private MockMvc mockMvc;

    // ----- Consultation publique ---------------------------------------------------

    @Test
    void lesCategoriesSontPubliques() throws Exception {
        mockMvc.perform(get("/catalogue/categories"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(10)))
                .andExpect(jsonPath("$[0].code").value("baskets"))
                .andExpect(jsonPath("$[0].libelle").value("Baskets en édition limitée"));
    }

    @Test
    void laSanteDuServiceEstPublique() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk());
    }

    @Test
    void unArticleMisEnVenteEstVisibleSansCompte() throws Exception {
        // Suffixe unique sans chiffres : un UUID brut peut contenir 9 chiffres d'affilée
        // (ex. « 4c72-9856-6298 ») et serait refusé à juste titre comme numéro de téléphone.
        String titre = "Air Jordan " + UUID.randomUUID().toString().replaceAll("[0-9-]", "");
        String id = mettreEnVente(UUID.randomUUID(), titre);

        mockMvc.perform(get("/catalogue/articles/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.titre").value(titre))
                .andExpect(jsonPath("$.prixCentimes").value(18990))
                .andExpect(jsonPath("$.categorieLibelle").value("Baskets en édition limitée"))
                .andExpect(jsonPath("$.statut").value("EN_VENTE"))
                // l'identifiant du vendeur (donnée personnelle) n'est pas exposé
                .andExpect(jsonPath("$.vendeurId").doesNotExist());

        mockMvc.perform(get("/catalogue/articles").param("categorie", "baskets").param("taille", "50"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contenu[*].titre", hasItem(titre)));

        mockMvc.perform(get("/catalogue/articles").param("categorie", "vinyles").param("taille", "50"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contenu[*].titre", not(hasItem(titre))));
    }

    @Test
    void laTailleDesPagesEstPlafonnee() throws Exception {
        mockMvc.perform(get("/catalogue/articles").param("taille", "10000"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.taille").value(50));
    }

    @Test
    void unArticleInexistantRenvoie404() throws Exception {
        mockMvc.perform(get("/catalogue/articles/" + UUID.randomUUID()))
                .andExpect(status().isNotFound());
    }

    // ----- Droits ----------------------------------------------------------------

    @Test
    void sansTokenOnNePeutPasVendre() throws Exception {
        mockMvc.perform(post("/catalogue/articles").contentType(MediaType.APPLICATION_JSON)
                        .content(ARTICLE.formatted("Air Max")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void unAcheteurNePeutPasVendre() throws Exception {
        mockMvc.perform(post("/catalogue/articles").with(utilisateur(UUID.randomUUID(), "ACHETEUR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ARTICLE.formatted("Air Max")))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/catalogue/mes-articles").with(utilisateur(UUID.randomUUID(), "ACHETEUR")))
                .andExpect(status().isForbidden());
    }

    @Test
    void unVendeurNeModifieNiNeRetireLArticleDUnAutre() throws Exception {
        String id = mettreEnVente(UUID.randomUUID(), "Air Max 90");
        UUID autreVendeur = UUID.randomUUID();

        mockMvc.perform(put("/catalogue/articles/" + id).with(vendeur(autreVendeur))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ARTICLE.formatted("Volé")))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/catalogue/articles/" + id).with(vendeur(autreVendeur)))
                .andExpect(status().isForbidden());
    }

    @Test
    void lesAutresCheminsSontFermes() throws Exception {
        mockMvc.perform(get("/catalogue/admin").with(vendeur(UUID.randomUUID())))
                .andExpect(status().isForbidden());
    }

    // ----- Gestion de ses articles par le vendeur ------------------------------------------

    @Test
    void leVendeurModifiePuisRetireSonArticle() throws Exception {
        UUID moi = UUID.randomUUID();
        String id = mettreEnVente(moi, "Figurine Boba Fett");

        mockMvc.perform(put("/catalogue/articles/" + id).with(vendeur(moi))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"titre": "Figurine Boba Fett 1979", "description": "Kenner, complète avec son arme.",
                                 "prixCentimes": 25000, "categorie": "star-wars", "etat": "BON"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.titre").value("Figurine Boba Fett 1979"))
                .andExpect(jsonPath("$.categorie").value("star-wars"))
                .andExpect(jsonPath("$.prixCentimes").value(25000));

        mockMvc.perform(delete("/catalogue/articles/" + id).with(vendeur(moi)))
                .andExpect(status().isNoContent());

        // retiré : invisible du public, toujours dans l'historique du vendeur
        mockMvc.perform(get("/catalogue/articles/" + id))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/catalogue/mes-articles").with(vendeur(moi)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].statut").value("RETIRE"));
    }

    @Test
    void mesArticlesNeContientQueLesMiens() throws Exception {
        UUID moi = UUID.randomUUID();
        mettreEnVente(moi, "Vinyle Pink Floyd");
        mettreEnVente(UUID.randomUUID(), "Vinyle Beatles");

        mockMvc.perform(get("/catalogue/mes-articles").with(vendeur(moi)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].titre").value("Vinyle Pink Floyd"));
    }

    // ----- Validation --------------------------------------------------------------

    @Test
    void uneAnnonceInvalideEstRefusee() throws Exception {
        String[] annoncesInvalides = {
                // coordonnées dans la description
                """
                {"titre": "Air Max", "description": "Appelez-moi au 06 12 34 56 78",
                 "prixCentimes": 1000, "categorie": "baskets", "etat": "NEUF"}""",
                // prix nul
                """
                {"titre": "Air Max", "description": "Paire neuve jamais portée.",
                 "prixCentimes": 0, "categorie": "baskets", "etat": "NEUF"}""",
                // état inconnu
                """
                {"titre": "Air Max", "description": "Paire neuve jamais portée.",
                 "prixCentimes": 1000, "categorie": "baskets", "etat": "CASSE"}""",
                // catégorie inexistante
                """
                {"titre": "Air Max", "description": "Paire neuve jamais portée.",
                 "prixCentimes": 1000, "categorie": "voitures", "etat": "NEUF"}""",
                // champ obligatoire manquant
                """
                {"description": "Paire neuve jamais portée.", "prixCentimes": 1000,
                 "categorie": "baskets", "etat": "NEUF"}"""
        };
        for (String annonce : annoncesInvalides) {
            mockMvc.perform(post("/catalogue/articles").with(vendeur(UUID.randomUUID()))
                            .contentType(MediaType.APPLICATION_JSON).content(annonce))
                    .andExpect(status().isBadRequest());
        }
    }

    // ----- Outils ------------------------------------------------------------------

    private String mettreEnVente(UUID vendeur, String titre) throws Exception {
        String reponse = mockMvc.perform(post("/catalogue/articles").with(vendeur(vendeur))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ARTICLE.formatted(titre)))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(reponse, "$.id");
    }

    private static JwtRequestPostProcessor vendeur(UUID id) {
        return utilisateur(id, "ACHETEUR", "VENDEUR");
    }

    /** Simule un JWT Keycloak valide pour l'utilisateur donné, avec ses rôles. */
    private static JwtRequestPostProcessor utilisateur(UUID id, String... roles) {
        return jwt()
                .jwt(j -> j.subject(id.toString())
                        .claim("realm_access", Map.of("roles", List.of(roles))))
                // même conversion des rôles qu'en production
                .authorities(new KeycloakRoleConverter());
    }
}
