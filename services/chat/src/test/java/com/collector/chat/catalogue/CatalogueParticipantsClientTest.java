package com.collector.chat.catalogue;

import com.collector.chat.exception.ArticleUnavailableException;
import com.collector.chat.exception.CatalogueUnavailableException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class CatalogueParticipantsClientTest {
    private static final String BASE_URL = "https://catalogue.test";
    private static final String TOKEN = "collector-chat-internal-token-012345";
    private static final String PATH = "/internal/chat/articles/%s/participants";

    @Test
    void refuseUnJetonInterneTropCourtDesLaConstruction() {
        assertThrows(IllegalStateException.class,
                () -> new CatalogueParticipantsClient(BASE_URL, "trop-court", RestClient.create(BASE_URL)));
    }

    @Test
    void transmetLeJetonInterneEtRetourneLesParticipantsDeLArticle() {
        UUID articleId = UUID.randomUUID();
        UUID sellerId = UUID.randomUUID();
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        CatalogueParticipantsClient client = new CatalogueParticipantsClient(BASE_URL, TOKEN, builder.baseUrl(BASE_URL).build());
        String body = """
                {"articleId":"%s","sellerId":"%s","articleTitle":"Vinyle rare"}
                """.formatted(articleId, sellerId);

        server.expect(requestTo(BASE_URL + PATH.formatted(articleId)))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("X-Chat-Internal-Token", TOKEN))
                .andRespond(withSuccess(body, MediaType.APPLICATION_JSON));

        ArticleParticipants actual = client.participants(articleId);

        assertEquals(articleId, actual.articleId());
        assertEquals(sellerId, actual.sellerId());
        assertEquals("Vinyle rare", actual.articleTitle());
        server.verify();
    }

    @Test
    void convertitUnArticleAbsentEnExceptionMetier() {
        UUID articleId = UUID.randomUUID();
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        CatalogueParticipantsClient client = new CatalogueParticipantsClient(BASE_URL, TOKEN, builder.baseUrl(BASE_URL).build());
        server.expect(requestTo(BASE_URL + PATH.formatted(articleId)))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertThrows(ArticleUnavailableException.class, () -> client.participants(articleId));
        server.verify();
    }

    @Test
    void convertitUneErreurClientEnIndisponibiliteDuCatalogue() {
        UUID articleId = UUID.randomUUID();
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        CatalogueParticipantsClient client = new CatalogueParticipantsClient(BASE_URL, TOKEN, builder.baseUrl(BASE_URL).build());
        server.expect(requestTo(BASE_URL + PATH.formatted(articleId)))
                .andExpect(header("X-Chat-Internal-Token", TOKEN))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED));

        assertThrows(CatalogueUnavailableException.class, () -> client.participants(articleId));
        server.verify();
    }

    @Test
    void convertitUneErreurServeurEnIndisponibiliteDuCatalogue() {
        UUID articleId = UUID.randomUUID();
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        CatalogueParticipantsClient client = new CatalogueParticipantsClient(BASE_URL, TOKEN, builder.baseUrl(BASE_URL).build());
        server.expect(requestTo(BASE_URL + PATH.formatted(articleId)))
                .andRespond(withServerError());

        assertThrows(CatalogueUnavailableException.class, () -> client.participants(articleId));
        server.verify();
    }
}
