package com.collector.catalogue.repository;

import com.collector.catalogue.model.Vendeur;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.UUID;

public interface VendeurRepository extends JpaRepository<Vendeur, UUID> {

    /**
     * Crée ou met à jour le pseudo, en une seule requête atomique, SAUF si l'événement est
     * plus ancien que celui déjà enregistré (message en retard ou relu) : il est alors ignoré.
     * @return 1 si la copie a changé, 0 si l'événement était périmé
     */
    @Modifying
    @Query(value = """
            INSERT INTO vendeur (id, pseudo, mis_a_jour_le)
            VALUES (:id, :pseudo, :date)
            ON CONFLICT (id) DO UPDATE
                SET pseudo = EXCLUDED.pseudo, mis_a_jour_le = EXCLUDED.mis_a_jour_le
                WHERE vendeur.mis_a_jour_le < EXCLUDED.mis_a_jour_le
            """, nativeQuery = true)
    int enregistrerSiPlusRecent(@Param("id") UUID id, @Param("pseudo") String pseudo, @Param("date") Instant date);
}
