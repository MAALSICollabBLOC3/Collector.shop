package com.collector.catalogue.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Le service revérifie lui-même chaque JWT, même derrière la gateway
 * (défense en profondeur) : s'il est joint directement, il reste protégé.
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                // CSRF désactivé volontairement : API sans état, sans cookie de session ;
                // le token est envoyé dans l'en-tête Authorization (un site tiers ne peut pas
                // l'ajouter à une requête), donc pas d'exposition au CSRF.
                // Alerte CodeQL « Disabled Spring CSRF protection » = faux positif pour ce cas.
                .csrf(csrf -> csrf.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // Pas de CORS ici : le navigateur ne parle qu'à la gateway, qui le gère.
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.GET, "/actuator/health/**").permitAll()
                        // Métriques lues par Prometheus (le service n'est pas exposé hors du cluster)
                        .requestMatchers(HttpMethod.GET, "/actuator/prometheus").permitAll()
                        // Exigence du sujet : le catalogue est consultable sans compte
                        .requestMatchers(HttpMethod.GET, "/catalogue/categories", "/catalogue/articles",
                                "/catalogue/articles/*").permitAll()
                        // Gestion de ses articles : réservée aux vendeurs
                        .requestMatchers("/catalogue/mes-articles").hasRole("VENDEUR")
                        .requestMatchers(HttpMethod.POST, "/catalogue/articles").hasRole("VENDEUR")
                        .requestMatchers(HttpMethod.PUT, "/catalogue/articles/*").hasRole("VENDEUR")
                        .requestMatchers(HttpMethod.DELETE, "/catalogue/articles/*").hasRole("VENDEUR")
                        .anyRequest().denyAll())
                .oauth2ResourceServer(oauth2 -> oauth2
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter())));
        return http.build();
    }

    private JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(new KeycloakRoleConverter());
        return converter;
    }
}
