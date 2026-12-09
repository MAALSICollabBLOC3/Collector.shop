package com.collector.catalogue.controller;

import com.collector.catalogue.dto.ChatArticleParticipantsResponse;
import com.collector.catalogue.security.ChatInternalToken;
import com.collector.catalogue.service.CatalogueService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Contrat privé du service Chat. Cette route n'est publiée ni par Gateway ni par Traefik ;
 * l'accès réseau est limité au pod Chat et le jeton interne constitue une seconde barrière.
 */
@RestController
@RequestMapping("/internal/chat")
public class ChatInternalController {
    private final CatalogueService catalogue;
    private final ChatInternalToken token;

    public ChatInternalController(CatalogueService catalogue, ChatInternalToken token) {
        this.catalogue = catalogue;
        this.token = token;
    }

    @GetMapping("/articles/{id}/participants")
    public ResponseEntity<ChatArticleParticipantsResponse> participants(
            @PathVariable UUID id,
            @RequestHeader(name = "X-Chat-Internal-Token", required = false) String providedToken) {
        if (!token.valide(providedToken)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        return ResponseEntity.ok().cacheControl(org.springframework.http.CacheControl.noStore())
                .body(catalogue.participantsPourChat(id));
    }
}
