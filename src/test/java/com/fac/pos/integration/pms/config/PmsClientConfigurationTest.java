package com.fac.pos.integration.pms.config;

import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class PmsClientConfigurationTest {
    private final PmsClientConfiguration configuration = new PmsClientConfiguration();

    @Test
    void noCredentialsOrNonHttpsConfigurationFailsClosed() {
        JsonMapper mapper = JsonMapper.builder().build();
        assertThrows(IllegalArgumentException.class, () ->
            configuration.pmsCatalogPort(mapper, "https://pms.example.com/api/", ""));
        assertThrows(IllegalArgumentException.class, () ->
            configuration.pmsCatalogPort(mapper, "http://pms.example.com/api/", "Basic dummy"));
    }
}
