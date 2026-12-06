package com.collector.chat.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;

@Configuration
@EnableWebSecurity
public class SecurityConfig {
    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        CookieCsrfTokenRepository csrfRepository = new CookieCsrfTokenRepository();
        csrfRepository.setCookiePath("/");
        // Angular reçoit le token via le JSON de /chat/csrf, pas en lisant le cookie.
        // Le cookie reste donc HttpOnly et n'est pas accessible depuis JavaScript.
        csrfRepository.setCookieCustomizer(cookie -> cookie.httpOnly(true).sameSite("Lax"));

        http.csrf(csrf -> csrf
                        .csrfTokenRepository(csrfRepository)
                        // Angular reçoit le token du endpoint /chat/csrf et le renvoie
                        // dans X-XSRF-TOKEN ; le handler attend ici le token non masqué.
                        .csrfTokenRequestHandler(new CsrfTokenRequestAttributeHandler()))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.GET, "/chat/csrf").permitAll()
                        .requestMatchers(HttpMethod.GET, "/actuator/health/**", "/actuator/prometheus").permitAll()
                        .anyRequest().authenticated())
                .oauth2ResourceServer(resource -> resource.jwt(jwt -> jwt.jwtAuthenticationConverter(converter())));
        // OAuth2ResourceServer ignore le filtre CSRF standard pour Authorization: Bearer.
        // Ce filtre conserve le double-submit explicite pour les mutations SPA de Chat.
        http.addFilterAfter(new DoubleSubmitCsrfFilter(), BearerTokenAuthenticationFilter.class);
        return http.build();
    }

    private JwtAuthenticationConverter converter() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(new KeycloakRoleConverter());
        return converter;
    }
}
