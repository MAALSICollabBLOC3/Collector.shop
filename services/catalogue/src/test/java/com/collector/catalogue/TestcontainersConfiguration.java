package com.collector.catalogue;

import com.github.dockerjava.api.command.InspectContainerResponse;
import java.io.IOException;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

	@Bean
	@ServiceConnection
	PostgreSQLContainer postgresContainer() {
		return new PostgreSQLContainer(DockerImageName.parse("postgres:16-alpine"));
	}

	@Bean
	@ServiceConnection
	KafkaContainer kafkaContainer() {
		return new RaceSafeKafkaContainer(DockerImageName.parse("apache/kafka:4.1.1"));
	}

	private static final class RaceSafeKafkaContainer extends KafkaContainer {

		private RaceSafeKafkaContainer(DockerImageName image) {
			super(image);
			withCommand("sh", "-c",
					"while [ ! -f /tmp/testcontainers_start.sh.ready ]; do sleep 0.1; done; /tmp/testcontainers_start.sh");
		}

		@Override
		protected void containerIsStarting(InspectContainerResponse containerInfo) {
			super.containerIsStarting(containerInfo);
			try {
				execInContainer("touch", "/tmp/testcontainers_start.sh.ready");
			} catch (IOException e) {
				throw new IllegalStateException("Unable to signal that the Kafka startup script is ready", e);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				throw new IllegalStateException("Interrupted while signaling Kafka startup script readiness", e);
			}
		}
	}

}
