package com.collector.catalogue.dto;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.util.regex.Pattern;

public class SansCoordonneesValidator implements ConstraintValidator<SansCoordonnees, String> {

    private static final Pattern EMAIL =
            Pattern.compile("[\\w.+-]+\\s*(@|\\(at\\)|\\[at\\])\\s*[\\w-]+\\.[a-z]{2,}", Pattern.CASE_INSENSITIVE);
    /** 9 chiffres ou plus, éventuellement séparés par des espaces, points ou tirets. */
    private static final Pattern TELEPHONE = Pattern.compile("(?:\\+?\\d[\\s.-]?){9,}");
    private static final Pattern LIEN = Pattern.compile("(https?://|www\\.)", Pattern.CASE_INSENSITIVE);

    @Override
    public boolean isValid(String texte, ConstraintValidatorContext contexte) {
        if (texte == null) {
            return true; // la présence est vérifiée par @NotBlank
        }
        return !EMAIL.matcher(texte).find()
                && !TELEPHONE.matcher(texte).find()
                && !LIEN.matcher(texte).find();
    }
}
