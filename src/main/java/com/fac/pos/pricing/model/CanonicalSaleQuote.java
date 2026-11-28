package com.fac.pos.pricing.model;

import com.fac.pos.pricing.model.QuoteAmountCalculator.Amounts;
import com.fac.pos.pricing.model.QuoteAmountCalculator.Policy;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * PROPOSED immutable quote document. A digest identifies contents, not
 * authenticity. This is not an issuer, verified price source, stock hold,
 * checkout admission, or payment authorization.
 */
public final class CanonicalSaleQuote {
    public record Scope(UUID merchantId, UUID storeId, UUID terminalId, UUID actorId) {
        public Scope {
            Objects.requireNonNull(merchantId);
            Objects.requireNonNull(storeId);
            Objects.requireNonNull(terminalId);
            Objects.requireNonNull(actorId);
        }
    }

    public record DraftRef(UUID draftId, int version) {
        public DraftRef {
            Objects.requireNonNull(draftId);
            if (version < 1) throw new IllegalArgumentException("Invalid draft version");
        }
    }

    /** Evidence UUID is only a reference; this model cannot verify its provenance. */
    public record PricedLine(String barcode, String stockCode, long unitMinor,
            int quantity, int taxBasisPoints, UUID priceEvidenceId, Instant priceValidUntil) {
        public PricedLine {
            if (barcode == null || !barcode.matches("[A-Za-z0-9._-]{1,64}")
                    || stockCode == null || !stockCode.matches("[A-Za-z0-9._-]{1,128}")) {
                throw new IllegalArgumentException("Invalid proposed product identity");
            }
            Objects.requireNonNull(priceEvidenceId);
            Objects.requireNonNull(priceValidUntil);
        }
    }

    /**
     * A line identity is scoped to the full immutable quote document AND its
     * zero-based ordinal. Barcode alone cannot identify a refund/sale row.
     * This reference is local metadata, NOT proof of provider authenticity.
     */
    public record LineReference(UUID quoteId, String documentSha256, int index,
            String barcode, String stockCode, UUID priceEvidenceId) {
        public LineReference {
            Objects.requireNonNull(quoteId);
            Objects.requireNonNull(documentSha256);
            Objects.requireNonNull(barcode);
            Objects.requireNonNull(stockCode);
            Objects.requireNonNull(priceEvidenceId);
            if (index < 0 || !documentSha256.matches("[0-9a-f]{64}")) {
                throw new IllegalArgumentException("Invalid proposed quote line reference");
            }
        }
    }

    private final UUID quoteId;
    private final Scope scope;
    private final DraftRef draft;
    private final Instant issuedAt;
    private final Instant expiresAt;
    private final Policy policy;
    private final List<PricedLine> lines;
    private final QuoteAmountCalculator.Quote calculated;
    private final String digest;

    private CanonicalSaleQuote(UUID quoteId, Scope scope, DraftRef draft, Instant issuedAt,
            Instant expiresAt, Policy policy, List<PricedLine> lines) {
        this.quoteId = Objects.requireNonNull(quoteId);
        this.scope = Objects.requireNonNull(scope);
        this.draft = Objects.requireNonNull(draft);
        this.issuedAt = Objects.requireNonNull(issuedAt);
        this.expiresAt = Objects.requireNonNull(expiresAt);
        this.policy = Objects.requireNonNull(policy);
        this.lines = List.copyOf(lines);
        if (!expiresAt.isAfter(issuedAt) || this.lines.isEmpty() || this.lines.size() > 500) {
            throw new IllegalArgumentException("Invalid proposed quote validity or size");
        }
        // Quote rows are ordered *line instances*, not a map keyed by barcode.
        // Different discounts, price/tax conditions and refund allocations may
        // legitimately use the same exact product barcode on distinct rows.
        for (var line : this.lines) {
            if (line.priceValidUntil().isBefore(expiresAt)) {
                throw new IllegalArgumentException("Quote exceeds price evidence validity");
            }
        }
        calculated = QuoteAmountCalculator.calculate(policy, this.lines.stream().map(line ->
            new QuoteAmountCalculator.Line(policy.currency(), line.unitMinor(),
                line.quantity(), line.taxBasisPoints())).toList());
        digest = digestDocument();
    }

    /**
     * Only future trusted server-side code may assemble this model. It must
     * establish price/stock/evidence authority independently; do not map a
     * client request or UNPRICED draft directly into priced lines.
     */
    public static CanonicalSaleQuote assemble(UUID quoteId, Scope scope, DraftRef draft,
            Instant issuedAt, Instant expiresAt, Policy policy, List<PricedLine> lines) {
        return new CanonicalSaleQuote(quoteId, scope, draft, issuedAt, expiresAt, policy, lines);
    }

    public UUID quoteId() { return quoteId; }
    public Scope scope() { return scope; }
    public DraftRef draft() { return draft; }
    public Instant issuedAt() { return issuedAt; }
    public Instant expiresAt() { return expiresAt; }
    public Policy policy() { return policy; }
    public List<PricedLine> lines() { return lines; }
    public QuoteAmountCalculator.Quote calculated() { return calculated; }
    public String sha256() { return digest; }

    /**
     * Resolve a stable, read-only ordinal in this quote. Same-barcode lines
     * remain distinct. The hash identifies content but is NOT a signature.
     */
    public LineReference lineReference(int index) {
        if (index < 0 || index >= lines.size()) {
            throw new IllegalArgumentException("Quote line index out of range");
        }
        var line = lines.get(index);
        return new LineReference(quoteId, digest, index,
            line.barcode(), line.stockCode(), line.priceEvidenceId());
    }

    /**
     * Structural guard only. Recheck actual authorization, price, stock,
     * one-time consumption, and server persistence separately.
     * Validity is [issuedAt, expiresAt); no implicit grace period.
     */
    public boolean matchesCurrentContext(Scope currentScope, DraftRef currentDraft, Instant now) {
        return scope.equals(currentScope) && draft.equals(currentDraft) && now != null
            && !now.isBefore(issuedAt) && now.isBefore(expiresAt);
    }

    /** Fresh copy of the immutable V1 canonical representation. */
    public byte[] canonicalBytes() {
        try {
            var bytes = new ByteArrayOutputStream();
            try (var out = new DataOutputStream(bytes)) {
                text(out, "FAC-POS-CANONICAL-QUOTE-V1");
                uuid(out, quoteId);
                uuid(out, scope.merchantId());
                uuid(out, scope.storeId());
                uuid(out, scope.terminalId());
                uuid(out, scope.actorId());
                uuid(out, draft.draftId());
                out.writeInt(draft.version());
                instant(out, issuedAt);
                instant(out, expiresAt);
                text(out, policy.currency().code());
                out.writeInt(policy.currency().minorDigits());
                text(out, policy.treatment().name());
                text(out, policy.rounding().name());
                out.writeInt(lines.size());
                for (int i = 0; i < lines.size(); i++) {
                    var line = lines.get(i);
                    text(out, line.barcode());
                    text(out, line.stockCode());
                    out.writeLong(line.unitMinor());
                    out.writeInt(line.quantity());
                    out.writeInt(line.taxBasisPoints());
                    uuid(out, line.priceEvidenceId());
                    instant(out, line.priceValidUntil());
                    amounts(out, calculated.lines().get(i));
                }
                amounts(out, calculated.total());
            }
            return bytes.toByteArray();
        } catch (IOException impossible) {
            throw new IllegalStateException("Canonical quote encoding unavailable", impossible);
        }
    }

    private String digestDocument() {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(canonicalBytes()));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 unavailable", impossible);
        }
    }

    private static void text(DataOutputStream out, String value) throws IOException {
        var utf8 = value.getBytes(StandardCharsets.UTF_8);
        out.writeInt(utf8.length);
        out.write(utf8);
    }
    private static void uuid(DataOutputStream out, UUID value) throws IOException {
        out.writeLong(value.getMostSignificantBits());
        out.writeLong(value.getLeastSignificantBits());
    }
    private static void instant(DataOutputStream out, Instant value) throws IOException {
        out.writeLong(value.getEpochSecond());
        out.writeInt(value.getNano());
    }
    private static void amounts(DataOutputStream out, Amounts value) throws IOException {
        out.writeLong(value.netMinor());
        out.writeLong(value.taxMinor());
        out.writeLong(value.grossMinor());
    }
}
