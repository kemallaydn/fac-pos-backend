package com.fac.pos.synchronization.config;

import com.fac.pos.synchronization.port.AcquirerStatusProbe;
import com.fac.pos.synchronization.port.TmsStatusProbe;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Default adapters have zero network activity and cannot infer a payment
 * outcome from a mobile TMS receipt, local status or empty provider response.
 */
@Configuration(proxyBeanMethods = false)
public class DisabledReconciliationProbeConfiguration {
    @Bean
    @ConditionalOnMissingBean(AcquirerStatusProbe.class)
    AcquirerStatusProbe disabledAcquirerStatusProbe() {
        return ignored -> AcquirerStatusProbe.Observation.UNKNOWN;
    }

    @Bean
    @ConditionalOnMissingBean(TmsStatusProbe.class)
    TmsStatusProbe disabledTmsStatusProbe() {
        return ignored -> TmsStatusProbe.Observation.UNKNOWN;
    }
}
