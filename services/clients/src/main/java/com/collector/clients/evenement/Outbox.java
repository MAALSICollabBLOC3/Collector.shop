package com.collector.clients.evenement;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/** Enregistre un événement dans l'outbox, dans la transaction métier en cours. */
@Component
public class Outbox {

    private final EvenementSortantRepository repository;
    private final JsonMapper json;

    public Outbox(EvenementSortantRepository repository, JsonMapper json) {
        this.repository = repository;
        this.json = json;
    }

    /** MANDATORY : refuse d'écrire hors d'une transaction métier (l'événement serait décorrélé). */
    @Transactional(propagation = Propagation.MANDATORY)
    public void profilMisAJour(ProfilMisAJour evenement) {
        repository.save(new EvenementSortant(
                ProfilMisAJour.TOPIC,
                evenement.clientId().toString(),
                json.writeValueAsString(evenement)));
    }
}
