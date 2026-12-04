package com.collector.catalogue.model;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Catégorie d'objets de collection (liste fermée, créée par la migration Flyway). */
@Entity
@Table(name = "categorie")
public class Categorie {

    @Id
    private String code;

    private String libelle;

    private int ordre;

    protected Categorie() {
        // pour JPA
    }

    public String getCode() {
        return code;
    }

    public String getLibelle() {
        return libelle;
    }

    public int getOrdre() {
        return ordre;
    }
}
