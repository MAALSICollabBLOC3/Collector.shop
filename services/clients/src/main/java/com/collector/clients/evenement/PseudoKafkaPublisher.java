package com.collector.clients.evenement;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import tools.jackson.databind.ObjectMapper;

/**
 * Envoie les changements de pseudo sur Kafka, une fois la transaction validée en base :
 * on ne publie jamais un pseudo qui aurait finalement été annulé (rollback).
 *
 * Limite assumée de ce premier jet : si Kafka est indisponible à ce moment-là, l'événement
 * est perdu (journalisé). Il sera republié au prochain changement de pseudo ; un
 * "transactional outbox" supprimera cette limite plus tard.
 */
@Component
class PseudoKafkaPublisher {

    private static final Logger LOG = LoggerFactory.getLogger(PseudoKafkaPublisher.class);

    private final KafkaTemplate<String, String> kafka;
    private final ObjectMapper json;
    private final String topic;

    PseudoKafkaPublisher(KafkaTemplate<String, String> kafka, ObjectMapper json,
                         @Value("${collector.kafka.topic-pseudos}") String topic) {
        this.kafka = kafka;
        this.json = json;
        this.topic = topic;
    }

    @TransactionalEventListener
    void publier(PseudoClientModifie evenement) {
        // Clé = id du client : tous ses événements vont dans la même partition, donc dans l'ordre.
        try {
            kafka.send(topic, evenement.clientId().toString(), json.writeValueAsString(evenement))
                    .whenComplete((resultat, erreur) -> {
                        if (erreur != null) {
                            echec(evenement, erreur);
                        }
                    });
        } catch (RuntimeException erreur) {
            // La modification est déjà validée en base : on ne la fait pas échouer pour l'utilisateur.
            echec(evenement, erreur);
        }
    }

    private static void echec(PseudoClientModifie evenement, Throwable erreur) {
        LOG.error("Pseudo du client {} non publié sur Kafka", evenement.clientId(), erreur);
    }
}
