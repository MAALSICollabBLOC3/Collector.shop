package com.collector.clients.model;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Profil métier d'un client. L'identifiant est le "sub" du JWT Keycloak :
 * c'est le seul lien entre l'identité (Keycloak) et le profil (ce service).
 */
@Entity
@Table(name = "client")
public class Client {

    @Id
    private UUID id;

    @Column(nullable = false, length = 30)
    private String pseudo;

    @Column(length = 100)
    private String prenom;

    @Column(length = 100)
    private String nom;

    @Column(nullable = false, length = 5)
    private String langue;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatutClient statut;

    @ElementCollection
    @CollectionTable(name = "client_interet", joinColumns = @JoinColumn(name = "client_id"))
    @Column(name = "interet", nullable = false, length = 50)
    private Set<String> interets = new HashSet<>();

    @Column(name = "consentement_publicite", nullable = false)
    private boolean consentementPublicite;

    @Column(name = "date_consentement_publicite")
    private Instant dateConsentementPublicite;

    @Column(name = "date_inscription", nullable = false, updatable = false)
    private Instant dateInscription;

    @Column(name = "date_mise_a_jour", nullable = false)
    private Instant dateMiseAJour;

    protected Client() {
        // requis par JPA
    }

    @PreUpdate
    void avantMiseAJour() {
        this.dateMiseAJour = Instant.now();
    }

    public void modifierProfil(String pseudo, String prenom, String nom, String langue) {
        this.pseudo = pseudo;
        this.prenom = prenom;
        this.nom = nom;
        this.langue = langue;
    }

    public void remplacerInterets(Set<String> nouveauxInterets) {
        this.interets.clear();
        this.interets.addAll(nouveauxInterets);
    }

    /** Le consentement est facultatif, explicite et révocable à tout moment. */
    public void modifierConsentementPublicite(boolean autorise) {
        this.consentementPublicite = autorise;
        this.dateConsentementPublicite = autorise ? Instant.now() : null;
    }

    public boolean estSuspendu() {
        return statut == StatutClient.SUSPENDU;
    }

    public UUID getId() { return id; }
    public String getPseudo() { return pseudo; }
    public String getPrenom() { return prenom; }
    public String getNom() { return nom; }
    public String getLangue() { return langue; }
    public StatutClient getStatut() { return statut; }
    public Set<String> getInterets() { return Set.copyOf(interets); }
    public boolean isConsentementPublicite() { return consentementPublicite; }
    public Instant getDateConsentementPublicite() { return dateConsentementPublicite; }
    public Instant getDateInscription() { return dateInscription; }
    public Instant getDateMiseAJour() { return dateMiseAJour; }
}
