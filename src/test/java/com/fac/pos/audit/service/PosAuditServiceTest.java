package com.fac.pos.audit.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

import com.fac.pos.audit.dto.response.OwnerAuditHistoryResponse;
import com.fac.pos.audit.entity.PosAuditEvent;
import com.fac.pos.audit.repository.PosAuditEventRepository;
import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class PosAuditServiceTest {
    private final PosAuditEventRepository repository = mock(PosAuditEventRepository.class);
    private final PosAuditService service = new PosAuditService(repository);
    private final UUID merchantId = UUID.randomUUID();
    private final UUID storeId = UUID.randomUUID();
    private final UUID actorUserId = UUID.randomUUID();
    private final UUID subjectId = UUID.randomUUID();

    @Test
    void acceptedAuditActionStoresOnlyTypedIdentifiersAndApprovedTrackingReference() {
        service.record(merchantId, storeId, null, actorUserId,
            "OWNER_BOOTSTRAPPED", subjectId, "APPROVAL-REF-001");
        ArgumentCaptor<PosAuditEvent> captured = ArgumentCaptor.forClass(PosAuditEvent.class);
        verify(repository).save(captured.capture());
        var stored = captured.getValue();
        assertNotNull(stored.getId());
        assertNotNull(stored.getCreatedAt());
        assertEquals(merchantId, stored.getMerchantId());
        assertEquals(storeId, stored.getStoreId());
        assertEquals(actorUserId, stored.getActorUserId());
        assertEquals(subjectId, stored.getSubjectId());
        assertEquals("OWNER_BOOTSTRAPPED", stored.getAction());
        assertEquals("APPROVAL-REF-001", stored.getApprovalReference());
    }

    @Test
    void nullApprovalReferenceRemainsAllowedForExistingNonProvisioningEvents() {
        service.record(merchantId, storeId, null, actorUserId,
            "MEMBERSHIP_GRANTED", subjectId, null);
        service.record(merchantId, storeId, null, actorUserId,
            "DEVICE_PROOF_ISSUED", subjectId, null);
        verify(repository, times(2)).save(any(PosAuditEvent.class));
    }

    @Test
    void nonConstantAuditActionIsRejectedWithoutSavingOrEchoingPayload() {
        for (String invalid : new String[] {
            "", "payment_started", "UNKNOWN ACTION", "MEMBERSHIP_GRANTED\nAuthorization: Bearer secret",
            "ACTION; DROP TABLE", "A".repeat(49), "PAYMENT=SECRET"
        }) {
            var error = assertThrows(IllegalArgumentException.class,
                () -> service.record(merchantId, storeId, null, actorUserId,
                    invalid, subjectId, null));
            assertEquals("Invalid audit action code", error.getMessage());
            if (!invalid.isEmpty()) {
                assertFalse(error.getMessage().contains(invalid));
            }
        }
        verifyNoInteractions(repository);
    }

    @Test
    void allObservedProducerActionCodesRemainAdmitted() {
        var codes=java.util.List.of(
            "OWNER_BOOTSTRAPPED",
            "OPERATOR_PROVISIONED",
            "MEMBERSHIP_GRANTED",
            "MEMBERSHIP_ROLE_CHANGED",
            "MEMBERSHIP_DEACTIVATED",
            "STORE_ASSIGNED",
            "TERMINAL_REGISTERED",
            "TERMINAL_SUSPENDED",
            "TERMINAL_REVOKED",
            "TERMINAL_ACTIVATED",
            "DEVICE_KEY_ADMITTED",
            "DEVICE_KEY_REVOKED",
            "DEVICE_PROOF_ISSUED",
            "DEVICE_PROOF_VERIFIED",
            "INTERNAL_PRICE_DRAFT_CREATED",
            "INTERNAL_PRICE_DRAFT_REVISED",
            "INTERNAL_CATALOG_PRODUCT_CREATED",
            "INTERNAL_CATALOG_PRODUCT_UPDATED",
            "INTERNAL_CATALOG_BARCODE_ADDED",
            "INTERNAL_CATALOG_PRODUCT_DISABLED",
            "PROVIDER_REFERENCE_REWRAPPED_V2",
            "SALE_RECONCILIATION_OPENED",
            "INTERNAL_PRICE_EVIDENCE_ENCRYPTED",
            "INTERNAL_UNIT_DEFINITION_PROPOSED",
            "INTERNAL_PRICE_REVIEW_PROPOSED",
            "INTERNAL_PRICE_EVIDENCE_SUBMITTED",
            "INTERNAL_CATEGORY_REVIEW_RECORDED",
            "INTERNAL_CATEGORY_PROPOSED",
            "INTERNAL_PRODUCT_CATEGORY_PROPOSED",
            "PROVIDER_REFERENCE_ATTESTED",
            "PROVIDER_REFERENCE_VAULTED",
            "INTERNAL_PRICE_INTEGRITY_CHECKED",
            "INTERNAL_UNIT_CONVERSION_PROPOSED",
            "INTERNAL_STOCK_COUNT_PROPOSED"
        );
        for(String code:codes) service.record(merchantId,storeId,null,actorUserId,code,subjectId,null);
        var captured=ArgumentCaptor.forClass(PosAuditEvent.class);
        verify(repository,times(codes.size())).save(captured.capture());
        assertEquals(codes,captured.getAllValues().stream().map(PosAuditEvent::getAction).toList());
    }

    @Test
    void syntacticallyValidButUnregisteredActionNeverStoresOrEchoesText() {
        for(String invalid:new String[]{"UNKNOWN","UNREGISTERED_ACTION","PAYMENT_CARD_4111111111111111",
                "CUSTOMER_PHONE_5550000000","INTERNAL_PRICE_DRAFT_CREATED_123",null}) {
            var error=assertThrows(IllegalArgumentException.class,()->service.record(
                merchantId,storeId,null,actorUserId,invalid,subjectId,null));
            assertEquals("Invalid audit action code",error.getMessage());
        }
        verifyNoInteractions(repository);
    }

    @Test
    void rejectsEmailCredentialsPaymentCardAndRawProviderPayloadAsApprovalReference() {
        String[] unsafe = {
            "", " ", "person@example.test", "Bearer eyJsecret", "BasicSECRET",
            "eyJhbGciOiJub25lIn0.eyJzdWIiOiJib2IifQ.sig",
            "https://provider.example/approve", "4111111111111111",
            "{\"token\":\"PRIVATE\"}", "CASE\npassword", "CASE\r\nAUTH",
            "test?password=secret", "A".repeat(129)
        };
        for (String value : unsafe) {
            var error = assertThrows(IllegalArgumentException.class,
                () -> service.record(merchantId, storeId, null, actorUserId,
                    "OWNER_BOOTSTRAPPED", subjectId, value));
            assertEquals("Invalid audit approval tracking reference", error.getMessage());
            // Blank input is a substring of any human-readable error message.
            // Exact fixed-message equality above already proves no payload echo.
            if (!value.isBlank()) {
                assertFalse(error.getMessage().contains(value),
                    "Never echo rejected PII/credential text in exception");
            }
        }
        verifyNoInteractions(repository);
    }

    @Test
    void approvalReferenceCannotBeAttachedToArbitraryFinancialOrDeviceActions() {
        var denied = assertThrows(IllegalArgumentException.class,
            () -> service.record(merchantId, storeId, null, actorUserId,
                "DEVICE_PROOF_ISSUED", subjectId, "APPROVAL-REF-001"));
        assertEquals("Invalid audit approval tracking reference", denied.getMessage());
        verifyNoInteractions(repository);
    }

    @Test
    void ownerAuditResponseProjectionNeverHasApprovalOrProviderSecrets() {
        var fields = Arrays.stream(OwnerAuditHistoryResponse.class.getRecordComponents())
            .map(RecordComponent::getName).toList();
        var entryFields = Arrays.stream(OwnerAuditHistoryResponse.Entry.class.getRecordComponents())
            .map(RecordComponent::getName).toList();
        for (String prohibited : new String[] {
            "approvalReference", "identityId", "email", "accessToken",
            "password", "providerReference", "pan", "cvv", "rawPayload"
        }) {
            assertFalse(fields.contains(prohibited));
            assertFalse(entryFields.contains(prohibited));
        }
        assertTrue(entryFields.contains("eventId"));
        assertTrue(entryFields.contains("actorUserId"));
        assertTrue(entryFields.contains("subjectId"));
    }
}
