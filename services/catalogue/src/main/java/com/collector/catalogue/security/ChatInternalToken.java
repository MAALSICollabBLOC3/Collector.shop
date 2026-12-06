package com.collector.catalogue.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/** Authentification serveur-à-serveur indépendante du JWT utilisateur. */
@Component
public class ChatInternalToken {
    private final String expected;

    public ChatInternalToken(@Value("${chat.internal-token:}") String expected) {
        this.expected = expected == null ? "" : expected;
    }

    public boolean valide(String provided) {
        if (expected.length() < 32 || provided == null || provided.isBlank()) {
            return false;
        }
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                provided.getBytes(StandardCharsets.UTF_8));
    }
}
