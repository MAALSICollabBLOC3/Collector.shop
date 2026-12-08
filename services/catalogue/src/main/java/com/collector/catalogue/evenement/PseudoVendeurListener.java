package com.collector.catalogue.evenement;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * Écoute les pseudos publiés par le service clients (topic compacté, clé = id du client).
 * Le topic est relu depuis le début au premier démarrage : la table vendeur se reconstruit seule.
 */
@Component
class PseudoVendeurListener {

    private static final Logger LOG = LoggerFactory.getLogger(PseudoVendeurListener.class);

    private final ObjectMapper json;
    private final PseudoVendeurService service;

    PseudoVendeurListener(ObjectMapper json, PseudoVendeurService service) {
        this.json = json;
        this.service = service;
    }

    @KafkaListener(topics = "${collector.kafka.topic-pseudos}")
    void recevoir(String message) {
        PseudoVendeurModifie evenement = json.readValue(message, PseudoVendeurModifie.class);
        if (!evenement.estValide()) {
            // Message inutilisable : on le saute plutôt que de bloquer la lecture du topic.
            LOG.warn("Événement pseudo ignoré (champs manquants ou pseudo trop long) pour le client {}",
                    evenement.clientId());
            return;
        }
        service.appliquer(evenement);
    }
}
