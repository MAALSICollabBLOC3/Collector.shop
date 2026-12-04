package com.collector.catalogue.evenement;

import com.collector.catalogue.repository.VendeurRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Tient à jour la copie locale des pseudos (table vendeur) à partir des événements du
 * service clients. Groupe « catalogue » : chaque événement est traité par un seul
 * exemplaire du catalogue ; un exemplaire arrêté reprend là où le groupe s'était arrêté.
 */
@Component
public class EcouteurProfils {

    private static final Logger LOG = LoggerFactory.getLogger(EcouteurProfils.class);

    private final VendeurRepository vendeurs;
    private final JsonMapper json;

    public EcouteurProfils(VendeurRepository vendeurs, JsonMapper json) {
        this.vendeurs = vendeurs;
        this.json = json;
    }

    @KafkaListener(topics = ProfilMisAJour.TOPIC, groupId = "catalogue")
    @Transactional
    public void recevoir(String message) {
        ProfilMisAJour evenement = lire(message);
        evenement.verifier();
        if (vendeurs.enregistrerSiPlusRecent(evenement.clientId(), evenement.pseudo(), evenement.date()) == 1) {
            LOG.info("Pseudo du vendeur {} mis à jour", evenement.clientId());
        } else {
            LOG.debug("Événement périmé ignoré pour le vendeur {}", evenement.clientId());
        }
    }

    private ProfilMisAJour lire(String message) {
        try {
            return json.readValue(message, ProfilMisAJour.class);
        } catch (JacksonException e) {
            throw new MessageInvalideException("Message illisible (JSON attendu)", e);
        }
    }
}
