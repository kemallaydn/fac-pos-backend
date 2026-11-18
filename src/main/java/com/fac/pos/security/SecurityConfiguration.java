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
            .authorizeHttpRequests(authorize -> authorize
                .requestMatchers("/actuator/health", "/api/v1/system/ping").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/auth/me", "/api/v1/auth/context").authenticated()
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
