package com.fac.pos.security;

import com.aes.identitylogin.security.IdentityLoginAuthenticationFilter;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;

@Configuration
public class SecurityConfiguration {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http,
                                           IdentityLoginAuthenticationFilter identityFilter) throws Exception {
        return http
            .sessionManagement(sessions -> sessions.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .addFilterBefore(identityFilter, AnonymousAuthenticationFilter.class)
            // This is a stateless bearer-only API; grant CSRF exemption to
            // exactly the admitted non-cookie authentication endpoints.
            .csrf(csrf -> csrf.ignoringRequestMatchers(
                "/api/v1/auth/password-login", "/api/v1/auth/logout",
                "/api/v1/identity-drafts", "/api/v1/identity-drafts/*",
                "/api/v1/internal-catalog/products", "/api/v1/internal-catalog/products/*",
                "/api/v1/internal-catalog/products/*/disable",
                "/api/v1/internal-catalog/products/*/barcodes",
                "/api/v1/internal-category-proposals",
                "/api/v1/internal-category-proposals/products/*",
                "/api/v1/internal-category-proposals/*/reviews",
                "/api/v1/internal-unit-proposals",
                "/api/v1/internal-stock-count-proposals",
                "/api/v1/internal-price-drafts", "/api/v1/internal-price-drafts/*",
                "/api/v1/financial-actions/pending/*/reject", "/api/v1/sale-recovery/review-requests/*/submit"))
            .authorizeHttpRequests(authorize -> authorize
                .requestMatchers("/actuator/health", "/api/v1/system/ping").permitAll()
                .requestMatchers(HttpMethod.GET,
                    "/api/v1/merchants/*/operators",
                    "/api/v1/merchants/*/audit-events",
                    "/api/v1/reconciliation/open-cases", "/api/v1/reports/day-sales", "/api/v1/reports/day-sales-with-refunds", "/api/v1/reports/day-sales-with-refunds-and-cash", "/api/v1/financial-actions/pending", "/api/v1/financial-actions/pending/*", "/api/v1/financial-actions/pending/*/status", "/api/v1/financial-actions/history", "/api/v1/sale-recovery/status", "/api/v1/sale-recovery/reconciliation", "/api/v1/sale-recovery/evidence", "/api/v1/sale-recovery/review-requests", "/api/v1/sale-recovery/review-requests/*").authenticated()
                .requestMatchers(HttpMethod.POST, "/api/v1/financial-actions/pending/*/reject", "/api/v1/sale-recovery/review-requests/*/submit").authenticated()
                .requestMatchers(HttpMethod.GET, "/api/v1/auth/me", "/api/v1/auth/context",
                    "/api/v1/catalog/items/lookup", "/api/v1/internal-catalog/items/lookup",
                    "/api/v1/internal-catalog/items/search",
                    "/api/v1/internal-catalog/products",
                    "/api/v1/internal-category-proposals",
                    "/api/v1/internal-category-proposals/products/*",
                    "/api/v1/internal-category-proposals/*/products",
                    "/api/v1/internal-category-proposals/*/reviews",
                    "/api/v1/internal-category-proposals/*/reviews/*",
                    "/api/v1/internal-stock-count-proposals",
                    "/api/v1/internal-stock-count-proposals/compare",
                    "/api/v1/internal-stock-count-proposals/*",
                    "/api/v1/internal-unit-proposals",
                    "/api/v1/internal-unit-proposals/*",
                    "/api/v1/internal-unit-conversion-proposals",
                    "/api/v1/internal-unit-conversion-proposals/*",
                    "/api/v1/internal-catalog/products/*", "/api/v1/internal-price-drafts",
                    "/api/v1/internal-price-drafts/*",
                    "/api/v1/internal-price-reviews/*/readiness",
                    "/api/v1/terminals/eligible",
                    "/api/v1/identity-drafts", "/api/v1/identity-drafts/*").authenticated()
                .requestMatchers(HttpMethod.POST, "/api/v1/identity-drafts",
                    "/api/v1/internal-catalog/products",
                    "/api/v1/internal-category-proposals",
                    "/api/v1/internal-category-proposals/products/*",
                    "/api/v1/internal-category-proposals/*/reviews",
                    "/api/v1/internal-stock-count-proposals",
                    "/api/v1/internal-unit-proposals",
                    "/api/v1/internal-price-drafts").authenticated()
                .requestMatchers(HttpMethod.PATCH,
                    "/api/v1/internal-catalog/products/*",
                    "/api/v1/internal-price-drafts/*").authenticated()
                .requestMatchers(HttpMethod.POST,
                    "/api/v1/internal-catalog/products/*/disable",
                    "/api/v1/internal-catalog/products/*/barcodes").authenticated()
                .requestMatchers(HttpMethod.PUT, "/api/v1/identity-drafts/*").authenticated()
                .requestMatchers(HttpMethod.DELETE, "/api/v1/identity-drafts/*").authenticated()
                .requestMatchers(HttpMethod.POST, "/api/v1/auth/password-login").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/v1/auth/logout").authenticated()
                .anyRequest().denyAll())
            .exceptionHandling(errors -> errors
                .authenticationEntryPoint((request, response, failure) ->
                    response.sendError(HttpServletResponse.SC_UNAUTHORIZED))
                .accessDeniedHandler((request, response, failure) ->
                    response.sendError(HttpServletResponse.SC_FORBIDDEN)))
            .build();
    }

    /**
     * The starter's authentication filter must run INSIDE the Spring Security chain.
     * Do not also register it as an independent servlet filter; that would run
     * before/after authorization at the wrong stage or twice.
     */
    @Bean(name = "identityLoginAuthenticationFilterRegistration")
    FilterRegistrationBean<IdentityLoginAuthenticationFilter> identityFilterRegistration(
            IdentityLoginAuthenticationFilter identityFilter) {
        FilterRegistrationBean<IdentityLoginAuthenticationFilter> registration =
            new FilterRegistrationBean<>(identityFilter);
        registration.setEnabled(false);
        return registration;
    }
}
