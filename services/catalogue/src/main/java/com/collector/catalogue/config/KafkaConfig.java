package com.collector.catalogue.config;

import com.collector.catalogue.evenement.MessageInvalideException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.ExponentialBackOff;

/** Que faire quand le traitement d'un message échoue. */
@Configuration
public class KafkaConfig {

    private static final Logger LOG = LoggerFactory.getLogger(KafkaConfig.class);

    /**
     * - Message invalide : inutile de réessayer, il est journalisé puis ignoré
     *   (sinon il bloquerait tous les suivants indéfiniment).
     * - Autre erreur (base indisponible…) : nouvel essai après 1 s, 2 s, 4 s… jusqu'à 30 s
     *   entre deux essais, sans limite : le message n'est jamais perdu.
     */
    @Bean
    DefaultErrorHandler gestionErreursKafka() {
        ExponentialBackOff attente = new ExponentialBackOff(1_000, 2.0);
        attente.setMaxInterval(30_000);
        DefaultErrorHandler gestion = new DefaultErrorHandler(
                (message, erreur) -> LOG.warn("Message ignoré ({}, partition {}, position {}) : {}",
                        message.topic(), message.partition(), message.offset(), raison(erreur)),
                attente);
        gestion.addNotRetryableExceptions(MessageInvalideException.class);
        return gestion;
    }

    /** Spring enveloppe l'erreur de l'écouteur : on journalise la raison d'origine. */
    static String raison(Throwable erreur) {
        return erreur.getCause() != null ? erreur.getCause().getMessage() : erreur.getMessage();
    }
}
