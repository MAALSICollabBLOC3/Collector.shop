package com.collector.catalogue.controller;

import com.collector.catalogue.ads.PubliciteService;
import com.collector.catalogue.ads.PublicitesPartenairesResponse;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.concurrent.TimeUnit;

/** API server-to-server destinée aux sites partenaires ; la clé ne doit jamais être exposée au navigateur. */
@RestController
@RequestMapping("/publicite/partenaires")
@Validated
public class PublicitePartenaireController {

    private final PubliciteService publiciteService;

    public PublicitePartenaireController(PubliciteService publiciteService) {
        this.publiciteService = publiciteService;
    }

    @GetMapping("/{partenaire}/annonces")
    public ResponseEntity<PublicitesPartenairesResponse> annonces(
            @PathVariable String partenaire,
            @RequestHeader(name = "X-Partner-Key", required = false) String cle,
            @RequestHeader(name = "X-Collector-Audience-Token", required = false) String jetonAudience,
            @RequestParam(defaultValue = "3") @Min(1) @Max(10) int limite) {
        PublicitesPartenairesResponse resultat =
                publiciteService.generer(partenaire, cle, jetonAudience, limite);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header("Pragma", "no-cache")
                .body(resultat);
    }
}
