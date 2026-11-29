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
