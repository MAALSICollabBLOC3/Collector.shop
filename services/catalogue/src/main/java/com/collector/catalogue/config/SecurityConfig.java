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
                // API sans état : pas de cookie de session, token dans Authorization.
                .csrf(csrf -> csrf.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.GET, "/actuator/health/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/actuator/prometheus").permitAll()
                        // L'API partenaire s'authentifie avec sa propre clé X-Partner-Key.
                        // Elle ne reçoit pas de données de profil sans jeton d'audience consenti.
                        .requestMatchers(HttpMethod.GET, "/publicite/partenaires/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/internal/chat/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/catalogue/categories", "/catalogue/articles",
                                "/catalogue/articles/*").permitAll()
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
