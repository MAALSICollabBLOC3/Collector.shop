package com.collector.chat.controller;

import com.collector.chat.dto.CreateConversationRequest;
import com.collector.chat.dto.CreateMessageRequest;
import com.collector.chat.dto.ConversationResponse;
import com.collector.chat.dto.MessagesPageResponse;
import com.collector.chat.dto.SendMessageResponse;
import com.collector.chat.dto.UnreadCountResponse;
import com.collector.chat.service.ChatService;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/chat")
public class ChatController {
    private final ChatService chat;

    public ChatController(ChatService chat) {
        this.chat = chat;
    }

    /**
     * Initialise le cookie CSRF pour le client SPA. Le token n'accorde aucun droit :
     * les routes métier continuent d'exiger un JWT et le contrôle de participant.
     */
    @GetMapping("/csrf")
    public ResponseEntity<CsrfTokenResponse> csrf(CsrfToken csrfToken) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new CsrfTokenResponse(csrfToken.getToken()));
    }

    @PostMapping("/conversations")
    public ResponseEntity<ConversationResponse> ouvrir(
            JwtAuthenticationToken authentication,
            @Valid @RequestBody CreateConversationRequest request) {
        ConversationResponse response = chat.ouvrir(userId(authentication), roles(authentication), request.articleId());
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore()).body(response);
    }

    @GetMapping("/conversations")
    public ResponseEntity<?> lister(JwtAuthenticationToken authentication) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(chat.lister(userId(authentication)));
    }

    @GetMapping("/conversations/{id}/messages")
    public ResponseEntity<MessagesPageResponse> historique(
            JwtAuthenticationToken authentication,
            @PathVariable UUID id,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        MessagesPageResponse response = chat.historique(userId(authentication), id, page, size);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(response);
    }

    @PostMapping("/conversations/{id}/messages")
    public ResponseEntity<SendMessageResponse> envoyer(
            JwtAuthenticationToken authentication,
            @PathVariable UUID id,
            @Valid @RequestBody CreateMessageRequest request) {
        SendMessageResponse response = chat.envoyer(userId(authentication), id, request.content());
        HttpStatus status = response.accepted() ? HttpStatus.CREATED : HttpStatus.UNPROCESSABLE_ENTITY;
        return ResponseEntity.status(status).cacheControl(CacheControl.noStore()).body(response);
    }

    @GetMapping("/unread-count")
    public ResponseEntity<UnreadCountResponse> nonLus(JwtAuthenticationToken authentication) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new UnreadCountResponse(chat.nombreNonLus(userId(authentication))));
    }

    private static UUID userId(JwtAuthenticationToken authentication) {
        return UUID.fromString(authentication.getToken().getSubject());
    }

    private static Set<String> roles(JwtAuthenticationToken authentication) {
        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(authority -> authority.startsWith("ROLE_"))
                .map(authority -> authority.substring("ROLE_".length()))
                .collect(Collectors.toUnmodifiableSet());
    }
}
