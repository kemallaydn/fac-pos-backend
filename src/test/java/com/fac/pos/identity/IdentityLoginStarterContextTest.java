package com.fac.pos.identity;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.aes.identitylogin.security.IdentityLoginAuthenticationFilter;
import com.fac.pos.identity.adapter.CurrentPosIdentity;
import com.fac.pos.merchant.repository.MerchantRepository;
import com.fac.pos.user.repository.PosUserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Integration gate: released identity-login schema, starter, FAC POS repos and Flyway. */
@Testcontainers
@AutoConfigureMockMvc
@SpringBootTest(properties = {
    "identity.login.jwt.secret=integration-test-secret-longer-than-32-characters",
    "identity.login.web.enabled=false",
    "identity.login.security.filter-enabled=false"
})
class IdentityLoginStarterContextTest {
    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        properties.add("spring.datasource.username", POSTGRES::getUsername);
        properties.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired
    private MockMvc mvc;

    @Autowired
    private IdentityLoginAuthenticationFilter filter;

    @Autowired
    private CurrentPosIdentity identity;

    @Autowired
    private MerchantRepository merchants;

    @Autowired
    private PosUserRepository users;

    @Test
    void unauthenticatedRequestCannotTrustForgedIdentityHeader() throws Exception {
        mvc.perform(get("/api/v1/auth/me"))
            .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/auth/me").header("X-Identity-Id", "owner"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void startupHasBothSharedIdentityAndPosRepositories() {
        assertNotNull(filter);
        assertNotNull(identity);
        assertNotNull(merchants);
        assertNotNull(users);
    }
}
