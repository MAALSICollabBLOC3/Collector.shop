package com.collector.catalogue.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * Copie locale du pseudo d'un vendeur. La source de vérité est le service clients :
 * cette table n'est alimentée que par les événements Kafka (lecture seule ici).
 */
@Entity
@Table(name = "vendeur")
public class Vendeur {

    @Id
    private UUID id;

    @Column(nullable = false, length = 30)
    private String pseudo;

    @Column(name = "modifie_le", nullable = false)
    private Instant modifieLe;

    protected Vendeur() {
        // pour JPA
    }

    public UUID getId() {
        return id;
    }

    public String getPseudo() {
        return pseudo;
    }

    public Instant getModifieLe() {
        return modifieLe;
    }
}
