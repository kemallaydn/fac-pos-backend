package com.fac.pos.sourcing.model;

import com.fac.pos.sourcing.entity.ExternalProviderEvidenceSubmission.Kind;
import com.fac.pos.sourcing.entity.SourcePolicyProposal;
import com.fac.pos.sourcing.entity.SourcePolicyProposal.Capability;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * B3.7a PROPOSED canonical bytes for an independent detached Ed25519 signature.
 * This is NOT the ERP vendor's agreed protocol or independently verified issuer
 * identity. Never accept its fields as trustworthy without exact V49/V51 DB
 * comparison and independently provisioned issuer trust.
 */
public record SignedExternalEvidenceEnvelope(
        UUID merchantId, UUID storeId, Capability capability, UUID proposalId,
        long proposalVersion, UUID submissionId, String providerKey, Kind kind,
        String contractVersion, String declaredSha256, String caseReference,
        Instant observedAt, Instant evidenceExpiresAt, String issuerKeyId,
        Instant signedAt, Instant signatureExpiresAt) {

    private static final String DOMAIN = "fac-pos-external-evidence-attestation-v1";

    public SignedExternalEvidenceEnvelope {
        Objects.requireNonNull(merchantId);
        Objects.requireNonNull(storeId);
        Objects.requireNonNull(capability);
        Objects.requireNonNull(proposalId);
        Objects.requireNonNull(submissionId);
        Objects.requireNonNull(kind);
        Objects.requireNonNull(observedAt);
        Objects.requireNonNull(evidenceExpiresAt);
        Objects.requireNonNull(signedAt);
        Objects.requireNonNull(signatureExpiresAt);
        if (proposalVersion < 1 || proposalVersion > SourcePolicyProposal.MAX_VERSION
                || providerKey == null || !providerKey.matches("[a-z][a-z0-9_-]{0,39}")
                || contractVersion == null
                || !contractVersion.matches("[A-Za-z0-9][A-Za-z0-9._-]{0,39}")
                || declaredSha256 == null || !declaredSha256.matches("[0-9a-f]{64}")
                || caseReference == null || !caseReference.matches("CASE-[A-Z0-9-]{6,40}")
                || issuerKeyId == null || !issuerKeyId.matches("[A-Za-z0-9._-]{1,80}")
                || !evidenceExpiresAt.isAfter(observedAt)
                || signedAt.isBefore(observedAt)
                || !signatureExpiresAt.isAfter(signedAt)
                || signatureExpiresAt.isAfter(evidenceExpiresAt)) {
            throw new IllegalArgumentException("Invalid external signed evidence envelope");
        }
        try {
            if (Duration.between(observedAt, evidenceExpiresAt)
                    .compareTo(ExternalProviderEvidenceSubmissionMaxWindow.VALUE) > 0) {
                throw new IllegalArgumentException("External evidence window exceeds limit");
            }
        } catch (ArithmeticException invalidWindow) {
            throw new IllegalArgumentException("Invalid external evidence interval", invalidWindow);
        }
    }

    /**
     * Domain-separated and length-prefixed to prevent cross-protocol reuse,
     * delimiter ambiguity, JSON canonicalization drift and cross-store replay.
     */
    public byte[] canonicalBytes() {
        try {
            var buffer = new ByteArrayOutputStream();
            var out = new DataOutputStream(buffer);
            for (String value : new String[]{
                    DOMAIN, merchantId.toString(), storeId.toString(), capability.name(),
                    proposalId.toString(), Long.toString(proposalVersion),
                    submissionId.toString(), providerKey, kind.name(), contractVersion,
                    declaredSha256, caseReference,
                    Long.toString(observedAt.getEpochSecond()),
                    Integer.toString(observedAt.getNano()),
                    Long.toString(evidenceExpiresAt.getEpochSecond()),
                    Integer.toString(evidenceExpiresAt.getNano()),
                    issuerKeyId,
                    Long.toString(signedAt.getEpochSecond()),
                    Integer.toString(signedAt.getNano()),
                    Long.toString(signatureExpiresAt.getEpochSecond()),
                    Integer.toString(signatureExpiresAt.getNano())
            }) {
                byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
                out.writeInt(bytes.length);
                out.write(bytes);
            }
            out.flush();
            return buffer.toByteArray();
        } catch (IOException impossible) {
            throw new IllegalStateException("Canonical external evidence encoding failed");
        }
    }

    private static final class ExternalProviderEvidenceSubmissionMaxWindow {
        private static final Duration VALUE =
            com.fac.pos.sourcing.entity.ExternalProviderEvidenceSubmission.MAX_DECLARED_WINDOW;
        private ExternalProviderEvidenceSubmissionMaxWindow() {}
    }
}
