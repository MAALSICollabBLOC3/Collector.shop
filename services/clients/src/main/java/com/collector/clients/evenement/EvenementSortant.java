package com.collector.clients.evenement;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/** Ligne de l'outbox : un événement en attente de publication sur Kafka. */
@Entity
@Table(name = "evenement_sortant")
public class EvenementSortant {

    @Id
    private UUID id;

    @Column(nullable = false)
    private String topic;

    @Column(nullable = false)
    private String cle;

    @Column(nullable = false)
    private String contenu;

    @Column(name = "cree_le", nullable = false)
    private Instant creeLe;

    @Column(name = "envoye_le")
    private Instant envoyeLe;

    @Column(nullable = false)
    private int tentatives;

    protected EvenementSortant() {
        // pour JPA
    }

    public EvenementSortant(String topic, String cle, String contenu) {
        this.id = UUID.randomUUID();
        this.topic = topic;
        this.cle = cle;
        this.contenu = contenu;
        this.creeLe = Instant.now();
    }

    public void marquerEnvoye() {
        this.tentatives++;
        this.envoyeLe = Instant.now();
    }

    public void noterEchec() {
        this.tentatives++;
    }

    public UUID getId() { return id; }
    public String getTopic() { return topic; }
    public String getCle() { return cle; }
    public String getContenu() { return contenu; }
    public Instant getEnvoyeLe() { return envoyeLe; }
    public int getTentatives() { return tentatives; }
}
