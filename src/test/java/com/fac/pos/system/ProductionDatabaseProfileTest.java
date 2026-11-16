package com.fac.pos.system;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

/** Checks the actual shipped profile, not duplicated sample settings. */
class ProductionDatabaseProfileTest {
    @Test
    void productionRuntimeRequiresOwnDatabaseCredentialsAndNoFlywaySecrets() throws IOException {
        Map<?, ?> root;
        try (InputStream input = getClass().getResourceAsStream("/application-production.yml")) {
            assertNotNull(input, "Production configuration must be packaged");
            root = new Yaml().load(input);
        }
        Map<?, ?> spring = (Map<?, ?>) root.get("spring");
        Map<?, ?> datasource = (Map<?, ?>) spring.get("datasource");
        Map<?, ?> flyway = (Map<?, ?>) spring.get("flyway");
        Map<?, ?> jpa = (Map<?, ?>) spring.get("jpa");
        assertEquals("${DB_URL}", datasource.get("url"));
        assertEquals("${DB_APP_USER}", datasource.get("username"));
        assertEquals("${DB_APP_PASSWORD}", datasource.get("password"));
        assertEquals(Boolean.FALSE, flyway.get("enabled"));
        assertFalse(flyway.containsKey("user"));
        assertFalse(flyway.containsKey("password"));
        assertFalse(flyway.containsKey("url"));
        assertEquals("validate", ((Map<?, ?>) jpa.get("hibernate")).get("ddl-auto"));

        Map<?, ?> fac = (Map<?, ?>) root.get("fac");
        Map<?, ?> pos = (Map<?, ?>) fac.get("pos");
        Map<?, ?> security = (Map<?, ?>) pos.get("security");
        assertEquals(Boolean.TRUE, security.get("evidence-db-role-preflight-enabled"));
    }
}
