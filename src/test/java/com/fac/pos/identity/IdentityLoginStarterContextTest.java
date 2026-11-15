package com.fac.pos.identity;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.aes.identitylogin.security.IdentityLoginAuthenticationFilter;
import com.aes.identitylogin.core.model.LoginSession;
import com.aes.identitylogin.core.model.SessionStatus;
import com.aes.identitylogin.core.model.TokenIssuance;
import com.aes.identitylogin.core.port.LoginSessionStore;
import com.aes.identitylogin.core.port.TokenService;
import com.fac.pos.user.entity.PosUser;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.http.HttpHeaders;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import com.fac.pos.identity.adapter.CurrentPosIdentity;
import com.fac.pos.merchant.repository.MerchantRepository;
import com.fac.pos.user.repository.PosUserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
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
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping handlerMappings;

    @Autowired
    private TokenService tokenService;

    @Autowired
    private LoginSessionStore sessions;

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
    void authenticatedIdentityWithoutPosUserGetsForbidden() throws Exception {
        String jwt = activeToken("not-provisioned-" + UUID.randomUUID());
        mvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt))
            .andExpect(status().isForbidden());
    }

    @Test
    void activatedPosUserCanReadOnlyOwnIdentity() throws Exception {
        String externalId = "identity-" + UUID.randomUUID();
        PosUser user = users.saveAndFlush(new PosUser(UUID.randomUUID(), externalId, "Test Cashier", Instant.now()));
        String jwt = activeToken(externalId);
        mvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt)
                .header("X-Identity-Id", "forged-owner"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(user.getId().toString()))
            .andExpect(jsonPath("$.displayName").value("Test Cashier"));
    }

    @Test
    void inactiveSessionCannotAccessPosEndpoints() throws Exception {
        String jwt = tokenFor("identity-revoked-" + UUID.randomUUID(), SessionStatus.REVOKED);
        mvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt))
            .andExpect(status().isUnauthorized());
    }

    private String activeToken(String externalId) {
        return tokenFor(externalId, SessionStatus.ACTIVE);
    }

    private String tokenFor(String externalId, SessionStatus status) {
        Instant now = Instant.now();
        String sessionId = UUID.randomUUID().toString();
        String subject = "integration-test-user";
        String method = "PASSWORD";
        sessions.save(new LoginSession(
            sessionId, externalId, subject, method, List.of(), "ANDROID", "JUnit", "127.0.0.1",
            status, now, now, now.plusSeconds(3600), null, Map.of()));
        return tokenService.issueTokens(
            new TokenIssuance(externalId, sessionId, subject, method, List.of())).accessToken();
    }

    @Test
    void currentlyExposedV1ControllersMatchPublishedOpenApiPaths() {
        Set<String> exposedPaths = handlerMappings.getHandlerMethods().keySet().stream()
            .flatMap(mapping -> mapping.getPatternValues().stream())
            .filter(path -> path.startsWith("/api/v1/"))
            .collect(Collectors.toSet());
        assertEquals(Set.of("/api/v1/system/ping", "/api/v1/auth/me"), exposedPaths);
    }

    @Test
    void startupHasBothSharedIdentityAndPosRepositories() {
        assertNotNull(filter);
        assertNotNull(identity);
        assertNotNull(merchants);
        assertNotNull(users);
    }
}
