package com.collector.chat.catalogue;

import com.collector.chat.exception.ArticleUnavailableException;
import com.collector.chat.exception.CatalogueUnavailableException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.UUID;

/** Résout le vendeur depuis la source de vérité Catalogue, jamais depuis le navigateur. */
@Component
public class CatalogueParticipantsClient {
    private final RestClient restClient;
    private final String internalToken;

    @Autowired
    public CatalogueParticipantsClient(
            @Value("${chat.catalogue-url}") String catalogueUrl,
            @Value("${chat.catalogue-internal-token:}") String internalToken) {
        this(catalogueUrl, internalToken, RestClient.create(catalogueUrl));
    }

    CatalogueParticipantsClient(String catalogueUrl, String internalToken, RestClient restClient) {
        if (internalToken == null || internalToken.length() < 32) {
            throw new IllegalStateException("CHAT_CATALOGUE_INTERNAL_TOKEN doit contenir au moins 32 caractères");
        }
        this.internalToken = internalToken;
        this.restClient = restClient;
    }

    public ArticleParticipants participants(UUID articleId) {
        try {
            return restClient.get()
                    .uri("/internal/chat/articles/{id}/participants", articleId)
                    .header("X-Chat-Internal-Token", internalToken)
                    .retrieve()
                    .onStatus(HttpStatusCode::is4xxClientError, (request, response) -> {
                        if (response.getStatusCode().value() == 404) {
                            throw new ArticleUnavailableException();
                        }
                        throw new CatalogueUnavailableException();
                    })
                    .body(ArticleParticipants.class);
        } catch (ArticleUnavailableException | CatalogueUnavailableException exception) {
            throw exception;
        } catch (RestClientException exception) {
            throw new CatalogueUnavailableException();
        }
    }
}
