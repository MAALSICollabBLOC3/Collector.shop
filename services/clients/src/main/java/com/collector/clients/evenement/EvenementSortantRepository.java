package com.collector.clients.evenement;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface EvenementSortantRepository extends JpaRepository<EvenementSortant, UUID> {

    /**
     * Événements en attente, du plus ancien au plus récent, verrouillés pour la transaction.
     * SKIP LOCKED : clients tourne en plusieurs exemplaires ; chacun prend des lignes
     * différentes au lieu d'attendre ou de publier deux fois le même événement.
     */
    @Query(value = """
            SELECT * FROM evenement_sortant
            WHERE envoye_le IS NULL
            ORDER BY cree_le
            LIMIT :taille
            FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    List<EvenementSortant> verrouillerEnAttente(@Param("taille") int taille);

    long countByEnvoyeLeIsNull();

    /** Purge des événements déjà publiés (l'historique reste dans Kafka). */
    @Modifying
    @Query("DELETE FROM EvenementSortant e WHERE e.envoyeLe < :limite")
    int supprimerEnvoyesAvant(@Param("limite") Instant limite);
}
