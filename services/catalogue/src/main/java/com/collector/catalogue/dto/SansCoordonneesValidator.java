package com.collector.catalogue.dto;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.util.regex.Pattern;

public class SansCoordonneesValidator implements ConstraintValidator<SansCoordonnees, String> {

    /*
     * Expressions écrites pour un temps d'analyse linéaire (pas de retour en arrière exponentiel
     * ni de groupe répété) : le texte vient des utilisateurs, il ne doit pas pouvoir ralentir le service.
     *  - (?<!…) : une adresse ne commence qu'en début de mot, donc chaque caractère n'est lu qu'une fois ;
     *  - ++ et *+ (possessifs) : ce qui est consommé n'est jamais rendu.
     */
    private static final Pattern EMAIL = Pattern.compile(
            "(?<![\\w.+-])[\\w.+-]++\\s*+(?:@|\\(at\\)|\\[at\\])\\s*+[\\w-]++\\.[a-z]{2,}+",
            Pattern.CASE_INSENSITIVE);
    /** Séparateurs retirés avant de chercher un numéro : « 06 12.34-56 78 » devient « 0612345678 ». */
    private static final Pattern SEPARATEURS = Pattern.compile("[\\s.-]++");
    /** 9 chiffres ou plus d'affilée (une fois les séparateurs retirés) : un numéro de téléphone. */
    private static final Pattern TELEPHONE = Pattern.compile("\\d{9}");
    private static final Pattern LIEN = Pattern.compile("(https?://|www\\.)", Pattern.CASE_INSENSITIVE);

    @Override
    public boolean isValid(String texte, ConstraintValidatorContext contexte) {
        if (texte == null) {
            return true; // la présence est vérifiée par @NotBlank
        }
        return !EMAIL.matcher(texte).find()
                && !TELEPHONE.matcher(SEPARATEURS.matcher(texte).replaceAll("")).find()
                && !LIEN.matcher(texte).find();
    }
}
