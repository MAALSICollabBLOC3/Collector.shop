package com.collector.catalogue.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/** Objet mis en vente par un vendeur. */
@Entity
@Table(name = "article")
public class Article {

    @Id
    private UUID id;

    /** Identifiant Keycloak du vendeur (sub du JWT). */
    @Column(name = "vendeur_id", nullable = false, updatable = false)
    private UUID vendeurId;

    /** Pseudo public du vendeur, recopié depuis le service clients (null tant qu'il est inconnu). */
    @Column(name = "vendeur_pseudo", length = 30)
    private String vendeurPseudo;

    private String titre;

    private String description;

    @Column(name = "prix_centimes")
    private int prixCentimes;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "categorie_code")
    private Categorie categorie;

    @Enumerated(EnumType.STRING)
    private EtatArticle etat;

    @Enumerated(EnumType.STRING)
    private StatutArticle statut;

    @Column(name = "cree_le", nullable = false, updatable = false)
    private Instant creeLe;

    @Column(name = "modifie_le", nullable = false)
    private Instant modifieLe;

    protected Article() {
        // pour JPA
    }

    public static Article mettreEnVente(UUID vendeurId, String vendeurPseudo, String titre, String description,
                                        int prixCentimes, Categorie categorie, EtatArticle etat) {
        Article article = new Article();
        article.id = UUID.randomUUID();
        article.vendeurId = vendeurId;
        article.vendeurPseudo = vendeurPseudo;
        article.statut = StatutArticle.EN_VENTE;
        article.creeLe = Instant.now();
        article.modifier(titre, description, prixCentimes, categorie, etat);
        return article;
    }

    public void modifier(String titre, String description, int prixCentimes,
                         Categorie categorie, EtatArticle etat) {
        this.titre = titre.strip();
        this.description = description.strip();
        this.prixCentimes = prixCentimes;
        this.categorie = categorie;
        this.etat = etat;
        this.modifieLe = Instant.now();
    }

    public void retirer() {
        this.statut = StatutArticle.RETIRE;
        this.modifieLe = Instant.now();
    }

    public boolean appartientA(UUID personne) {
        return vendeurId.equals(personne);
    }

    public boolean estEnVente() {
        return statut == StatutArticle.EN_VENTE;
    }

    public UUID getId() {
        return id;
    }

    public UUID getVendeurId() {
        return vendeurId;
    }

    public String getVendeurPseudo() {
        return vendeurPseudo;
    }

    public String getTitre() {
        return titre;
    }

    public String getDescription() {
        return description;
    }

    public int getPrixCentimes() {
        return prixCentimes;
    }

    public Categorie getCategorie() {
        return categorie;
    }

    public EtatArticle getEtat() {
        return etat;
    }

    public StatutArticle getStatut() {
        return statut;
    }

    public Instant getCreeLe() {
        return creeLe;
    }

    public Instant getModifieLe() {
        return modifieLe;
    }
}
