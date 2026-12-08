package com.collector.clients.evenement;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

/**
 * Le service clients possède le topic des pseudos : il le crée au démarrage s'il n'existe pas.
 * Topic compacté : Kafka garde au moins le dernier pseudo de chaque client (clé = id du client),
 * un nouveau consommateur peut donc reconstruire toute la liste en relisant le topic depuis le début.
 */
@Configuration(proxyBeanMethods = false)
class KafkaTopicsConfig {

    @Bean
    NewTopic topicPseudos(@Value("${collector.kafka.topic-pseudos}") String nom) {
        return TopicBuilder.name(nom).partitions(3).replicas(1).compact().build();
    }
}
