package com.fac.pos.pricing.model;

import com.fac.pos.pricing.entity.InternalPricePolicyEvidenceSubmission.Category;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Canonical domain-scoped message for a DETACHED issuer Ed25519 signature.
 * It is not legal attestation, issuer authenticity, price or tax approval.
 * The caller must independently compare every field with trusted V39/V41
 * storage before interpreting any signature check.
 */
public record SignedEvidenceEnvelope(
        UUID merchantId, UUID storeId, UUID claimId, long draftVersion,
        Category category, String sha256Fingerprint, String issuerKeyId,
        Instant issuedAt, Instant expiresAt) {
    private static final String DOMAIN = "fac-pos-issuer-evidence-attestation-v1";

    public SignedEvidenceEnvelope {
        Objects.requireNonNull(merchantId);
        Objects.requireNonNull(storeId);
        Objects.requireNonNull(claimId);
        Objects.requireNonNull(category);
        Objects.requireNonNull(issuedAt);
        Objects.requireNonNull(expiresAt);
        if (draftVersion < 0 || sha256Fingerprint == null
                || !sha256Fingerprint.matches("[0-9a-f]{64}")
                || issuerKeyId == null
                || !issuerKeyId.matches("[A-Za-z0-9._-]{1,80}")
                || !expiresAt.isAfter(issuedAt)) {
            throw new IllegalArgumentException("Invalid signed evidence envelope");
        }
    }

    /**
     * Fixed field order, versioned domain and length-prefixed UTF-8 values
     * avoid ambiguous serialization, padding, separators and JSON key order.
     */
    public byte[] canonicalBytes() {
        try {
            var buffer = new ByteArrayOutputStream();
            var data = new DataOutputStream(buffer);
            for (String part : new String[]{
                    DOMAIN,
                    merchantId.toString(),
                    storeId.toString(),
                    claimId.toString(),
                    Long.toString(draftVersion),
                    category.name(),
                    sha256Fingerprint,
                    issuerKeyId,
                    Long.toString(issuedAt.getEpochSecond()),
                    Integer.toString(issuedAt.getNano()),
                    Long.toString(expiresAt.getEpochSecond()),
                    Integer.toString(expiresAt.getNano())
            }) {
                var bytes = part.getBytes(StandardCharsets.UTF_8);
                data.writeInt(bytes.length);
                data.write(bytes);
            }
            data.flush();
            return buffer.toByteArray();
        } catch (IOException impossible) {
            throw new IllegalStateException("Canonical evidence encoding failed");
        }
    }
}
