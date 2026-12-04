package com.collector.catalogue.integration;

import com.collector.catalogue.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Vérifie que les métriques sont lisibles par Prometheus (sans token),
 * comme l'attend le ServiceMonitor k8s/monitoring/servicemonitors.yaml.
 * L'export des métriques est désactivé par défaut dans les tests Spring Boot :
 * on le réactive ici pour Prometheus.
 */
@SpringBootTest(properties = "management.prometheus.metrics.export.enabled=true")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class MetriquesPrometheusTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void lesMetriquesSontPubliquesAuFormatPrometheus() throws Exception {
        mockMvc.perform(get("/actuator/prometheus"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("jvm_memory_used_bytes")))
                .andExpect(content().string(containsString("application=\"catalogue\"")));
    }

    @Test
    void lesAutresEndpointsActuatorRestentFermes() throws Exception {
        // Seuls health et prometheus sont exposés : env, beans, etc. ne doivent pas l'être
        mockMvc.perform(get("/actuator/env"))
                .andExpect(status().is4xxClientError());
    }
}
