package com.collector.catalogue.exception;

public class CategorieInconnueException extends RuntimeException {

    public CategorieInconnueException(String code) {
        super("Catégorie inconnue : " + code);
    }
}
