package com.collector.catalogue.dto;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Refuse un texte contenant des coordonnées (email, téléphone, lien) : les échanges et
 * le paiement doivent passer par la plateforme, qui protège acheteur et vendeur.
 */
@Documented
@Constraint(validatedBy = SansCoordonneesValidator.class)
@Target({ElementType.FIELD, ElementType.RECORD_COMPONENT, ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
public @interface SansCoordonnees {

    String message() default "les coordonnées (email, téléphone, lien) sont interdites dans une annonce";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
