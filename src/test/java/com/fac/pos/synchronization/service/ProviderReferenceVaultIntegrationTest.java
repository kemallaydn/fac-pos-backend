package com.fac.pos.synchronization.service;

import static org.junit.jupiter.api.Assertions.*;

import com.fac.pos.audit.repository.PosAuditEventRepository;
import com.fac.pos.audit.service.PosAuditService;
import com.fac.pos.sales.repository.SaleIdempotencyKeyRepository;
import com.fac.pos.synchronization.entity.SaleProviderReferenceBinding;
import com.fac.pos.synchronization.port.ProviderReferenceAttestation.Kind;
import com.fac.pos.synchronization.repository.ProviderReferenceVaultRepository;
import com.fac.pos.synchronization.repository.SaleProviderReferenceBindingRepository;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.Clock;
import java.util.Base64;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.dao.DataAccessException;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Real PostgreSQL 16, Flyway V11, cross-scope AAD and DB rollback tests. */
@Testcontainers
@SpringBootTest(properties = {
    "identity.login.jwt.secret=integration-test-secret-longer-than-32-characters",
    "identity.login.web.enabled=false",
    "identity.login.security.filter-enabled=false",
    "fac.pos.sales.provider-reference-vault-enabled=true"
})
class ProviderReferenceVaultIntegrationTest {
    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    @DynamicPropertySource
    static void postgres(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("fac.pos.sales.provider-reference-vault-key-v1", () ->
            Base64.getEncoder().encodeToString(
                "0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8)));
        registry.add("fac.pos.sales.provider-reference-vault-key-v2", () ->
            Base64.getEncoder().encodeToString(
                "fedcba9876543210fedcba9876543210".getBytes(StandardCharsets.UTF_8)));
    }

    @Autowired JdbcTemplate jdbc;
    @Autowired SaleIdempotencyKeyRepository sales;
    @Autowired SaleProviderReferenceBindingRepository bindings;
    @Autowired ProviderReferenceVaultRepository sealedRepository;
    @Autowired ProviderReferenceVault vault;
    @Autowired ProviderReferenceCipher legacyCipher;
    @Autowired ProviderReferenceCipherV2 newCipher;
    @Autowired PosAuditService audit;
    @Autowired PosAuditEventRepository audits;
    @Autowired PlatformTransactionManager txManager;
    @Autowired org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate named;
    @Autowired com.fac.pos.synchronization.repository.SaleReconciliationCaseRepository cases;

    private record Scope(SaleProviderReferenceBinding binding,
                         UUID merchant, UUID store, UUID terminal, UUID user) {}

    private Scope seed() {
        UUID merchant = UUID.randomUUID();
        UUID store = UUID.randomUUID();
        UUID terminal = UUID.randomUUID();
        UUID user = UUID.randomUUID();
        UUID saleKey = UUID.randomUUID();
        Instant now = Instant.parse("2026-11-16T08:00:00Z");
        Timestamp t = Timestamp.from(now);
        String uniq = merchant.toString().substring(0, 12);
        jdbc.update("INSERT INTO pos_merchants (id,code,name,status,created_at,updated_at) " +
            "VALUES (?,?,?,'ACTIVE',?,?)", merchant, "VAULT-" + uniq, "Merchant", t, t);
        jdbc.update("INSERT INTO pos_stores (id,merchant_id,code,name,status,created_at,updated_at) " +
            "VALUES (?,?,'ST','Store','ACTIVE',?,?)", store, merchant, t, t);
        jdbc.update("INSERT INTO pos_terminals (id,merchant_id,store_id,code,status,created_at,updated_at) " +
            "VALUES (?,?,?,'TERM','PENDING',?,?)", terminal, merchant, store, t, t);
        jdbc.update("INSERT INTO pos_users (id,identity_id,display_name,active,created_at,updated_at) " +
            "VALUES (?,?,'Tester',true,?,?)", user, "vault-" + uniq, t, t);
        assertEquals(1, sales.insertIfAbsent(saleKey, merchant, store, terminal,
            UUID.randomUUID(), "b".repeat(64), user, now));
        assertEquals(1, bindings.insertIfAbsent(UUID.randomUUID(), merchant, store,
            terminal, saleKey, "TMS", "VERIFIED_TEST_ISSUER", "a".repeat(64),
            "e".repeat(64), now.minusSeconds(20), user, now));
        var binding = bindings.findByMerchantIdAndSaleKeyIdAndProviderKind(
            merchant, saleKey, Kind.TMS).orElseThrow();
        return new Scope(binding, merchant, store, terminal, user);
    }

    @Test
    void evidenceJournalPreservesOpenCaseAndRejectsReplayAndForeignProof() {
        var transaction = new TransactionTemplate(txManager);
        Scope s = transaction.execute(ignored -> seed());
        UUID sale=s.binding.getSaleKeyId(), caseId=UUID.randomUUID(), reviewer=UUID.randomUUID();
        Instant now=Instant.parse("2026-11-16T08:01:00Z");
        jdbc.update("INSERT INTO pos_users(id,identity_id,display_name,active,created_at,updated_at) VALUES (?,?,'Reviewer',true,?,?)",
            reviewer,"reviewer-"+reviewer,Timestamp.from(now),Timestamp.from(now));
        transaction.executeWithoutResult(ignored -> assertEquals(1,cases.insertIfAbsent(caseId,s.merchant,s.store,s.terminal,
            sale,s.user,"TMS_UNCERTAIN",now)));
        UUID client=jdbc.queryForObject("SELECT client_transaction_id FROM pos_sale_idempotency_keys WHERE id=?",UUID.class,sale);
        var scope=new ReconciliationReviewAdmission.Scope(s.merchant,s.store,s.terminal,client,caseId);
        var auth=org.mockito.Mockito.mock(com.fac.pos.authorization.service.PosAuthorizationService.class);
        var requesterScope=new com.fac.pos.authorization.service.PosAuthorizationService.AuthorizedStore(
            s.user,s.merchant,s.store,com.fac.pos.authorization.entity.MerchantRole.MANAGER);
        var reviewerScope=new com.fac.pos.authorization.service.PosAuthorizationService.AuthorizedStore(
            reviewer,s.merchant,s.store,com.fac.pos.authorization.entity.MerchantRole.OWNER);
        for(var permission:new com.fac.pos.authorization.service.PosPermission[]{
            com.fac.pos.authorization.service.PosPermission.REFUND,com.fac.pos.authorization.service.PosPermission.VIEW_REPORTS}) {
            org.mockito.Mockito.when(auth.requireStorePermission("requester",s.merchant,s.store,permission)).thenReturn(requesterScope);
            org.mockito.Mockito.when(auth.requireStorePermission("reviewer",s.merchant,s.store,permission)).thenReturn(reviewerScope);
        }
        var admission=new ReconciliationReviewAdmission(auth,cases,sales);
        var verifier=org.mockito.Mockito.mock(com.fac.pos.synchronization.port.ProviderStatusAttestation.class);
        var binding=new com.fac.pos.synchronization.port.ProviderStatusAttestation.Binding(
            new com.fac.pos.synchronization.port.ProviderReferenceAttestation.ReferenceScope(s.merchant,s.store,s.terminal,client,sale),
            Kind.TMS,s.binding.getId(),s.binding.getProviderIssuer(),s.binding.getReferenceHmacSha256());
        var proof=new com.fac.pos.synchronization.port.ProviderStatusAttestation.VerifiedStatus(binding,
            com.fac.pos.synchronization.port.ProviderStatusAttestation.Observation.RECORDED,"f".repeat(64),now.minusSeconds(1));
        org.mockito.Mockito.when(verifier.verify(binding,"synthetic-proof")).thenReturn(java.util.Optional.of(proof));
        var journal=new ReconciliationEvidenceJournal(admission,verifier,named,txManager,
            Clock.fixed(now,java.time.ZoneOffset.UTC));
        var history=new com.fac.pos.sales.service.SaleRecoveryStatusService(auth,named,true);
        assertTrue(history.evidence("reviewer",s.merchant,s.store,s.terminal,client,caseId,0,20).entries().isEmpty());
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
            ()->history.evidence("requester",s.merchant,s.store,s.terminal,client,caseId,0,20));
        assertThrows(org.springframework.web.server.ResponseStatusException.class,
            ()->history.evidence("reviewer",s.merchant,s.store,s.terminal,client,UUID.randomUUID(),0,20));
        UUID id=UUID.randomUUID();
        assertFalse(journal.record("requester","reviewer",scope,id,Kind.TMS,"synthetic-proof").duplicate());
        assertTrue(journal.record("requester","reviewer",scope,id,Kind.TMS,"synthetic-proof").duplicate());
        assertThrows(DataAccessException.class,()->journal.record("requester","reviewer",scope,UUID.randomUUID(),Kind.TMS,"synthetic-proof"));
        org.mockito.Mockito.when(verifier.verify(binding,"bad-proof")).thenReturn(java.util.Optional.empty());
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
            ()->journal.record("requester","reviewer",scope,UUID.randomUUID(),Kind.TMS,"bad-proof"));
        var page=history.evidence("reviewer",s.merchant,s.store,s.terminal,client,caseId,0,1);
        assertEquals(1,page.entries().size());
        assertEquals(id,page.entries().getFirst().evidenceId());
        assertEquals("TMS",page.entries().getFirst().providerKind());
        assertEquals("RECORDED",page.entries().getFirst().observation());
        assertEquals("HOLD",page.entries().getFirst().disposition());
        assertFalse(page.hasNext());
        assertTrue(history.evidence("reviewer",s.merchant,s.store,s.terminal,client,caseId,1,1).entries().isEmpty());
        assertTrue(history.reviewRequests("reviewer",s.merchant,s.store,s.terminal,client,caseId,0,20).entries().isEmpty());
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
            ()->history.reviewRequests("requester",s.merchant,s.store,s.terminal,client,caseId,0,20));
        assertThrows(org.springframework.web.server.ResponseStatusException.class,
            ()->history.reviewRequests("reviewer",s.merchant,s.store,s.terminal,client,UUID.randomUUID(),0,20));
        var requests=new ReconciliationReviewRequestJournal(named,auth,txManager,Clock.fixed(now,java.time.ZoneOffset.UTC));
        UUID requestId=UUID.randomUUID();
        var requested=requests.request("requester",scope,id,requestId);
        assertFalse(requested.duplicate());
        assertEquals(now.plusSeconds(300),requested.expiresAt());
        assertTrue(requests.request("requester",scope,id,requestId).duplicate());
        assertThrows(DataAccessException.class,()->requests.request("requester",scope,id,UUID.randomUUID()));
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
            ()->requests.request("requester",scope,UUID.randomUUID(),UUID.randomUUID()));
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
            ()->requests.request("unknown",scope,id,UUID.randomUUID()));
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
            ()->requests.request("reviewer",scope,id,requestId));
        assertEquals(1,jdbc.queryForObject("SELECT count(*) FROM pos_audit_events WHERE subject_id=? AND action='RECONCILIATION_REVIEW_REQUESTED'",Integer.class,caseId));
        assertThrows(DataAccessException.class,()->jdbc.update("DELETE FROM pos_reconciliation_review_requests WHERE id=?",requestId));
        var decisions=new ReconciliationReviewDecisionJournal(named,txManager,Clock.fixed(now,java.time.ZoneOffset.UTC));
        var approve=ReconciliationReviewDecisionJournal.Decision.APPROVE_HOLD;
        var reject=ReconciliationReviewDecisionJournal.Decision.REJECT;
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
            ()->decisions.decide(scope,id,requestId,approve,()->admission.inspect("requester","requester",scope)));
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
            ()->decisions.decide(scope,UUID.randomUUID(),requestId,approve,()->admission.inspect("requester","reviewer",scope)));
        assertFalse(decisions.decide(scope,id,requestId,approve,()->admission.inspect("requester","reviewer",scope)).duplicate());
        assertTrue(decisions.decide(scope,id,requestId,approve,()->admission.inspect("requester","reviewer",scope)).duplicate());
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
            ()->decisions.decide(scope,id,requestId,reject,()->admission.inspect("requester","reviewer",scope)));
        var expired=new ReconciliationReviewDecisionJournal(named,txManager,
            Clock.fixed(now.plusSeconds(300),java.time.ZoneOffset.UTC));
        assertTrue(expired.decide(scope,id,requestId,approve,()->admission.inspect("requester","reviewer",scope)).duplicate());
        assertEquals(1,jdbc.queryForObject("SELECT count(*) FROM pos_audit_events WHERE subject_id=? AND action='RECONCILIATION_HOLD_APPROVED'",Integer.class,caseId));
        assertThrows(DataAccessException.class,()->jdbc.update("UPDATE pos_reconciliation_review_decisions SET decision='REJECT' WHERE request_id=?",requestId));
        assertThrows(DataAccessException.class,()->jdbc.update("DELETE FROM pos_reconciliation_review_decisions WHERE request_id=?",requestId));
        // Independently attested second observation: an expired request cannot be decided,
        // and a stale observation cannot be approved even within the request window.
        var secondProof=new com.fac.pos.synchronization.port.ProviderStatusAttestation.VerifiedStatus(binding,
            com.fac.pos.synchronization.port.ProviderStatusAttestation.Observation.PENDING,"d".repeat(64),now.minusSeconds(2));
        org.mockito.Mockito.when(verifier.verify(binding,"second-proof")).thenReturn(java.util.Optional.of(secondProof));
        UUID secondId=UUID.randomUUID(), secondRequest=UUID.randomUUID();
        journal.record("requester","reviewer",scope,secondId,Kind.TMS,"second-proof");
        requests.request("requester",scope,secondId,secondRequest);
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
            ()->expired.decide(scope,secondId,secondRequest,reject,()->admission.inspect("requester","reviewer",scope)));
        var stale=new ReconciliationReviewDecisionJournal(named,txManager,
            Clock.fixed(now.plusSeconds(299),java.time.ZoneOffset.UTC));
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
            ()->stale.decide(scope,secondId,secondRequest,approve,()->admission.inspect("requester","reviewer",scope)));
        assertFalse(stale.decide(scope,secondId,secondRequest,reject,()->admission.inspect("requester","reviewer",scope)).duplicate());
        assertTrue(stale.decide(scope,secondId,secondRequest,reject,()->admission.inspect("requester","reviewer",scope)).duplicate());
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
            ()->decisions.decide(scope,secondId,secondRequest,approve,()->admission.inspect("requester","reviewer",scope)));
        assertEquals(1,jdbc.queryForObject("SELECT count(*) FROM pos_audit_events WHERE subject_id=? AND action='RECONCILIATION_REVIEW_REJECTED'",Integer.class,caseId));
        var reviewPage=history.reviewRequests("reviewer",s.merchant,s.store,s.terminal,client,caseId,0,20);
        assertEquals(2,reviewPage.entries().size());
        assertEquals(java.util.Set.of("HOLD_APPROVED","REJECTED"),
            reviewPage.entries().stream().map(e->e.state().name()).collect(java.util.stream.Collectors.toSet()));
        assertTrue(reviewPage.entries().stream().allMatch(e->!e.ownRequest() && e.decidedAt()!=null));
        assertFalse(reviewPage.hasNext());
        var exact=history.reviewRequestStatus("reviewer",s.merchant,s.store,s.terminal,client,caseId,requestId);
        assertEquals(caseId,exact.caseId());
        assertEquals(requestId,exact.entry().requestId());
        assertEquals("HOLD_APPROVED",exact.entry().state().name());
        assertEquals("REJECTED",history.reviewRequestStatus("reviewer",s.merchant,s.store,s.terminal,client,caseId,secondRequest).entry().state().name());
        assertThrows(org.springframework.web.server.ResponseStatusException.class,
            ()->history.reviewRequestStatus("reviewer",s.merchant,s.store,s.terminal,client,caseId,UUID.randomUUID()));
        assertThrows(org.springframework.web.server.ResponseStatusException.class,
            ()->history.reviewRequestStatus("reviewer",s.merchant,s.store,UUID.randomUUID(),client,caseId,requestId));
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
            ()->history.reviewRequestStatus("requester",s.merchant,s.store,s.terminal,client,caseId,requestId));
        assertTrue(history.reviewRequests("reviewer",s.merchant,s.store,s.terminal,client,caseId,0,1).hasNext());
        assertEquals("HOLD",jdbc.queryForObject("SELECT disposition FROM pos_reconciliation_review_evidence WHERE id=?",String.class,id));
        assertEquals("OPEN",jdbc.queryForObject("SELECT status FROM pos_sale_reconciliation_cases WHERE id=?",String.class,caseId));
        assertEquals(2,jdbc.queryForObject("SELECT count(*) FROM pos_audit_events WHERE subject_id=? AND action='RECONCILIATION_EVIDENCE_RECORDED'",Integer.class,caseId));
        assertThrows(DataAccessException.class,()->jdbc.update("DELETE FROM pos_reconciliation_review_evidence WHERE id=?",id));
        assertThrows(DataAccessException.class,()->jdbc.update("UPDATE pos_reconciliation_review_evidence SET disposition='HOLD' WHERE id=?",id));
        Instant databaseNow=jdbc.queryForObject("SELECT statement_timestamp()",Timestamp.class).toInstant();
        var facade=new ReconciliationReviewRequestService(named,auth,txManager,true,true,
            Clock.fixed(databaseNow,java.time.ZoneOffset.UTC));
        UUID ownerRequest=UUID.randomUUID();
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
            ()->facade.submit("requester",s.merchant,s.store,s.terminal,client,caseId,id,ownerRequest));
        var receipt=facade.submit("reviewer",s.merchant,s.store,s.terminal,client,caseId,id,ownerRequest);
        assertFalse(receipt.duplicate());
        assertEquals(ownerRequest,receipt.requestId());
        var own=history.reviewRequestStatus("reviewer",s.merchant,s.store,s.terminal,client,caseId,ownerRequest).entry();
        assertTrue(own.ownRequest());
        assertEquals("PENDING",own.state().name());
        assertNull(own.decidedAt());
        assertEquals(receipt.expiresAt(),own.expiresAt());
        var replay=facade.submit("reviewer",s.merchant,s.store,s.terminal,client,caseId,id,ownerRequest);
        assertTrue(replay.duplicate());
        assertEquals(receipt.expiresAt(),replay.expiresAt());
        var conflict=assertThrows(org.springframework.web.server.ResponseStatusException.class,
            ()->facade.submit("reviewer",s.merchant,s.store,s.terminal,client,caseId,id,UUID.randomUUID()));
        assertEquals(org.springframework.http.HttpStatus.CONFLICT,conflict.getStatusCode());
        var pastFacade=new ReconciliationReviewRequestService(named,auth,txManager,true,true,
            Clock.fixed(databaseNow.minusSeconds(600),java.time.ZoneOffset.UTC));
        UUID expiredOwnerRequest=UUID.randomUUID();
        var pastReceipt=pastFacade.submit("reviewer",s.merchant,s.store,s.terminal,client,caseId,secondId,expiredOwnerRequest);
        var past=history.reviewRequestStatus("reviewer",s.merchant,s.store,s.terminal,client,caseId,expiredOwnerRequest).entry();
        assertTrue(past.ownRequest());
        assertEquals("EXPIRED",past.state().name());
        assertNull(past.decidedAt());
        var expiredReplay=facade.submit("reviewer",s.merchant,s.store,s.terminal,client,caseId,secondId,expiredOwnerRequest);
        assertTrue(expiredReplay.duplicate());
        assertEquals(pastReceipt.expiresAt(),expiredReplay.expiresAt());
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
            ()->new ReconciliationReviewRequestService(named,auth,txManager,true,false)
                .submit("reviewer",s.merchant,s.store,s.terminal,client,caseId,id,UUID.randomUUID()));
        assertEquals("OPEN",jdbc.queryForObject("SELECT status FROM pos_sale_reconciliation_cases WHERE id=?",String.class,caseId));
    }

    private record DecisionFixture(ReconciliationReviewAdmission.Scope scope,UUID evidenceId,UUID requestId,
            ReconciliationReviewAdmission admission,Clock clock) {}

    private DecisionFixture decisionFixture() {
        var transaction=new TransactionTemplate(txManager);
        Scope s=transaction.execute(ignored->seed());
        Instant now=Instant.parse("2026-11-26T08:00:00Z");
        var clock=Clock.fixed(now,java.time.ZoneOffset.UTC);
        UUID reviewer=UUID.randomUUID(),caseId=UUID.randomUUID();
        jdbc.update("INSERT INTO pos_users(id,identity_id,display_name,active,created_at,updated_at) VALUES (?,?,'Reviewer',true,?,?)",
            reviewer,"reviewer-"+reviewer,Timestamp.from(now),Timestamp.from(now));
        transaction.executeWithoutResult(ignored->assertEquals(1,cases.insertIfAbsent(caseId,s.merchant,s.store,s.terminal,
            s.binding.getSaleKeyId(),s.user,"TMS_UNCERTAIN",now)));
        UUID client=jdbc.queryForObject("SELECT client_transaction_id FROM pos_sale_idempotency_keys WHERE id=?",
            UUID.class,s.binding.getSaleKeyId());
        var scope=new ReconciliationReviewAdmission.Scope(s.merchant,s.store,s.terminal,client,caseId);
        var auth=org.mockito.Mockito.mock(com.fac.pos.authorization.service.PosAuthorizationService.class);
        var first=new com.fac.pos.authorization.service.PosAuthorizationService.AuthorizedStore(
            s.user,s.merchant,s.store,com.fac.pos.authorization.entity.MerchantRole.MANAGER);
        var second=new com.fac.pos.authorization.service.PosAuthorizationService.AuthorizedStore(
            reviewer,s.merchant,s.store,com.fac.pos.authorization.entity.MerchantRole.OWNER);
        for(var permission:new com.fac.pos.authorization.service.PosPermission[]{
                com.fac.pos.authorization.service.PosPermission.REFUND,com.fac.pos.authorization.service.PosPermission.VIEW_REPORTS}) {
            org.mockito.Mockito.when(auth.requireStorePermission("requester",s.merchant,s.store,permission)).thenReturn(first);
            org.mockito.Mockito.when(auth.requireStorePermission("reviewer",s.merchant,s.store,permission)).thenReturn(second);
        }
        var admission=new ReconciliationReviewAdmission(auth,cases,sales);
        var verifier=org.mockito.Mockito.mock(com.fac.pos.synchronization.port.ProviderStatusAttestation.class);
        var binding=new com.fac.pos.synchronization.port.ProviderStatusAttestation.Binding(
            new com.fac.pos.synchronization.port.ProviderReferenceAttestation.ReferenceScope(
                s.merchant,s.store,s.terminal,client,s.binding.getSaleKeyId()),
            Kind.TMS,s.binding.getId(),s.binding.getProviderIssuer(),s.binding.getReferenceHmacSha256());
        var evidence=new com.fac.pos.synchronization.port.ProviderStatusAttestation.VerifiedStatus(binding,
            com.fac.pos.synchronization.port.ProviderStatusAttestation.Observation.RECORDED,"f".repeat(64),now.minusSeconds(1));
        org.mockito.Mockito.when(verifier.verify(binding,"synthetic-proof")).thenReturn(java.util.Optional.of(evidence));
        UUID evidenceId=UUID.randomUUID(),requestId=UUID.randomUUID();
        new ReconciliationEvidenceJournal(admission,verifier,named,txManager,clock)
            .record("requester","reviewer",scope,evidenceId,Kind.TMS,"synthetic-proof");
        new ReconciliationReviewRequestJournal(named,auth,txManager,clock).request("requester",scope,evidenceId,requestId);
        return new DecisionFixture(scope,evidenceId,requestId,admission,clock);
    }

    private static org.springframework.security.core.Authentication testReviewPrincipal(String identity,String session) {
        return new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
            new com.aes.identitylogin.security.LoginAuthenticationPrincipal(
                identity,session,"subject","PASSWORD",java.util.List.of()),null,java.util.List.of());
    }

    private ReconciliationReviewDecisionCoordinator decisionCoordinator(DecisionFixture f,IdentityLoginReviewTokenVerifier tokens) {
        var identities=new com.fac.pos.identity.adapter.CurrentPosIdentity();
        ReconciliationReviewSessionAdmission.ActiveSessionVerifier active=(identity,session)->
            (identity.equals("requester")&&session.equals("session-1"))
            ||(identity.equals("reviewer")&&session.equals("session-2"));
        return new ReconciliationReviewDecisionCoordinator(tokens,identities,
            new ReconciliationReviewSessionAdmission(identities,active,f.admission()),
            new ReconciliationReviewDecisionJournal(named,txManager,f.clock()));
    }

    private int decisionCount(DecisionFixture f) {
        return jdbc.queryForObject("SELECT count(*) FROM pos_reconciliation_review_decisions WHERE request_id=?",
            Integer.class,f.requestId());
    }

    private int decisionAuditCount(DecisionFixture f) {
        return jdbc.queryForObject("SELECT count(*) FROM pos_audit_events WHERE subject_id=? "
            +"AND action IN ('RECONCILIATION_HOLD_APPROVED','RECONCILIATION_REVIEW_REJECTED')",Integer.class,f.scope().caseId());
    }

    @Test
    void proofRevocationAfterLocksCannotWriteADecision() {
        var f=decisionFixture();
        var tokens=org.mockito.Mockito.mock(IdentityLoginReviewTokenVerifier.class);
        org.mockito.Mockito.when(tokens.verify("requester-proof")).thenReturn(testReviewPrincipal("requester","session-1"));
        var reads=new java.util.concurrent.atomic.AtomicInteger();
        org.mockito.Mockito.when(tokens.verify("reviewer-proof")).thenAnswer(ignored->{
            if(reads.incrementAndGet()==3) {
                assertTrue(org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive());
                assertEquals(0,decisionCount(f));
                throw new org.springframework.security.access.AccessDeniedException("revoked during lock wait");
            }
            return testReviewPrincipal("reviewer","session-2");
        });
        var coordinator=decisionCoordinator(f,tokens);
        assertThrows(org.springframework.security.access.AccessDeniedException.class,()->coordinator.decide(
            "requester-proof","reviewer-proof",f.scope(),f.evidenceId(),f.requestId(),
            ReconciliationReviewDecisionJournal.Decision.APPROVE_HOLD));
        assertEquals(3,reads.get());
        assertEquals(0,decisionCount(f));
        assertEquals(0,decisionAuditCount(f));
    }

    @Test
    void proofFailureAfterWritesRollsBackDecisionAndAuditForBothOutcomes() {
        for(var decision:ReconciliationReviewDecisionJournal.Decision.values()) {
            var f=decisionFixture();
            var tokens=org.mockito.Mockito.mock(IdentityLoginReviewTokenVerifier.class);
            org.mockito.Mockito.when(tokens.verify("requester-proof")).thenReturn(testReviewPrincipal("requester","session-1"));
            var reads=new java.util.concurrent.atomic.AtomicInteger();
            org.mockito.Mockito.when(tokens.verify("reviewer-proof")).thenAnswer(ignored->{
                if(reads.incrementAndGet()==4) {
                    assertTrue(org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive());
                    assertEquals(1,decisionCount(f));
                    assertEquals(1,decisionAuditCount(f));
                    throw new org.springframework.security.access.AccessDeniedException("revoked after append");
                }
                return testReviewPrincipal("reviewer","session-2");
            });
            var coordinator=decisionCoordinator(f,tokens);
            assertThrows(org.springframework.security.access.AccessDeniedException.class,()->coordinator.decide(
                "requester-proof","reviewer-proof",f.scope(),f.evidenceId(),f.requestId(),decision));
            assertEquals(4,reads.get());
            assertEquals(0,decisionCount(f));
            assertEquals(0,decisionAuditCount(f));
            assertEquals("OPEN",jdbc.queryForObject("SELECT status FROM pos_sale_reconciliation_cases WHERE id=?",
                String.class,f.scope().caseId()));
            assertEquals("HOLD",jdbc.queryForObject("SELECT disposition FROM pos_reconciliation_review_evidence WHERE id=?",
                String.class,f.evidenceId()));
        }
    }

    @Test
    void verifiedCoordinatorReplaysExactlyWithoutReleasingTheSale() {
        var f=decisionFixture();
        var tokens=org.mockito.Mockito.mock(IdentityLoginReviewTokenVerifier.class);
        org.mockito.Mockito.when(tokens.verify("requester-proof")).thenReturn(testReviewPrincipal("requester","session-1"));
        org.mockito.Mockito.when(tokens.verify("reviewer-proof")).thenReturn(testReviewPrincipal("reviewer","session-2"));
        var coordinator=decisionCoordinator(f,tokens);
        var first=coordinator.decide("requester-proof","reviewer-proof",f.scope(),f.evidenceId(),f.requestId(),
            ReconciliationReviewDecisionJournal.Decision.APPROVE_HOLD);
        var replay=coordinator.decide("requester-proof","reviewer-proof",f.scope(),f.evidenceId(),f.requestId(),
            ReconciliationReviewDecisionJournal.Decision.APPROVE_HOLD);
        assertFalse(first.duplicate());
        assertTrue(replay.duplicate());
        assertEquals(first.decidedAt(),replay.decidedAt());
        assertEquals(1,decisionCount(f));
        assertEquals(1,decisionAuditCount(f));
        assertThrows(org.springframework.security.access.AccessDeniedException.class,()->coordinator.decide(
            "requester-proof","reviewer-proof",f.scope(),f.evidenceId(),f.requestId(),
            ReconciliationReviewDecisionJournal.Decision.REJECT));
        org.mockito.Mockito.when(tokens.verify("reviewer-proof"))
            .thenThrow(new org.springframework.security.access.AccessDeniedException("revoked"));
        assertThrows(org.springframework.security.access.AccessDeniedException.class,()->coordinator.decide(
            "requester-proof","reviewer-proof",f.scope(),f.evidenceId(),f.requestId(),
            ReconciliationReviewDecisionJournal.Decision.APPROVE_HOLD));
        assertEquals("OPEN",jdbc.queryForObject("SELECT status FROM pos_sale_reconciliation_cases WHERE id=?",
            String.class,f.scope().caseId()));
        assertEquals("RESERVED",jdbc.queryForObject("SELECT state FROM pos_sale_idempotency_keys WHERE merchant_id=? "
            +"AND client_transaction_id=?",String.class,f.scope().merchantId(),f.scope().clientTransactionId()));
    }

    @Test
    void changedScopedAdmissionAfterAppendRollsBackBothRows() {
        var f=decisionFixture();
        var expected=f.admission().inspect("requester","reviewer",f.scope());
        var reads=new java.util.concurrent.atomic.AtomicInteger();
        ReconciliationReviewDecisionJournal.ReviewProof proof=()->{
            if(reads.incrementAndGet()==3) {
                assertEquals(1,decisionCount(f));
                return new ReconciliationReviewAdmission.ReviewContext(f.scope(),UUID.randomUUID(),
                    expected.requesterUserId(),expected.reviewerUserId(),expected.reason());
            }
            return expected;
        };
        var journal=new ReconciliationReviewDecisionJournal(named,txManager,f.clock());
        assertThrows(org.springframework.security.access.AccessDeniedException.class,()->journal.decide(
            f.scope(),f.evidenceId(),f.requestId(),ReconciliationReviewDecisionJournal.Decision.APPROVE_HOLD,proof));
        assertEquals(3,reads.get());
        assertEquals(0,decisionCount(f));
        assertEquals(0,decisionAuditCount(f));
    }

    private ProviderReferenceVault v2Writer() {
        return new ProviderReferenceVault(
            legacyCipher, newCipher, sealedRepository, true, 2, Clock.systemUTC());
    }

    @Test
    @Transactional
    void newV2WriterStoresVersionTwoDirectlyWithoutCreatingVersionOneRow() {
        Scope scope = seed();
        var newWriter = v2Writer();
        assertTrue(newWriter.storeIfEnabled(scope.binding, "DIRECT-V2-REFERENCE", scope.user));
        assertFalse(newWriter.storeIfEnabled(scope.binding, "DIRECT-V2-REFERENCE", scope.user));
        assertEquals("DIRECT-V2-REFERENCE", vault.resolveForTrustedInquiry(scope.binding));
        assertTrue(sealedRepository.findScoped(scope.binding.getId(), scope.merchant,
            scope.store, scope.terminal, scope.binding.getSaleKeyId(), Kind.TMS).isEmpty());
        assertEquals(2, sealedRepository.findVersionTwoScoped(scope.binding.getId(), scope.merchant,
            scope.store, scope.terminal, scope.binding.getSaleKeyId(), Kind.TMS)
            .orElseThrow().keyVersion());

        assertEquals(0, sealedRepository.countVersionOneMissingV2(scope.merchant, scope.store));
        assertEquals(1, sealedRepository.countVersionTwo(scope.merchant, scope.store));
        assertEquals(0, sealedRepository.countVerifiedWithoutEscrow(scope.merchant, scope.store));
        assertThrows(ProviderReferenceConflictException.class,
            () -> newWriter.storeIfEnabled(scope.binding, "DIFFERENT-REF", scope.user));
    }

    @Test
    @Transactional
    void mixedLegacyAndV2InventoryTracksReadinessWithoutDataLoss() {
        Scope scope = seed();
        assertEquals(1, sealedRepository.countVerifiedWithoutEscrow(scope.merchant, scope.store));
        assertTrue(vault.storeIfEnabled(scope.binding, "LEGACY-REFERENCE"));
        var old = sealedRepository.findScoped(scope.binding.getId(), scope.merchant,
            scope.store, scope.terminal, scope.binding.getSaleKeyId(), Kind.TMS).orElseThrow();
        assertEquals(1, sealedRepository.countVersionOneMissingV2(scope.merchant, scope.store));

        assertTrue(v2Writer().storeIfEnabled(scope.binding, "LEGACY-REFERENCE", scope.user));
        assertEquals(0, sealedRepository.countVersionOneMissingV2(scope.merchant, scope.store));
        assertEquals(1, sealedRepository.countVersionTwo(scope.merchant, scope.store));
        var legacyAfter = sealedRepository.findScoped(scope.binding.getId(), scope.merchant,
            scope.store, scope.terminal, scope.binding.getSaleKeyId(), Kind.TMS).orElseThrow();
        assertArrayEquals(old.sealed().nonce(), legacyAfter.sealed().nonce());
        assertArrayEquals(old.sealed().ciphertext(), legacyAfter.sealed().ciphertext());

        UUID newSale = UUID.randomUUID();
        assertEquals(1, sales.insertIfAbsent(newSale, scope.merchant, scope.store,
            scope.terminal, UUID.randomUUID(), "b".repeat(64),
            scope.user, Instant.parse("2026-11-16T08:00:00Z")));
        assertEquals(1, bindings.insertIfAbsent(UUID.randomUUID(), scope.merchant, scope.store,
            scope.terminal, newSale, "TMS", "VERIFIED_TEST_ISSUER", "c".repeat(64),
            "e".repeat(64), Instant.parse("2026-11-16T07:59:00Z"),
            scope.user, Instant.parse("2026-11-16T08:00:00Z")));
        assertEquals(1, sealedRepository.countVerifiedWithoutEscrow(scope.merchant, scope.store));
        var second = bindings.findByMerchantIdAndSaleKeyIdAndProviderKind(
            scope.merchant, newSale, Kind.TMS).orElseThrow();
        assertTrue(v2Writer().storeIfEnabled(second, "SECOND-NEW-V2", scope.user));
        assertEquals(2, sealedRepository.countVersionTwo(scope.merchant, scope.store));
        assertEquals(0, sealedRepository.countVerifiedWithoutEscrow(scope.merchant, scope.store));
        assertTrue(sealedRepository.findScoped(second.getId(), scope.merchant,
            scope.store, scope.terminal, newSale, Kind.TMS).isEmpty());
    }

    @Test
    void failedNewV2EscrowAndAuditRollbackTogether() {
        TransactionTemplate tx = new TransactionTemplate(txManager);
        Scope scope = tx.execute(ignored -> seed());
        assertThrows(IllegalStateException.class, () -> tx.executeWithoutResult(ignored -> {
            assertTrue(v2Writer().storeIfEnabled(scope.binding, "NEW-V2-ROLLBACK", scope.user));
            audit.record(scope.merchant, scope.store, scope.terminal, scope.user,
                "PROVIDER_REFERENCE_VAULTED", scope.binding.getId(), null);
            throw new IllegalStateException("fail before commit");
        }));
        assertTrue(sealedRepository.findVersionTwoScoped(scope.binding.getId(), scope.merchant,
            scope.store, scope.terminal, scope.binding.getSaleKeyId(), Kind.TMS).isEmpty());
        assertTrue(audits.findByMerchantIdOrderByCreatedAtDesc(scope.merchant).isEmpty());
    }

    @Test
    @Transactional
    void v12RewrapCreatesSeparateV2CiphertextWithoutChangingOriginalV1() {
        Scope scope = seed();
        String original = "TMS-V1-REF-UNCHANGED";
        assertTrue(vault.storeIfEnabled(scope.binding, original));
        var before = sealedRepository.findScoped(scope.binding.getId(), scope.merchant,
            scope.store, scope.terminal, scope.binding.getSaleKeyId(), Kind.TMS).orElseThrow();

        assertTrue(vault.rewrapVersionTwo(scope.binding, scope.user));
        assertFalse(vault.rewrapVersionTwo(scope.binding, scope.user));
        assertEquals(original, vault.resolveForTrustedInquiry(scope.binding));

        var after = sealedRepository.findScoped(scope.binding.getId(), scope.merchant,
            scope.store, scope.terminal, scope.binding.getSaleKeyId(), Kind.TMS).orElseThrow();
        var v2 = sealedRepository.findVersionTwoScoped(scope.binding.getId(), scope.merchant,
            scope.store, scope.terminal, scope.binding.getSaleKeyId(), Kind.TMS).orElseThrow();

        assertEquals(1, before.keyVersion());
        assertEquals(1, after.keyVersion());
        assertEquals(2, v2.keyVersion());
        assertArrayEquals(before.sealed().nonce(), after.sealed().nonce());
        assertArrayEquals(before.sealed().ciphertext(), after.sealed().ciphertext());
        assertFalse(java.util.Arrays.equals(after.sealed().ciphertext(), v2.sealed().ciphertext()));
        assertEquals(1, jdbc.queryForObject(
            "SELECT count(*) FROM pos_sale_provider_reference_vault_versions WHERE binding_id = ?",
            Integer.class, scope.binding.getId()));
    }

    @Test
    void failedV2RewrapAuditTransactionLeavesNoPartialV2Row() {
        TransactionTemplate tx = new TransactionTemplate(txManager);
        Scope scope = tx.execute(status -> {
            Scope s = seed();
            assertTrue(vault.storeIfEnabled(s.binding, "TMS-ROTATION-ROLLBACK"));
            return s;
        });

        assertThrows(IllegalStateException.class, () -> tx.executeWithoutResult(status -> {
            assertTrue(vault.rewrapVersionTwo(scope.binding, scope.user));
            audit.record(scope.merchant, scope.store, scope.terminal, scope.user,
                "PROVIDER_REFERENCE_REWRAPPED_V2", scope.binding.getId(), null);
            throw new IllegalStateException("simulated audit/commit failure");
        }));
        assertTrue(sealedRepository.findVersionTwoScoped(scope.binding.getId(), scope.merchant,
            scope.store, scope.terminal, scope.binding.getSaleKeyId(), Kind.TMS).isEmpty());
        assertEquals("TMS-ROTATION-ROLLBACK", vault.resolveForTrustedInquiry(scope.binding));
        assertTrue(audits.findByMerchantIdOrderByCreatedAtDesc(scope.merchant).isEmpty());
    }

    @Test
    void v10V11V12EvidenceRejectsDirectUpdateAndDeleteAtDatabaseLevel() {
        TransactionTemplate tx = new TransactionTemplate(txManager);
        Scope scope = tx.execute(status -> {
            Scope s = seed();
            assertTrue(vault.storeIfEnabled(s.binding, "TMS-IMMUTABLE-EVIDENCE"));
            assertTrue(vault.rewrapVersionTwo(s.binding, s.user));
            return s;
        });

        assertThrows(DataAccessException.class, () -> jdbc.update(
            "UPDATE pos_sale_provider_reference_bindings SET provider_issuer = provider_issuer WHERE id = ?",
            scope.binding.getId()));
        assertThrows(DataAccessException.class, () -> jdbc.update(
            "DELETE FROM pos_sale_provider_reference_vault WHERE binding_id = ?",
            scope.binding.getId()));
        assertThrows(DataAccessException.class, () -> jdbc.update(
            "UPDATE pos_sale_provider_reference_vault_versions SET nonce = nonce WHERE binding_id = ?",
            scope.binding.getId()));
        assertEquals(1, jdbc.queryForObject(
            "SELECT count(*) FROM pos_sale_provider_reference_vault_versions WHERE binding_id = ?",
            Integer.class, scope.binding.getId()));
    }

    @Test
    @Transactional
    void v12ScopeForeignKeyRejectsCrossTenantRewrap() {
        Scope scope = seed();
        var encrypted = new ProviderReferenceCipherV2(
            Base64.getEncoder().encodeToString(
                "fedcba9876543210fedcba9876543210".getBytes(StandardCharsets.UTF_8)))
            .seal(scope.binding, "TMS-ORIGINAL");
        assertThrows(DataAccessException.class, () -> sealedRepository.insertVersionTwoIfAbsent(
            scope.binding.getId(), UUID.randomUUID(), scope.store,
            scope.terminal, scope.binding.getSaleKeyId(), Kind.TMS,
            encrypted, scope.user, Instant.now()));
    }

    @Test
    @Transactional
    void v11RoundTripWritesOnlyCiphertextAndMakesSameBindingIdempotent() {
        Scope scope = seed();
        String plain = "TMS-RECEIPT-00001234";
        assertTrue(vault.available());
        assertTrue(vault.storeIfEnabled(scope.binding, plain));
        assertEquals(plain, vault.resolveForTrustedInquiry(scope.binding));
        assertFalse(vault.storeIfEnabled(scope.binding, plain));
        assertThrows(ProviderReferenceConflictException.class,
            () -> vault.storeIfEnabled(scope.binding, "DIFFERENT-TMS-REF"));

        var envelope = sealedRepository.findScoped(scope.binding.getId(), scope.merchant,
            scope.store, scope.terminal, scope.binding.getSaleKeyId(), Kind.TMS).orElseThrow();
        assertEquals(1, envelope.keyVersion());
        assertEquals(12, envelope.sealed().nonce().length);
        assertNotEquals(plain, new String(envelope.sealed().ciphertext(),
            StandardCharsets.ISO_8859_1));
        Integer rawColumns = jdbc.queryForObject("""
            SELECT count(*) FROM information_schema.columns
            WHERE table_name = 'pos_sale_provider_reference_vault'
              AND column_name IN ('raw_reference', 'reference_plaintext')
            """, Integer.class);
        assertEquals(0, rawColumns);
    }

    @Test
    void escrowAndAuditRollbackAsOneTransaction() {
        Scope scope = new TransactionTemplate(txManager).execute(ignored -> seed());
        TransactionTemplate tx = new TransactionTemplate(txManager);
        assertThrows(IllegalStateException.class, () -> tx.executeWithoutResult(ignored -> {
            assertTrue(vault.storeIfEnabled(scope.binding, "TMS-RECEIPT-1234"));
            audit.record(scope.merchant, scope.store, scope.terminal, scope.user,
                "PROVIDER_REFERENCE_VAULTED", scope.binding.getId(), null);
            throw new IllegalStateException("simulate failed checkout / audit");
        }));
        assertTrue(sealedRepository.findScoped(scope.binding.getId(), scope.merchant,
            scope.store, scope.terminal, scope.binding.getSaleKeyId(), Kind.TMS).isEmpty());
        assertTrue(audits.findByMerchantIdOrderByCreatedAtDesc(scope.merchant).isEmpty());
    }

    @Test
    @Transactional
    void scopeMismatchCannotReadCiphertextOrDecryptIt() {
        Scope scope = seed();
        assertTrue(vault.storeIfEnabled(scope.binding, "TMS-RECEIPT-1234"));
        assertTrue(sealedRepository.findScoped(scope.binding.getId(), UUID.randomUUID(),
            scope.store, scope.terminal, scope.binding.getSaleKeyId(), Kind.TMS).isEmpty());
    }
}

