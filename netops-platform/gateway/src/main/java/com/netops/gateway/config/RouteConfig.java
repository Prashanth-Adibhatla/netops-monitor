package com.netops.gateway.config;

import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.reactive.CorsWebFilter;
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource;

@Configuration
public class RouteConfig {

    @Bean
    public RouteLocator routes(RouteLocatorBuilder builder) {
        return builder.routes()
                // Auth endpoints proxy straight to auth-server (login, jwks, token)
                .route("auth-server", r -> r.path("/api/auth/**")
                        .uri("http://auth-server:9000"))
                .route("oauth2-token", r -> r.path("/oauth2/**")
                        .uri("http://auth-server:9000"))

                // All incident/admin/health/simulator API calls go to netops-backend
                .route("netops-backend", r -> r.path(
                                "/api/incidents/**",
                                "/api/admin/**",
                                "/api/health/**",
                                "/api/simulator/**"
                        )
                        .uri("http://netops-backend:8080"))

                .build();
    }

    /** Allows the React Native Desktop app (and Android in dev/emulator) to call the gateway directly */
    @Bean
    public CorsWebFilter corsWebFilter() {
        CorsConfiguration corsConfig = new CorsConfiguration();
        corsConfig.setAllowedOriginPatterns(java.util.List.of("*"));
        corsConfig.setAllowedMethods(java.util.List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        corsConfig.setAllowedHeaders(java.util.List.of("*"));
        corsConfig.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", corsConfig);

        return new CorsWebFilter(source);
    }
}
