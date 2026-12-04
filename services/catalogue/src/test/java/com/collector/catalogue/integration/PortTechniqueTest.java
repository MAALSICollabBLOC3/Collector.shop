package com.collector.catalogue.integration;

import com.collector.catalogue.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalManagementPort;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Santé et métriques sont servies sur le port technique (lu par Kubernetes et Prometheus),
 * jamais sur le port de l'API : elles ne peuvent pas sortir du cluster par l'Ingress.
 * Vrai serveur HTTP sur des ports aléatoires.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "management.server.port=0",
                // L'export des métriques est désactivé par défaut dans les tests Spring Boot
                "management.prometheus.metrics.export.enabled=true"
        })
@Import(TestcontainersConfiguration.class)
class PortTechniqueTest {

    private static final HttpClient HTTP = HttpClient.newHttpClient();

    @LocalServerPort
    private int portApi;

    @LocalManagementPort
    private int portTechnique;

    @Test
    void laSanteEstPubliqueSurLePortTechnique() throws Exception {
        HttpResponse<String> reponse = get(portTechnique, "/actuator/health/readiness");

        assertThat(reponse.statusCode()).isEqualTo(200);
        assertThat(reponse.body()).contains("UP");
    }

    @Test
    void lesMetriquesPrometheusSontPubliquesSurLePortTechnique() throws Exception {
        HttpResponse<String> reponse = get(portTechnique, "/actuator/prometheus");

        assertThat(reponse.statusCode()).isEqualTo(200);
        // Métriques de la JVM, étiquetées avec le nom du service (pour Grafana)
        assertThat(reponse.body()).contains("jvm_memory_used_bytes", "application=\"catalogue\"");
    }

    @Test
    void niLaSanteNiLesMetriquesNeSontSurLePortDeLApi() throws Exception {
        assertThat(get(portApi, "/actuator/prometheus").statusCode()).isNotEqualTo(200);
        assertThat(get(portApi, "/actuator/health").statusCode()).isNotEqualTo(200);
    }

    @Test
    void lesAutresEndpointsActuatorRestentFermes() throws Exception {
        // Seuls health et prometheus sont exposés : env, beans, etc. ne doivent pas l'être
        assertThat(get(portTechnique, "/actuator/env").statusCode()).isNotEqualTo(200);
    }

    private static HttpResponse<String> get(int port, String chemin) throws IOException, InterruptedException {
        HttpRequest requete = HttpRequest.newBuilder(URI.create("http://localhost:" + port + chemin)).build();
        return HTTP.send(requete, HttpResponse.BodyHandlers.ofString());
    }
}
