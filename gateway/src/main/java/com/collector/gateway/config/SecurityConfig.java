package com.collector.gateway.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.reactive.CorsConfigurationSource;
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource;

import java.time.Duration;
import java.util.List;

/**
 * Premier contrôle de toute requête entrante :
 * - CORS : seul le front autorisé peut appeler l'API depuis un navigateur ;
 * - JWT : toute route non publique exige un token Keycloak valide.
 * Les services revérifient le token et contrôlent les rôles (défense en profondeur).
 */
@Configuration
@EnableWebFluxSecurity
public class SecurityConfig {

    @Bean
    SecurityWebFilterChain securityWebFilterChain(ServerHttpSecurity http) {
        http
                .csrf(ServerHttpSecurity.CsrfSpec::disable)
                .cors(Customizer.withDefaults())
                .authorizeExchange(exchange -> exchange
                        .pathMatchers(HttpMethod.GET, "/actuator/health/**").permitAll()
                        .pathMatchers(HttpMethod.GET, "/actuator/prometheus").permitAll()
                        // L'API partenaire est protégée par X-Partner-Key côté catalogue.
                        .pathMatchers(HttpMethod.GET, "/api/publicite/partenaires/**").permitAll()
                        // Le token CSRF n'ouvre aucun accès métier ; il prépare le double-submit cookie.
                        .pathMatchers(HttpMethod.GET, "/api/chat/csrf").permitAll()
                        .pathMatchers(HttpMethod.GET, "/api/catalogue/**").permitAll()
                        .pathMatchers("/api/**").authenticated()
                        .anyExchange().denyAll())
                .oauth2ResourceServer(oauth2 -> oauth2.jwt(Customizer.withDefaults()));
        return http.build();
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource(
            @Value("${collector.cors.allowed-origins}") List<String> origines) {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(origines);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept-Language", "X-XSRF-TOKEN"));
        // Uniquement les origines explicites de la configuration peuvent envoyer le cookie CSRF.
        config.setAllowCredentials(true);
        config.setMaxAge(Duration.ofHours(1));

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);
        return source;
    }
}
