package com.collector.clients.evenement;

import java.time.Instant;
import java.util.UUID;

/**
 * Événement publié sur le topic « clients.profils » à la création du profil et à chaque
 * changement de pseudo. Il porte l'état complet (pas seulement « il a changé ») :
 * un abonné qui le reçoit en double ou en retard garde simplement la valeur la plus récente.
 * Le pseudo est la seule donnée publique du profil : ni nom, ni prénom, ni email.
 */
public record ProfilMisAJour(UUID clientId, String pseudo, Instant date) {

    public static final String TOPIC = "clients.profils";
    public static final String TYPE = "ProfilMisAJour";
}
