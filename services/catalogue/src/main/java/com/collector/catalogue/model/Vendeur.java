package com.collector.catalogue.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/** Copie locale du pseudo d'un vendeur, alimentée par les événements du service clients. */
@Entity
@Table(name = "vendeur")
public class Vendeur {

    @Id
    private UUID id;

    @Column(nullable = false, length = 30)
    private String pseudo;

    @Column(name = "mis_a_jour_le", nullable = false)
    private Instant misAJourLe;

    protected Vendeur() {
        // pour JPA
    }

    public UUID getId() { return id; }
    public String getPseudo() { return pseudo; }
    public Instant getMisAJourLe() { return misAJourLe; }
}
