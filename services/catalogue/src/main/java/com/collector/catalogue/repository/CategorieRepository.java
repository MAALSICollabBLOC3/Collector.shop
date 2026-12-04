package com.collector.catalogue.repository;

import com.collector.catalogue.model.Categorie;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CategorieRepository extends JpaRepository<Categorie, String> {

    List<Categorie> findAllByOrderByOrdre();
}
