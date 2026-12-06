package com.collector.chat.controller;

import com.collector.chat.exception.ArticleUnavailableException;
import com.collector.chat.exception.CatalogueUnavailableException;
import com.collector.chat.exception.ChatForbiddenException;
import com.collector.chat.exception.ConversationNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ChatExceptionHandler {
    @ExceptionHandler(ArticleUnavailableException.class)
    ResponseEntity<ProblemDetail> articleIndisponible(ArticleUnavailableException exception) {
        return problem(HttpStatus.NOT_FOUND, exception.getMessage());
    }

    @ExceptionHandler(ConversationNotFoundException.class)
    ResponseEntity<ProblemDetail> conversationIntrouvable(ConversationNotFoundException exception) {
        // Même réponse pour une conversation inexistante et une conversation qui appartient à un tiers.
        return problem(HttpStatus.NOT_FOUND, exception.getMessage());
    }

    @ExceptionHandler(ChatForbiddenException.class)
    ResponseEntity<ProblemDetail> accesInterdit(ChatForbiddenException exception) {
        return problem(HttpStatus.FORBIDDEN, exception.getMessage());
    }

    @ExceptionHandler(CatalogueUnavailableException.class)
    ResponseEntity<ProblemDetail> catalogueIndisponible(CatalogueUnavailableException exception) {
        return problem(HttpStatus.SERVICE_UNAVAILABLE, exception.getMessage());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<ProblemDetail> requeteInvalide(IllegalArgumentException exception) {
        return problem(HttpStatus.BAD_REQUEST, exception.getMessage());
    }

    private static ResponseEntity<ProblemDetail> problem(HttpStatus status, String detail) {
        return ResponseEntity.status(status).body(ProblemDetail.forStatusAndDetail(status, detail));
    }
}
