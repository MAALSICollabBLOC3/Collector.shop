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

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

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
@SpringBootTest(properties = {
        "publicite.token-secret=test-key-not-secret-test-key-not-secret",
        "publicite.partenaire.id=site-demo",
        "publicite.partenaire.api-key=partner-test-key-not-secret-partner-key",
        "publicite.frontend-url=http://localhost:4200",
        "chat.internal-token=collector-chat-internal-test-secret-32chars"
})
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

    @Test
    void apiPartenaireExigeUneCleValideEtNeMetPasLesReponsesEnCache() throws Exception {
        mockMvc.perform(get("/publicite/partenaires/site-demo/annonces"))
                .andExpect(status().isUnauthorized());

        String titre = "Annonce partenaire " + UUID.randomUUID().toString().replaceAll("[0-9-]", "");
        mettreEnVente(UUID.randomUUID(), titre);

        mockMvc.perform(get("/publicite/partenaires/site-demo/annonces")
                        .header("X-Partner-Key", "mauvaise-cle"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/publicite/partenaires/inconnu/annonces")
                        .header("X-Partner-Key", "partner-test-key-not-secret-partner-key"))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/publicite/partenaires/site-demo/annonces")
                        .header("X-Partner-Key", "partner-test-key-not-secret-partner-key"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-store")))
                .andExpect(jsonPath("$.modeCiblage").value("CONTEXTUEL"))
                .andExpect(jsonPath("$.annonces[0].titre").value(titre))
                .andExpect(jsonPath("$.annonces[0].urlDestination").value("http://localhost:4200/catalogue"))
                .andExpect(jsonPath("$.annonces[0].vendeurId").doesNotExist());
    }

    @Test
    void annoncesCibleesUtilisentLesCentresDInteretDuJetonSigne() throws Exception {
        String suffixe = UUID.randomUUID().toString().replaceAll("[0-9-]", "");
        String titreBaskets = "Basket " + suffixe;
        String titreVinyle = "Vinyle " + suffixe;
        mettreEnVenteCategorie(UUID.randomUUID(), titreBaskets, "baskets");
        mettreEnVenteCategorie(UUID.randomUUID(), titreVinyle, "vinyles");

        mockMvc.perform(get("/publicite/partenaires/site-demo/annonces")
                        .header("X-Partner-Key", "partner-test-key-not-secret-partner-key")
                        .header("X-Collector-Audience-Token", jetonAudience("vinyles")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.modeCiblage").value("CENTRES_INTERET"))
                .andExpect(jsonPath("$.annonces[0].titre").value(titreVinyle))
                .andExpect(jsonPath("$.annonces[*].titre", hasItem(titreBaskets)));
    }

    @Test
    void unJetonAudienceExpireOuModifieEstRefuse() throws Exception {
        String expire = jetonAudienceExpire("baskets");
        mockMvc.perform(get("/publicite/partenaires/site-demo/annonces")
                        .header("X-Partner-Key", "partner-test-key-not-secret-partner-key")
                        .header("X-Collector-Audience-Token", expire))
                .andExpect(status().isUnauthorized());

        String[] segments = jetonAudience("baskets").split("\\.");
        String signatureAlteree = (segments[2].charAt(0) == 'A' ? "B" : "A") + segments[2].substring(1);
        String jetonAlteree = segments[0] + "." + segments[1] + "." + signatureAlteree;
        mockMvc.perform(get("/publicite/partenaires/site-demo/annonces")
                        .header("X-Partner-Key", "partner-test-key-not-secret-partner-key")
                        .header("X-Collector-Audience-Token", jetonAlteree))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void endpointInterneChatResoutLeVendeurUniquementAvecLeJetonServeur() throws Exception {
        UUID sellerId = UUID.randomUUID();
        String id = mettreEnVente(sellerId, "Article réservé au chat");

        mockMvc.perform(get("/internal/chat/articles/" + id + "/participants"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/internal/chat/articles/" + id + "/participants")
                        .header("X-Chat-Internal-Token", "mauvais-jeton"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/internal/chat/articles/" + id + "/participants")
                        .header("X-Chat-Internal-Token", "collector-chat-internal-test-secret-32chars"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.articleId").value(id))
                .andExpect(jsonPath("$.sellerId").value(sellerId.toString()))
                .andExpect(jsonPath("$.articleTitle").value("Article réservé au chat"));

        // Le même vendeur reste absent des réponses de l'API catalogue publique.
        mockMvc.perform(get("/catalogue/articles/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vendeurId").doesNotExist());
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

    private String mettreEnVenteCategorie(UUID vendeur, String titre, String categorie) throws Exception {
        String reponse = mockMvc.perform(post("/catalogue/articles").with(vendeur(vendeur))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"titre": "%s", "description": "Objet de collection en très bon état.",
                                 "prixCentimes": 1000, "categorie": "%s", "etat": "TRES_BON"}
                                """.formatted(titre, categorie)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(reponse, "$.id");
    }

    private static String jetonAudience(String... interets) throws Exception {
        return construireJeton(interets, System.currentTimeMillis() / 1000 + 300);
    }

    private static String jetonAudienceExpire(String... interets) throws Exception {
        return construireJeton(interets, System.currentTimeMillis() / 1000 - 30);
    }

    private static String construireJeton(String[] interets, long expiration) throws Exception {
        String header = Base64.getUrlEncoder().withoutPadding().encodeToString(
                "{\"alg\":\"HS256\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
        String categories = java.util.Arrays.stream(interets)
                .map(code -> "\"" + code + "\"")
                .collect(java.util.stream.Collectors.joining(","));
        String payload = "{\"iss\":\"collector-clients\",\"aud\":\"collector-publicite\","
                + "\"exp\":" + expiration + ",\"jti\":\"" + UUID.randomUUID() + "\","
                + "\"interets\":[" + categories + "]}";
        String contenu = header + "." + Base64.getUrlEncoder().withoutPadding()
                .encodeToString(payload.getBytes(StandardCharsets.UTF_8));
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec("test-key-not-secret-test-key-not-secret".getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        String signature = Base64.getUrlEncoder().withoutPadding().encodeToString(
                mac.doFinal(contenu.getBytes(StandardCharsets.UTF_8)));
        return contenu + "." + signature;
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
