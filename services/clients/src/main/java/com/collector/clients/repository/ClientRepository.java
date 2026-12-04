package com.collector.clients.repository;

import com.collector.clients.model.Client;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.UUID;

public interface ClientRepository extends JpaRepository<Client, UUID> {

    /**
     * Crée le profil s'il n'existe pas encore, sans erreur s'il existe déjà.
     * "ON CONFLICT DO NOTHING" rend la création sûre même si deux requêtes
     * de la même personne arrivent en même temps à sa première visite.
     * @return 1 si le profil vient d'être créé, 0 s'il existait déjà
     */
    @Modifying
    @Query(value = """
            INSERT INTO client (id, pseudo, prenom, nom, langue)
            VALUES (:id, :pseudo, :prenom, :nom, :langue)
            ON CONFLICT (id) DO NOTHING
            """, nativeQuery = true)
    int creerSiAbsent(@Param("id") UUID id,
                       @Param("pseudo") String pseudo,
                       @Param("prenom") String prenom,
                       @Param("nom") String nom,
                       @Param("langue") String langue);

    boolean existsByPseudoIgnoreCaseAndIdNot(String pseudo, UUID id);
}
