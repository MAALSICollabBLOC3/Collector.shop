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
                // CSRF désactivé volontairement : l'API n'utilise pas de cookie de session,
                // le token est envoyé dans l'en-tête Authorization (un site tiers ne peut pas
                // l'ajouter à une requête). Le réactiver ferait refuser (403) tous les PUT du front.
                // Alerte CodeQL « Disabled Spring CSRF protection » = faux positif pour ce cas.
                .csrf(ServerHttpSecurity.CsrfSpec::disable)
                // Le CORS est traité avant l'authentification, sinon les requêtes
                // "preflight" du navigateur (sans token) seraient rejetées.
                .cors(Customizer.withDefaults())
                .authorizeExchange(exchange -> exchange
                        .pathMatchers(HttpMethod.GET, "/actuator/health/**").permitAll()
                        // Métriques lues par Prometheus depuis le cluster. Ne pas exposer à
                        // Internet : l'Ingress ne doit router que /api/** vers la gateway.
                        .pathMatchers(HttpMethod.GET, "/actuator/prometheus").permitAll()
                        // Exigence du sujet : le catalogue est consultable sans compte (service à venir)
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
        config.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept-Language"));
        // Le token voyage dans l'en-tête Authorization, pas dans un cookie
        config.setAllowCredentials(false);
        config.setMaxAge(Duration.ofHours(1));

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);
        return source;
    }
}
