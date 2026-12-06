package com.collector.clients.service;

import com.collector.clients.dto.JetonPubliciteResponse;
import com.collector.clients.exception.JetonPubliciteIndisponibleException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Produit un jeton d'audience HS256 de courte durée.
 * Il contient uniquement les codes de catégories consentis : aucun sub, email,
 * pseudo, identifiant stable ou historique de navigation.
 */
@Service
public class JetonAudienceService {

    private static final String ENTETE = Base64.getUrlEncoder().withoutPadding()
            .encodeToString("{\"alg\":\"HS256\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
    private static final long DUREE_MINUTES = 10;

    private final String secret;

    public JetonAudienceService(@Value("${publicite.token-secret:}") String secret) {
        this.secret = secret;
    }

    public JetonPubliciteResponse creer(Set<String> interets) {
        byte[] cle = secret.getBytes(StandardCharsets.UTF_8);
        if (cle.length < 32 || secret.startsWith("change-me")) {
            throw new JetonPubliciteIndisponibleException();
        }

        Instant expiration = Instant.now().plus(DUREE_MINUTES, ChronoUnit.MINUTES);
        String categories = interets.stream()
                .filter(code -> code.matches("[a-z0-9-]{2,50}"))
                .sorted()
                .map(code -> "\"" + code + "\"")
                .collect(Collectors.joining(","));
        String charge = "{\"iss\":\"collector-clients\",\"aud\":\"collector-publicite\","
                + "\"exp\":" + expiration.getEpochSecond()
                + ",\"jti\":\"" + UUID.randomUUID() + "\""
                + ",\"interets\":[" + categories + "]}";
        String contenu = ENTETE + "." + Base64.getUrlEncoder().withoutPadding()
                .encodeToString(charge.getBytes(StandardCharsets.UTF_8));
        return new JetonPubliciteResponse(contenu + "." + signer(contenu, cle), expiration);
    }

    private static String signer(String contenu, byte[] cle) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(cle, "HmacSHA256"));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(
                    mac.doFinal(contenu.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("Impossible de signer le jeton d'audience.", e);
        }
    }
}
