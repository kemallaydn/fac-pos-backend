package com.fac.pos.contract;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fac.pos.system.SystemController;
import com.fac.pos.authorization.controller.CurrentPosContextController;
import com.fac.pos.user.controller.CurrentPosUserController;
import java.io.InputStream;
import java.util.Map;
import java.util.Set;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

/**
 * A generated mobile client must only advertise HTTP methods actually shipped.
 * Future schemas are explicitly non-binding and must not become public routes.
 */
class OpenApiV1ContractTest {
    private Map<?, ?> contract() {
        try (InputStream input = getClass().getResourceAsStream("/contracts/openapi/fac-pos-v1.yaml")) {
            assertNotNull(input, "Published OpenAPI file missing from resources");
            return new Yaml().load(input);
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void declaresOnlyShippedReadOnlyEndpoints() {
        Map<?, ?> spec = contract();
        assertEquals("3.1.0", spec.get("openapi"));
        Map<?, ?> paths = map(spec.get("paths"));
        assertEquals(Set.of("/api/v1/system/ping", "/api/v1/auth/me", "/api/v1/auth/context"), paths.keySet());
        for (var path : paths.values()) {
            Map<?, ?> operations = map(path);
            assertEquals(Set.of("get"), operations.keySet(), "No unimplemented mutations in v1");
            Map<?, ?> get = map(operations.get("get"));
            assertTrue(map(get.get("responses")).containsKey("200"));
        }
    }

    @Test
    void advertisedPathsMatchTheVersionedControllerAnnotations() throws Exception {
        RequestMapping systemRoot = SystemController.class.getAnnotation(RequestMapping.class);
        GetMapping ping = SystemController.class.getMethod("ping").getAnnotation(GetMapping.class);
        RequestMapping authRoot = CurrentPosUserController.class.getAnnotation(RequestMapping.class);
        GetMapping me = CurrentPosUserController.class.getMethod(
            "me", Authentication.class).getAnnotation(GetMapping.class);

        assertNotNull(systemRoot);
        assertNotNull(ping);
        RequestMapping contextRoot = CurrentPosContextController.class.getAnnotation(RequestMapping.class);
        GetMapping context = CurrentPosContextController.class.getMethod(
            "context", Authentication.class).getAnnotation(GetMapping.class);

        assertNotNull(authRoot);
        assertNotNull(me);
        assertNotNull(contextRoot);
        assertNotNull(context);
        Set<String> annotatedRoutes = Set.of(
            systemRoot.value()[0] + ping.value()[0],
            authRoot.value()[0] + me.value()[0],
            contextRoot.value()[0] + context.value()[0]);
        assertEquals(map(contract().get("paths")).keySet(), annotatedRoutes);
    }

    @Test
    void matchesActualIdentityResponseAndSecurityBoundary() {
        Map<?, ?> spec = contract();
        Map<?, ?> paths = map(spec.get("paths"));
        Map<?, ?> me = map(map(paths.get("/api/v1/auth/me")).get("get"));
        Map<?, ?> ping = map(map(paths.get("/api/v1/system/ping")).get("get"));
        Map<?, ?> context = map(map(paths.get("/api/v1/auth/context")).get("get"));
        assertEquals(Map.of("bearerAuth", java.util.List.of()), ((java.util.List<?>) me.get("security")).getFirst());
        assertEquals(java.util.List.of(), ping.get("security"));
        assertEquals(Map.of("bearerAuth", java.util.List.of()),
            ((java.util.List<?>) context.get("security")).getFirst());

        Map<?, ?> responses = map(me.get("responses"));
        assertEquals(Set.of("200", "401", "403"), responses.keySet());
        assertFalse(map(responses.get("401")).containsKey("content"),
            "Do not claim an error body that current security chain does not implement");
        assertFalse(map(responses.get("403")).containsKey("content"));
        Map<?, ?> schemas = map(map(spec.get("components")).get("schemas"));
        Map<?, ?> user = map(schemas.get("CurrentPosUser"));
        assertEquals(Set.of("id", "displayName"), Set.copyOf((java.util.List<?>) user.get("required")));
        assertEquals("uuid", map(map(user.get("properties")).get("id")).get("format"));
        Map<?, ?> authorized = map(schemas.get("CurrentPosContext"));
        assertEquals(Set.of("userId", "merchants"), Set.copyOf((java.util.List<?>) authorized.get("required")));
    }

    @Test
    void futureErrorAndFinancialSchemasAreExplicitlyNotImplemented() {
        Map<?, ?> schemas = map(map(contract().get("components")).get("schemas"));
        for (String name : Set.of("ApiError", "ExternalOutcome", "FinancialOperationState")) {
            assertEquals("PROPOSED", map(schemas.get(name)).get("x-fac-lifecycle"));
        }
        Map<?, ?> operation = map(schemas.get("FinancialOperationState"));
        assertTrue(((java.util.List<?>) operation.get("enum")).contains("RECONCILIATION_REQUIRED"));
        Map<?, ?> outcome = map(schemas.get("ExternalOutcome"));
        assertTrue(((java.util.List<?>) outcome.get("enum")).contains("UNKNOWN"));
    }

    private static Map<?, ?> map(Object object) {
        assertTrue(object instanceof Map<?, ?>, "Expected a YAML mapping, got: " + object);
        return (Map<?, ?>) object;
    }
}
