package com.collector.catalogue.ads;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;

/** Vérifie la signature et la durée de vie du jeton d'audience émis par le service clients. */
@Component
public class JetonAudienceVerifier {

    private static final Pattern CATEGORIE = Pattern.compile("[a-z0-9-]{2,50}");
    private final String secret;
    private final ObjectMapper json;

    public JetonAudienceVerifier(@Value("${publicite.token-secret:}") String secret, ObjectMapper json) {
        this.secret = secret;
        this.json = json;
    }

    /** Un jeton absent signifie un ciblage contextuel ; un jeton fourni mais invalide est refusé. */
    public Set<String> verifier(String jeton) {
        if (jeton == null || jeton.isBlank()) {
            return Set.of();
        }
        try {
            if (jeton.length() > 4096 || secret.getBytes(StandardCharsets.UTF_8).length < 32
                    || secret.startsWith("change-me")) {
                throw new JetonAudienceInvalideException();
            }
            String[] morceaux = jeton.split("\\.", -1);
            if (morceaux.length != 3) {
                throw new JetonAudienceInvalideException();
            }

            JsonNode entete = json.readTree(Base64.getUrlDecoder().decode(morceaux[0]));
            if (!"HS256".equals(entete.path("alg").asText())
                    || !"JWT".equals(entete.path("typ").asText())) {
                throw new JetonAudienceInvalideException();
            }

            byte[] signatureAttendue = signer(morceaux[0] + "." + morceaux[1]);
            byte[] signatureRecue = Base64.getUrlDecoder().decode(morceaux[2]);
            if (!MessageDigest.isEqual(signatureAttendue, signatureRecue)) {
                throw new JetonAudienceInvalideException();
            }

            JsonNode charge = json.readTree(Base64.getUrlDecoder().decode(morceaux[1]));
            if (!"collector-clients".equals(charge.path("iss").asText())
                    || !"collector-publicite".equals(charge.path("aud").asText())
                    || !charge.path("exp").canConvertToLong()
                    || charge.path("exp").asLong() <= System.currentTimeMillis() / 1000
                    || !charge.path("interets").isArray()
                    || charge.path("interets").size() > 20) {
                throw new JetonAudienceInvalideException();
            }

            Set<String> interets = new HashSet<>();
            for (JsonNode categorie : charge.path("interets")) {
                String code = categorie.asText("");
                if (!CATEGORIE.matcher(code).matches()) {
                    throw new JetonAudienceInvalideException();
                }
                interets.add(code);
            }
            return Set.copyOf(interets);
        } catch (JetonAudienceInvalideException e) {
            throw e;
        } catch (Exception e) {
            throw new JetonAudienceInvalideException();
        }
    }

    private byte[] signer(String contenu) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return mac.doFinal(contenu.getBytes(StandardCharsets.UTF_8));
    }
}
