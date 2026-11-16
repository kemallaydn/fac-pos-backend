package com.fac.pos.synchronization.config;

import com.fac.pos.synchronization.port.ProviderReferenceAttestation;
import java.util.Optional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Fail-closed: no approved provider signer, no trusted reference binding. */
@Configuration(proxyBeanMethods = false)
public class DisabledProviderReferenceAttestationConfiguration {
    @Bean
    @ConditionalOnMissingBean(ProviderReferenceAttestation.class)
    ProviderReferenceAttestation disabledProviderReferenceAttestation() {
        return (expected, kind, evidence) -> Optional.empty();
    }
}
