package com.collector.gateway;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.web.reactive.server.WebTestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.springSecurity;

/**
 * Vérifie que les métriques sont lisibles par Prometheus (sans token),
 * comme l'attend le ServiceMonitor k8s/monitoring/servicemonitors.yaml.
 * L'export des métriques est désactivé par défaut dans les tests Spring Boot :
 * on le réactive ici pour Prometheus.
 */
@SpringBootTest(properties = "management.prometheus.metrics.export.enabled=true")
class MetriquesPrometheusTest {

    @Autowired
    private ApplicationContext contexte;

    private WebTestClient client;

    @BeforeEach
    void preparerClient() {
        client = WebTestClient.bindToApplicationContext(contexte)
                .apply(springSecurity())
                .configureClient()
                .build();
    }

    @Test
    void lesMetriquesSontPubliquesAuFormatPrometheus() {
        // Une requête préalable pour que la métrique HTTP existe
        client.get().uri("/actuator/health").exchange().expectStatus().isOk();

        String corps = client.get().uri("/actuator/prometheus").exchange()
                .expectStatus().isOk()
                .expectBody(String.class).returnResult().getResponseBody();

        assertThat(corps)
                .contains("http_server_requests_seconds")
                .contains("application=\"gateway\"");
    }
}
