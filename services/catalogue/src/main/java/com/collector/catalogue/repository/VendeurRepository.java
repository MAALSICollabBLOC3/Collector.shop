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
     * Enregistre le pseudo, sauf si on connaît déjà une version plus récente.
     * Rejouer le même événement ne change rien (idempotent).
     *
     * @return 1 si le pseudo a été enregistré, 0 si l'événement était périmé
     */
    @Modifying
    @Query(value = """
            INSERT INTO vendeur (id, pseudo, modifie_le)
            VALUES (:id, :pseudo, :modifieLe)
            ON CONFLICT (id) DO UPDATE
                SET pseudo = EXCLUDED.pseudo, modifie_le = EXCLUDED.modifie_le
                WHERE vendeur.modifie_le < EXCLUDED.modifie_le
            """, nativeQuery = true)
    int enregistrerSiPlusRecent(@Param("id") UUID id,
                                @Param("pseudo") String pseudo,
                                @Param("modifieLe") Instant modifieLe);
}
