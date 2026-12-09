package com.collector.catalogue.exception;

import com.collector.catalogue.ads.ClePartenaireInvalideException;
import com.collector.catalogue.ads.ConfigurationPubliciteIndisponibleException;
import com.collector.catalogue.ads.JetonAudienceInvalideException;
import com.collector.catalogue.ads.PartenaireInconnuException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Erreurs renvoyées au format standard "problem+json" (RFC 9457).
 * Les erreurs de validation (400) sont gérées par la classe parente.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    @ExceptionHandler(ArticleIntrouvableException.class)
    ProblemDetail articleIntrouvable(ArticleIntrouvableException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler(CategorieInconnueException.class)
    ProblemDetail categorieInconnue(CategorieInconnueException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    @ExceptionHandler(PasVotreArticleException.class)
    ProblemDetail pasVotreArticle(PasVotreArticleException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, e.getMessage());
    }

    @ExceptionHandler(PartenaireInconnuException.class)
    ProblemDetail partenaireInconnu(PartenaireInconnuException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler(ClePartenaireInvalideException.class)
    ProblemDetail clePartenaireInvalide(ClePartenaireInvalideException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, e.getMessage());
    }

    @ExceptionHandler(JetonAudienceInvalideException.class)
    ProblemDetail jetonAudienceInvalide(JetonAudienceInvalideException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, e.getMessage());
    }

    @ExceptionHandler(ConfigurationPubliciteIndisponibleException.class)
    ProblemDetail publiciteIndisponible(ConfigurationPubliciteIndisponibleException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, e.getMessage());
    }
}
