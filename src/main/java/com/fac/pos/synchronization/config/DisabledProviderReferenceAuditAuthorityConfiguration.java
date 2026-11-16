package com.fac.pos.synchronization.config;

import com.fac.pos.synchronization.port.ProviderReferenceAuditAuthority;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.access.AccessDeniedException;

/** No global operator authority is installed: every audit call is denied. */
@Configuration(proxyBeanMethods = false)
public class DisabledProviderReferenceAuditAuthorityConfiguration {
    @Bean
    @ConditionalOnMissingBean(ProviderReferenceAuditAuthority.class)
    ProviderReferenceAuditAuthority disabledProviderReferenceAuditAuthority() {
        return identity -> {
            throw new AccessDeniedException("Global provider vault audit denied");
        };
    }
}
