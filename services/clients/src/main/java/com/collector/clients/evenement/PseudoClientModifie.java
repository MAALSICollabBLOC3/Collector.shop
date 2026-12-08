package com.collector.clients.evenement;

import java.time.Instant;
import java.util.UUID;

/**
 * Événement publié sur Kafka quand un profil est créé ou que son pseudo change.
 * Contrat partagé avec le catalogue : on n'y met que des données publiques
 * (identifiant Keycloak et pseudo), jamais l'email, le nom ou le prénom.
 */
public record PseudoClientModifie(UUID clientId, String pseudo, Instant modifieLe) {
}
