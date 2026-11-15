package com.fac.pos.integration.pms.config;

import com.fac.pos.catalog.port.PmsCatalogPort;
import com.fac.pos.integration.pms.adapter.JdkPmsJsonTransport;
import com.fac.pos.integration.pms.adapter.LegacyHttpPmsCatalogPort;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.json.JsonMapper;

/**
 * PMS connection must be deliberately enabled with secure environment-only
 * endpoint and authorization. Invalid config fails startup, never falls back to HTTP.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "fac.pos.pms", name = "enabled", havingValue = "true")
public class PmsClientConfiguration {

    @Bean
    PmsCatalogPort pmsCatalogPort(
            JsonMapper json,
            @Value("${fac.pos.pms.base-url:}") String baseUrl,
            @Value("${fac.pos.pms.authorization:}") String authorization) {
        return new LegacyHttpPmsCatalogPort(
            baseUrl, authorization, new JdkPmsJsonTransport(json));
    }
}
