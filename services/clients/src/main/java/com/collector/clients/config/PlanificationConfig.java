package com.collector.clients.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Active les tâches planifiées : publication de l'outbox sur Kafka (PublicateurEvenements). */
@Configuration
@EnableScheduling
public class PlanificationConfig {
}
