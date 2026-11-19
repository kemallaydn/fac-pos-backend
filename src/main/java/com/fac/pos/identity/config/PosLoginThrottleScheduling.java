package com.fac.pos.identity.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Only opt-in staging instances perform retention pruning.
 * The production password sign-in gate is forcibly disabled separately.
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(
    prefix = "fac.pos.identity",
    name = "password-login-enabled",
    havingValue = "true")
public class PosLoginThrottleScheduling {
}
