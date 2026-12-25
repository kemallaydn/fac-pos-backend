package com.fac.pos.merchant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.aes.identitylogin.core.model.IdentityStatus;
import com.aes.identitylogin.core.model.LoginIdentity;
import com.aes.identitylogin.core.model.LocalLoginMethod;
import com.aes.identitylogin.core.model.LocalMethodType;
import com.aes.identitylogin.core.port.LocalMethodStore;
import com.aes.identitylogin.core.port.IdentityStore;
import com.fac.pos.audit.repository.PosAuditEventRepository;
import com.fac.pos.authorization.entity.MerchantRole;
import com.fac.pos.authorization.repository.MerchantMembershipRepository;
import com.fac.pos.authorization.service.OwnerMembershipService;
import com.fac.pos.authorization.service.OperatorProvisioningService;
import com.fac.pos.authorization.service.PosPermission;
import com.fac.pos.authorization.repository.StoreAssignmentRepository;
import com.fac.pos.user.repository.PosUserRepository;
import com.fac.pos.store.repository.StoreRepository;
import com.fac.pos.store.entity.Store;
import com.fac.pos.authorization.service.PosAuthorizationService;
import com.fac.pos.merchant.service.OwnerBootstrapService;
import com.fac.pos.terminal.entity.TerminalStatus;
import com.fac.pos.terminal.repository.TerminalEnrollmentChallengeRepository;
import com.fac.pos.terminal.service.TerminalProofService;
import com.fac.pos.terminal.service.TerminalActivationService;
import com.fac.pos.terminal.repository.TerminalActivationRepository;
import com.fac.pos.terminal.repository.TerminalRepository;
import com.fac.pos.terminal.repository.TerminalCredentialRevocationRepository;
import com.fac.pos.terminal.entity.TerminalCredentialRevocation;
import com.fac.pos.terminal.repository.TrustedTerminalDeviceKeyRepository;
import com.fac.pos.terminal.entity.TrustedTerminalDeviceKey;
import com.fac.pos.terminal.port.TrustedTerminalKeyResolver;
import com.fac.pos.terminal.port.DeviceAttestationAuthority;
import java.security.KeyPairGenerator;
import java.util.Base64;
import org.springframework.dao.DataIntegrityViolationException;
import com.fac.pos.terminal.service.TerminalLifecycleService;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Real PostgreSQL 16 integration, including Flyway V3 audit constraints. */
@Testcontainers
@SpringBootTest(properties = {
    "identity.login.jwt.secret=integration-test-secret-longer-than-32-characters",
    "identity.login.web.enabled=false",
    "identity.login.security.filter-enabled=false",
    "fac.pos.provisioning.owner-bootstrap-enabled=true",
    "fac.pos.provisioning.operator-provisioning-enabled=true"
})
class OwnerTerminalLifecycleIntegrationTest {
    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    @DynamicPropertySource
    static void postgres(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired private IdentityStore identities;
    @Autowired private LocalMethodStore localMethods;
    @Autowired private PosUserRepository posUsers;
    @Autowired private StoreRepository posStores;
    @Autowired private StoreAssignmentRepository storeAssignments;
    @Autowired private OperatorProvisioningService operatorProvisioning;
    @Autowired private OwnerBootstrapService bootstrap;
    @Autowired private OwnerMembershipService membershipService;
    @Autowired private MerchantMembershipRepository memberships;
    @Autowired private TerminalLifecycleService terminals;
    @Autowired private TerminalRepository terminalRepository;
    @Autowired private TerminalCredentialRevocationRepository credentialRevocations;
    @Autowired private TrustedTerminalDeviceKeyRepository trustedDeviceKeys;
    @Autowired private TrustedTerminalKeyResolver trustedKeyResolver;
    @Autowired private DeviceAttestationAuthority deviceAuthority;
    @Autowired private TerminalEnrollmentChallengeRepository challenges;
    @Autowired private TerminalProofService deviceProof;
    @Autowired private TerminalActivationService deviceActivation;
    @Autowired private TerminalActivationRepository terminalActivations;
    @Autowired private PosAuditEventRepository audit;
    @Autowired private PosAuthorizationService authorization;

    @Test
    void createsFirstOwnerAndStoreButNeverActivatesUnverifiedTerminal() {
        String identityId = "owner-" + UUID.randomUUID();
        Instant now = Instant.now();
        identities.save(new LoginIdentity(identityId, IdentityStatus.ACTIVE,
            now, now, null, Map.of()));
        String merchantCode = "MER-" + UUID.randomUUID().toString().substring(0, 8);
        var command = new OwnerBootstrapService.OwnerBootstrapCommand(
            merchantCode, "Test Merchant", "STORE-1", "Main Store",
            identityId, "First Owner", "OFFLINE-CHANGE-001");
        var created = bootstrap.provision(command);
        assertEquals(MerchantRole.OWNER, memberships
            .findByMerchantIdAndUserIdAndActiveTrue(created.merchantId(), created.ownerUserId())
            .orElseThrow().getRole());

        assertThrows(IllegalStateException.class, () -> membershipService
            .deactivate(identityId, created.merchantId(), created.ownerUserId()));

        UUID terminalId = terminals.registerPending(identityId,
            created.merchantId(), created.storeId(), "POS-01");
        assertEquals(TerminalStatus.PENDING, terminalRepository.findById(terminalId)
            .orElseThrow().getStatus());

        assertThrows(org.springframework.security.access.AccessDeniedException.class, () ->
            authorization.requireActiveTerminalForSale(identityId,
                created.merchantId(), created.storeId(), terminalId));

        terminals.revoke(identityId, created.merchantId(), created.storeId(), terminalId);
        assertEquals(TerminalStatus.REVOKED, terminalRepository.findById(terminalId)
            .orElseThrow().getStatus());
        var pendingCleanup = credentialRevocations.findByMerchantIdAndStoreIdAndTerminalId(
            created.merchantId(), created.storeId(), terminalId).orElseThrow();
        assertEquals(TerminalCredentialRevocation.Status.PENDING, pendingCleanup.getStatus());
        assertEquals(null, pendingCleanup.getAcknowledgedAt());

        var events = audit.findByMerchantIdOrderByCreatedAtDesc(created.merchantId());
        assertEquals(3, events.size());
        assertTrue(events.stream().anyMatch(e -> e.getAction().equals("OWNER_BOOTSTRAPPED")));
        assertTrue(events.stream().anyMatch(e -> e.getAction().equals("TERMINAL_REGISTERED")));
        assertTrue(events.stream().anyMatch(e -> e.getAction().equals("TERMINAL_REVOKED")));

        assertThrows(IllegalStateException.class, () -> bootstrap.provision(command));
    }

    @Test
    void concurrentFirstOwnerBootstrapKeepsOneMerchantStoreAndOwnerWithoutOrphanUser() throws Exception {
        String firstIdentity = "owner-race-first-" + UUID.randomUUID();
        String secondIdentity = "owner-race-second-" + UUID.randomUUID();
        Instant now = Instant.now();
        identities.save(new LoginIdentity(firstIdentity, IdentityStatus.ACTIVE, now, now, null, Map.of()));
        identities.save(new LoginIdentity(secondIdentity, IdentityStatus.ACTIVE, now, now, null, Map.of()));
        String code = "RACE-" + UUID.randomUUID().toString().substring(0, 12);
        var ready = new java.util.concurrent.CountDownLatch(2);
        var go = new java.util.concurrent.CountDownLatch(1);
        try (var pool = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            java.util.function.Function<String, java.util.concurrent.Callable<OwnerBootstrapService.BootstrapResult>> task =
                identity -> () -> {
                    ready.countDown();
                    assertTrue(go.await(10, java.util.concurrent.TimeUnit.SECONDS));
                    try {
                        return bootstrap.provision(new OwnerBootstrapService.OwnerBootstrapCommand(
                            code, "Synthetic merchant", "FIRST", "Synthetic store", identity,
                            "Synthetic owner", "OFFLINE-SYNTHETIC-RACE"));
                    } catch (org.springframework.dao.DataIntegrityViolationException duplicate) {
                        return null;
                    } catch (IllegalStateException duplicate) {
                        assertEquals("Merchant already provisioned", duplicate.getMessage());
                        return null;
                    }
                };
            var a = pool.submit(task.apply(firstIdentity));
            var b = pool.submit(task.apply(secondIdentity));
            assertTrue(ready.await(10, java.util.concurrent.TimeUnit.SECONDS));
            go.countDown();
            var resultA = a.get(15, java.util.concurrent.TimeUnit.SECONDS);
            var resultB = b.get(15, java.util.concurrent.TimeUnit.SECONDS);
            assertTrue((resultA == null) != (resultB == null));
            var winner = resultA != null ? resultA : resultB;
            String winnerIdentity = resultA != null ? firstIdentity : secondIdentity;
            String loserIdentity = resultA != null ? secondIdentity : firstIdentity;
            assertEquals(winner.ownerUserId(), posUsers.findByIdentityId(winnerIdentity).orElseThrow().getId());
            assertTrue(posUsers.findByIdentityId(loserIdentity).isEmpty());
            assertEquals(1, posStores.findAllByMerchantIdAndStatus(
                winner.merchantId(), com.fac.pos.store.entity.StoreStatus.ACTIVE).size());
            assertEquals(1L, memberships.countByMerchantIdAndRoleAndActiveTrue(winner.merchantId(), MerchantRole.OWNER));
            var events = audit.findByMerchantIdOrderByCreatedAtDesc(winner.merchantId());
            assertEquals(1, events.size());
            assertEquals("OWNER_BOOTSTRAPPED", events.getFirst().getAction());
        }
    }

    @Test
    void concurrentLocalRevokesProduceExactlyOnePendingCleanupAndAudit() throws Exception {
        String identityId = "revoke-race-" + UUID.randomUUID();
        Instant now = Instant.now();
        identities.save(new LoginIdentity(identityId, IdentityStatus.ACTIVE, now, now, null, Map.of()));
        var setup = bootstrap.provision(new OwnerBootstrapService.OwnerBootstrapCommand(
            "REV-" + UUID.randomUUID().toString().substring(0, 12),
            "Synthetic merchant", "FIRST", "Synthetic store",
            identityId, "Synthetic owner", "OFFLINE-SYNTHETIC-REVOKE"));
        UUID terminalId = terminals.registerPending(identityId, setup.merchantId(), setup.storeId(), "POS-REV");
        var ready = new java.util.concurrent.CountDownLatch(2);
        var go = new java.util.concurrent.CountDownLatch(1);
        try (var pool = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            java.util.concurrent.Callable<Boolean> revoke = () -> {
                ready.countDown();
                assertTrue(go.await(10, java.util.concurrent.TimeUnit.SECONDS));
                try {
                    terminals.revoke(identityId, setup.merchantId(), setup.storeId(), terminalId);
                    return true;
                } catch (IllegalStateException alreadyRevoked) {
                    assertEquals("Terminal already revoked", alreadyRevoked.getMessage());
                    return false;
                }
            };
            var a = pool.submit(revoke);
            var b = pool.submit(revoke);
            assertTrue(ready.await(10, java.util.concurrent.TimeUnit.SECONDS));
            go.countDown();
            assertTrue(a.get(15, java.util.concurrent.TimeUnit.SECONDS)
                != b.get(15, java.util.concurrent.TimeUnit.SECONDS));
        }
        assertEquals(TerminalStatus.REVOKED, terminalRepository.findById(terminalId).orElseThrow().getStatus());
        var pending = credentialRevocations.findByMerchantIdAndStoreIdAndTerminalId(
            setup.merchantId(), setup.storeId(), terminalId).orElseThrow();
        assertEquals(TerminalCredentialRevocation.Status.PENDING, pending.getStatus());
        assertEquals(setup.ownerUserId(), pending.getRequestedByUserId());
        assertEquals(null, pending.getAcknowledgedAt());
        assertEquals(1, audit.findByMerchantIdOrderByCreatedAtDesc(setup.merchantId()).stream()
            .filter(event -> "TERMINAL_REVOKED".equals(event.getAction())).count());
    }

    @Test
    void v4ChallengePersistsNonceDigestAndCannotBeVerifiedWithoutTrustedHardwareKey() {
        String identityId = "device-owner-" + UUID.randomUUID();
        Instant now = Instant.now();
        identities.save(new LoginIdentity(identityId, IdentityStatus.ACTIVE,
            now, now, null, Map.of()));
        var setup = bootstrap.provision(new OwnerBootstrapService.OwnerBootstrapCommand(
            "DEV-" + UUID.randomUUID().toString().substring(0, 8),
            "Device Merchant", "STORE-DEV", "Device Store",
            identityId, "Owner", "OFFLINE-DEVICE-APPROVAL"));
        UUID deviceId = terminals.registerPending(identityId, setup.merchantId(),
            setup.storeId(), "POS-NEW");
        var issued = deviceProof.issue(identityId, setup.merchantId(), setup.storeId(), deviceId);

        var stored = challenges.findById(issued.id()).orElseThrow();
        assertEquals(issued.expiresAt(), stored.getExpiresAt());
        assertEquals(issued.expiresAt().toEpochMilli(), stored.getExpiresAt().toEpochMilli());
        assertEquals(0, stored.getIssuedAt().getNano() % 1000);
        assertEquals(64, stored.getNonceSha256().length());
        assertTrue(!stored.getNonceSha256().contains(issued.nonceBase64Url()));
        assertEquals(com.fac.pos.terminal.service.Ed25519TerminalProof.sha256(
            issued.nonceBase64Url()), stored.getNonceSha256());
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
            () -> deviceProof.verify(setup.merchantId(), setup.storeId(), deviceId,
                issued.id(), issued.nonceBase64Url(), "not-a-signature"));
        assertEquals(null, challenges.findById(issued.id()).orElseThrow().getConsumedAt());
        assertEquals(TerminalStatus.PENDING,
            terminalRepository.findById(deviceId).orElseThrow().getStatus());
        assertTrue(audit.findByMerchantIdOrderByCreatedAtDesc(setup.merchantId())
            .stream().anyMatch(e -> e.getAction().equals("DEVICE_PROOF_ISSUED")));
    }

    @Test
    void v5DeviceKeyRequiresTrustAndEnforcesSingleActiveBindingInPostgres() throws Exception {
        String identity = "trust-owner-" + UUID.randomUUID();
        Instant now = Instant.now();
        identities.save(new LoginIdentity(identity, IdentityStatus.ACTIVE,
            now, now, null, Map.of()));
        var setup = bootstrap.provision(new OwnerBootstrapService.OwnerBootstrapCommand(
            "KEY-" + UUID.randomUUID().toString().substring(0, 8),
            "Trusted Keys Test", "STORE-KEY", "Trust Store",
            identity, "Test Owner", "OFFLINE-TEST-KEY-001"));
        UUID terminalId = terminals.registerPending(identity,
            setup.merchantId(), setup.storeId(), "POS-KEY");

        // Default wiring can NEVER trust an operator/device-provided key.
        assertTrue(trustedKeyResolver.resolve(setup.merchantId(), setup.storeId(), terminalId).isEmpty());
        assertTrue(deviceAuthority.verify(setup.merchantId(), setup.storeId(), terminalId,
            new byte[32]).isEmpty());

        // Direct test-only DB fixtures exercise V5 constraints, not a production
        // enrollment path. Public keys are random test keys, never vendor keys.
        var key1 = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        var first = new TrustedTerminalDeviceKey(UUID.randomUUID(),
            setup.merchantId(), setup.storeId(), terminalId,
            Base64.getEncoder().encodeToString(key1.getPublic().getEncoded()),
            "a".repeat(64), "TEST_ISSUER", "b".repeat(64),
            setup.ownerUserId(), now.minusSeconds(5), now.plusSeconds(3600), now);
        trustedDeviceKeys.saveAndFlush(first);

        var key2 = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        var second = new TrustedTerminalDeviceKey(UUID.randomUUID(),
            setup.merchantId(), setup.storeId(), terminalId,
            Base64.getEncoder().encodeToString(key2.getPublic().getEncoded()),
            "c".repeat(64), "TEST_ISSUER", "d".repeat(64),
            setup.ownerUserId(), now.minusSeconds(5), now.plusSeconds(3600), now);
        assertThrows(DataIntegrityViolationException.class,
            () -> trustedDeviceKeys.saveAndFlush(second));

        // A REVOKED binding cannot be used; the unique partial index is released.
        first.revoke(Instant.now());
        trustedDeviceKeys.saveAndFlush(first);
        trustedDeviceKeys.saveAndFlush(second);
        assertEquals(second.getId(), trustedDeviceKeys.findByMerchantIdAndStoreIdAndTerminalIdAndRevokedAtIsNull(
            setup.merchantId(), setup.storeId(), terminalId).orElseThrow().getId());

        // DB records alone do not override the disabled production resolver.
        assertTrue(trustedKeyResolver.resolve(setup.merchantId(), setup.storeId(), terminalId).isEmpty());
    }

    @Test
    void v6TerminalRevokeAtomicallyRevokesDeviceKeyAndPersistsPendingRemoteCleanup() throws Exception {
        String identity = "revoke-owner-" + UUID.randomUUID();
        Instant now = Instant.now();
        identities.save(new LoginIdentity(identity, IdentityStatus.ACTIVE,
            now, now, null, Map.of()));
        var created = bootstrap.provision(new OwnerBootstrapService.OwnerBootstrapCommand(
            "REV-" + UUID.randomUUID().toString().substring(0, 8),
            "Revocation Merchant", "STORE-REV", "Revocation Store",
            identity, "First Owner", "OFFLINE-REVOCATION-TEST"));
        UUID terminalId = terminals.registerPending(identity, created.merchantId(),
            created.storeId(), "POS-REV");

        var pair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        UUID keyId = UUID.randomUUID();
        trustedDeviceKeys.saveAndFlush(new TrustedTerminalDeviceKey(
            keyId, created.merchantId(), created.storeId(), terminalId,
            Base64.getEncoder().encodeToString(pair.getPublic().getEncoded()),
            "a".repeat(64), "TEST_ISSUER", "b".repeat(64),
            created.ownerUserId(), now.minusSeconds(30), now.plusSeconds(600),
            now.minusSeconds(5)));

        terminals.revoke(identity, created.merchantId(), created.storeId(), terminalId);

        assertEquals(TerminalStatus.REVOKED,
            terminalRepository.findById(terminalId).orElseThrow().getStatus());
        assertTrue(trustedDeviceKeys.findById(keyId).orElseThrow().getRevokedAt() != null);
        assertTrue(trustedDeviceKeys.findByMerchantIdAndStoreIdAndTerminalIdAndRevokedAtIsNull(
            created.merchantId(), created.storeId(), terminalId).isEmpty());
        var outbox = credentialRevocations.findByMerchantIdAndStoreIdAndTerminalId(
            created.merchantId(), created.storeId(), terminalId).orElseThrow();
        assertEquals(TerminalCredentialRevocation.Status.PENDING, outbox.getStatus());
        assertEquals(created.ownerUserId(), outbox.getRequestedByUserId());
        assertEquals(null, outbox.getAcknowledgedAt());
        assertTrue(audit.findByMerchantIdOrderByCreatedAtDesc(created.merchantId())
            .stream().anyMatch(e -> e.getAction().equals("DEVICE_KEY_REVOKED")));
    }

    @Test
    void v7ActivationIsNotAvailableWithDefaultSpringConfiguration() {
        String identityId = "activation-owner-" + UUID.randomUUID();
        Instant now = Instant.now();
        identities.save(new LoginIdentity(identityId, IdentityStatus.ACTIVE,
            now, now, null, Map.of()));
        var setup = bootstrap.provision(new OwnerBootstrapService.OwnerBootstrapCommand(
            "ACT-" + UUID.randomUUID().toString().substring(0, 8),
            "Activation Test Merchant", "STORE-ACT", "Activation Test Store",
            identityId, "Test Owner", "OFFLINE-ACTIVATION-TEST"));
        UUID terminalId = terminals.registerPending(identityId, setup.merchantId(),
            setup.storeId(), "POS-ACT");
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
            () -> deviceActivation.activate(identityId, setup.merchantId(), setup.storeId(),
                terminalId, UUID.randomUUID(),
                Base64.getUrlEncoder().withoutPadding().encodeToString(new byte[64])));
        assertEquals(TerminalStatus.PENDING, terminalRepository.findById(terminalId)
            .orElseThrow().getStatus());
        assertTrue(terminalActivations.findByMerchantIdAndStoreIdAndTerminalId(
            setup.merchantId(), setup.storeId(), terminalId).isEmpty());
    }

    @Test
    void ownerProvisioningCreatesScopedCashierAndAuditInSingleTransaction() {
        Instant now = Instant.now();
        String ownerIdentity = "operator-owner-" + UUID.randomUUID();
        String targetIdentity = "verified-cashier-" + UUID.randomUUID();
        identities.save(new LoginIdentity(ownerIdentity, IdentityStatus.ACTIVE,
            now, now, null, Map.of()));
        identities.save(new LoginIdentity(targetIdentity, IdentityStatus.ACTIVE,
            now, now, null, Map.of()));
        localMethods.save(new LocalLoginMethod(UUID.randomUUID().toString(),
            targetIdentity, LocalMethodType.EMAIL, "cashier-" + UUID.randomUUID() + "@example.test",
            "cashier@example.test", true, "synthetic-hash-not-a-real-secret",
            now, now, null, 0, null));

        var created = bootstrap.provision(new OwnerBootstrapService.OwnerBootstrapCommand(
            "OP-" + UUID.randomUUID().toString().substring(0, 8),
            "Operator Merchant", "STORE-OP", "Primary Store",
            ownerIdentity, "Main Owner", "OFFLINE-OWNER-APPROVAL"));
        UUID otherStore = posStores.saveAndFlush(new Store(
            UUID.randomUUID(), created.merchantId(), "STORE-OTHER", "Other Store", now))
            .getId();

        var provisioned = operatorProvisioning.provision(
            new OperatorProvisioningService.ProvisionOperator(
                ownerIdentity, created.merchantId(), targetIdentity,
                "Assigned cashier", MerchantRole.CASHIER,
                java.util.List.of(created.storeId()), "OFFLINE-CASHIER-APPROVAL"));

        assertEquals(provisioned.userId(), posUsers.findByIdentityIdAndActiveTrue(
            targetIdentity).orElseThrow().getId());
        assertEquals(MerchantRole.CASHIER, memberships
            .findByMerchantIdAndUserIdAndActiveTrue(
                created.merchantId(), provisioned.userId()).orElseThrow().getRole());
        assertTrue(storeAssignments.existsByMerchantIdAndStoreIdAndUserIdAndActiveTrue(
            created.merchantId(), created.storeId(), provisioned.userId()));
        assertEquals(provisioned.userId(), authorization.requireStorePermission(
            targetIdentity, created.merchantId(), created.storeId(),
            PosPermission.READ_CATALOG).userId());
        assertThrows(org.springframework.security.access.AccessDeniedException.class, () ->
            authorization.requireStorePermission(targetIdentity, created.merchantId(),
                otherStore, PosPermission.READ_CATALOG));
        assertThrows(org.springframework.security.access.AccessDeniedException.class, () ->
            authorization.requireActiveTerminalForSale(targetIdentity,
                created.merchantId(), created.storeId(), UUID.randomUUID()));

        var recorded = audit.findByMerchantIdOrderByCreatedAtDesc(created.merchantId());
        assertTrue(recorded.stream().anyMatch(e -> e.getAction().equals("MEMBERSHIP_GRANTED")));
        assertTrue(recorded.stream().anyMatch(e -> e.getAction().equals("STORE_ASSIGNED")));
        assertTrue(recorded.stream().anyMatch(e -> e.getAction().equals("OPERATOR_PROVISIONED")));
        assertThrows(IllegalStateException.class, () -> operatorProvisioning.provision(
            new OperatorProvisioningService.ProvisionOperator(
                ownerIdentity, created.merchantId(), targetIdentity,
                "Assigned cashier", MerchantRole.CASHIER,
                java.util.List.of(created.storeId()), "NO-DUPLICATE")));
        assertEquals(recorded.size(),
            audit.findByMerchantIdOrderByCreatedAtDesc(created.merchantId()).size());
    }

    @Test
    void nonOwnerOperatorProvisioningRollsBackNewPosUserAndMembership() {
        Instant now = Instant.now();
        String ownerIdentity = "operator-owner-" + UUID.randomUUID();
        String intruderIdentity = "intruder-" + UUID.randomUUID();
        String targetIdentity = "rejected-target-" + UUID.randomUUID();
        for (String value : java.util.List.of(ownerIdentity, intruderIdentity, targetIdentity)) {
            identities.save(new LoginIdentity(value, IdentityStatus.ACTIVE,
                now, now, null, Map.of()));
        }
        localMethods.save(new LocalLoginMethod(UUID.randomUUID().toString(),
            targetIdentity, LocalMethodType.EMAIL,
            "target-" + UUID.randomUUID() + "@example.test",
            "target@example.test", true, "synthetic-hash-not-a-real-secret",
            now, now, null, 0, null));
        var owner = bootstrap.provision(new OwnerBootstrapService.OwnerBootstrapCommand(
            "OP-NO-" + UUID.randomUUID().toString().substring(0, 8),
            "Rollback Merchant", "STORE-ROLLBACK", "Rollback Store",
            ownerIdentity, "Owner", "APPROVED-OFFLINE"));

        assertThrows(org.springframework.security.access.AccessDeniedException.class, () ->
            operatorProvisioning.provision(new OperatorProvisioningService.ProvisionOperator(
                intruderIdentity, owner.merchantId(), targetIdentity,
                "Not approved", MerchantRole.CASHIER,
                java.util.List.of(owner.storeId()), "FORGED-APPROVAL")));
        assertTrue(posUsers.findByIdentityId(targetIdentity).isEmpty(),
            "Rejected ownership must roll back newly created POS user");
        assertEquals(1, audit.findByMerchantIdOrderByCreatedAtDesc(owner.merchantId()).size(),
            "No operator/membership/assignment audit on rejected provisioning");
    }

    @Test
    void bootstrapRejectsInactiveSharedIdentity() {
        String identityId = "inactive-" + UUID.randomUUID();
        Instant now = Instant.now();
        identities.save(new LoginIdentity(identityId, IdentityStatus.PENDING,
            now, null, null, Map.of()));
        var command = new OwnerBootstrapService.OwnerBootstrapCommand(
            "NOPE-1", "Test Merchant", "STORE-1", "Main Store",
            identityId, "Not Verified", "APPROVAL-NOT-ACCEPTED");
        assertThrows(IllegalStateException.class, () -> bootstrap.provision(command));
    }
}
