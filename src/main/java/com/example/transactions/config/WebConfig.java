package com.example.transactions.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.CorsFilter;

import java.time.Duration;
import java.util.List;

@Configuration
public class WebConfig {

    /** CORS for local frontends (Vite, CRA, Next, Angular, ...): any port on localhost / 127.0.0.1. */
    @Bean
    public FilterRegistrationBean<CorsFilter> corsFilter() {
        CorsConfiguration cors = new CorsConfiguration();
        cors.setAllowedOriginPatterns(List.of(
                "http://localhost", "http://localhost:[*]", "http://127.0.0.1", "http://127.0.0.1:[*]"));
        cors.setAllowedMethods(List.of("GET", "HEAD", "POST", "PUT", "PATCH", "DELETE", "OPTIONS", "QUERY"));
        cors.setAllowedHeaders(List.of("Accept", "Content-Type", "If-Match", "If-None-Match",
                "traceparent", "tracestate", "X-Request-Id", "x-access-token"));
        cors.setExposedHeaders(List.of("ETag", "Location", "Link", "Allow", "Accept-Patch", "Accept-Query",
                "X-Total-Count", "traceparent", "tracestate", "X-Request-Id"));
        cors.setAllowCredentials(true);
        cors.setMaxAge(Duration.ofHours(24));

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", cors);
        FilterRegistrationBean<CorsFilter> registration = new FilterRegistrationBean<>(new CorsFilter(source));
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 1);
        return registration;
    }

    @Bean
    public OpenAPI openApi() {
        return new OpenAPI().info(new Info()
                .title("Transactions API")
                .version("1.0.0")
                .description("Simple RESTful transactions API for practising frontend frameworks"));
    }
}
