package com.collector.chat.controller;

import com.collector.chat.exception.ArticleUnavailableException;
import com.collector.chat.exception.CatalogueUnavailableException;
import com.collector.chat.exception.ChatForbiddenException;
import com.collector.chat.exception.ConversationNotFoundException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class ChatExceptionHandlerTest {
    private final ChatExceptionHandler handler = new ChatExceptionHandler();

    @Test
    void articleAbsentRenvoie404() {
        assertProblem(handler.articleIndisponible(new ArticleUnavailableException()), HttpStatus.NOT_FOUND);
    }

    @Test
    void conversationAbsenteOuAppartenantATiersRenvoie404() {
        assertProblem(handler.conversationIntrouvable(new ConversationNotFoundException()), HttpStatus.NOT_FOUND);
    }

    @Test
    void actionInterditeRenvoie403() {
        assertProblem(handler.accesInterdit(new ChatForbiddenException("interdit")), HttpStatus.FORBIDDEN);
    }

    @Test
    void catalogueIndisponibleRenvoie503() {
        assertProblem(handler.catalogueIndisponible(new CatalogueUnavailableException()),
                HttpStatus.SERVICE_UNAVAILABLE);
    }

    @Test
    void argumentInvalideRenvoie400() {
        assertProblem(handler.requeteInvalide(new IllegalArgumentException("invalide")), HttpStatus.BAD_REQUEST);
    }

    private static void assertProblem(ResponseEntity<ProblemDetail> response, HttpStatus expected) {
        assertEquals(expected, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(expected.value(), response.getBody().getStatus());
    }
}
