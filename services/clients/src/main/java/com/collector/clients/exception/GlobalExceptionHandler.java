package com.collector.clients.exception;

import org.springframework.dao.DataIntegrityViolationException;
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

    @ExceptionHandler(PseudoDejaPrisException.class)
    ProblemDetail pseudoDejaPris(PseudoDejaPrisException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage());
    }

    /** Deux personnes ont choisi le même pseudo au même instant : la base tranche. */
    @ExceptionHandler(DataIntegrityViolationException.class)
    ProblemDetail conflitDonnees(DataIntegrityViolationException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "Donnée déjà utilisée");
    }

    @ExceptionHandler(CompteSuspenduException.class)
    ProblemDetail compteSuspendu(CompteSuspenduException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, e.getMessage());
    }

    @ExceptionHandler(ConsentementPubliciteRequisException.class)
    ProblemDetail consentementRequis(ConsentementPubliciteRequisException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, e.getMessage());
    }

    @ExceptionHandler(JetonPubliciteIndisponibleException.class)
    ProblemDetail configurationPublicite(JetonPubliciteIndisponibleException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, e.getMessage());
    }
}
