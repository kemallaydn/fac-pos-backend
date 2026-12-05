package com.fac.pos.system;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

/**
 * Release invariant: staging financial foundations must not flip any
 * default-off payment/provider/device-trust feature on in application.yml.
 *
 * Loads the packaged YAML, not a copied fixture. This deliberately ignores
 * CI/host environment variables so an exported flag cannot hide an unsafe
 * checked-in default. Changing a default requires an explicit reviewed gate.
 */
class FinancialSafetyDefaultsTest {
    private static final List<String> MUST_REMAIN_DEFAULT_OFF = List.of(
        "fac.pos.sources.policy-proposal-enabled",
        "fac.pos.sources.policy-readiness-enabled",
        "fac.pos.sources.policy-review-claim-enabled",
        "fac.pos.sources.outage-assessment-enabled",
        "fac.pos.sources.external-evidence-intake-enabled",
        "fac.pos.sources.external-artifact-digest-assessment-enabled",
        "fac.pos.security.evidence-db-role-preflight-enabled",
        "fac.pos.sales.reservation-enabled",
        "fac.pos.sales.reconciliation-enabled",
        "fac.pos.sales.recovery-status-enabled",
        "fac.pos.sales.reconciliation-review-enabled",
        "fac.pos.sales.day-report-enabled",
        "fac.pos.sales.financial-review-enabled",
        "fac.pos.sales.financial-reject-enabled",
        "fac.pos.sales.status-probe-enabled",
        "fac.pos.sales.provider-reference-binding-enabled",
        "fac.pos.sales.provider-reference-vault-enabled",
        "fac.pos.sales.provider-reference-readiness-enabled",
        "fac.pos.sales.provider-v1-safety-preflight-enabled",
        "fac.pos.sales.provider-v2-integrity-audit-enabled",
        "fac.pos.sales.provider-reference-rotation-enabled",
        "fac.pos.sales.provider-reference-resolution-enabled",
        "fac.pos.pms.enabled",
        "fac.pos.terminal.activation-enabled",
        "fac.pos.terminal.device-trust.registry-enabled",
        "fac.pos.terminal.device-trust.authority-enabled",
        "identity.login.web.enabled",
        "fac.pos.identity.password-login-enabled",
        "fac.pos.provisioning.operator-provisioning-enabled"
    );

    @Test
    void allFinancialAndDeviceTrustFeaturesRemainDefaultDisabled() throws IOException {
        Map<?, ?> yaml = loadApplicationYaml();
        for (String path : MUST_REMAIN_DEFAULT_OFF) {
            Object actual = lookup(yaml, path);
            boolean safe = Boolean.FALSE.equals(actual)
                || (actual instanceof String text
                    && text.matches("\\$\\{[A-Z][A-Z0-9_]*:false\\}"));
            assertTrue(safe, () -> path + " must default to false in application.yml");
        }
    }

    @Test
    void v2WriteCutoverMustRemainExplicitOptIn() throws IOException {
        Map<?, ?> yaml = loadApplicationYaml();
        Object value = lookup(yaml, "fac.pos.sales.provider-reference-vault-write-version");
        assertEquals("${FAC_POS_PROVIDER_REFERENCE_VAULT_WRITE_VERSION:1}", value,
            "New provider references must not default to V2 without a reviewed rollout");
    }

    private static Map<?, ?> loadApplicationYaml() throws IOException {
        try (InputStream stream = FinancialSafetyDefaultsTest.class
                .getResourceAsStream("/application.yml")) {
            assertNotNull(stream, "Packaged application.yml is required for release checks");
            return new Yaml().load(stream);
        }
    }

    private static Object lookup(Map<?, ?> root, String path) {
        Object node = root;
        for (String segment : path.split("\\.")) {
            assertInstanceOf(Map.class, node, "Missing YAML namespace: " + path);
            node = ((Map<?, ?>) node).get(segment);
            assertNotNull(node, "Missing or empty safety setting: " + path);
        }
        return node;
    }
}
