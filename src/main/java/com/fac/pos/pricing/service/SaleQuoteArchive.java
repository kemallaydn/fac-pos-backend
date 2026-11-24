package com.fac.pos.pricing.service;

import com.fac.pos.pricing.model.CanonicalSaleQuote;
import com.fac.pos.pricing.model.CanonicalSaleQuote.Scope;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.Objects;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/** Dormant internal archive; NOT a bean, issuer, trusted admission or dispatch authority. */
final class SaleQuoteArchive {
    private final NamedParameterJdbcTemplate sql;
    private final TransactionTemplate tx;
    private final Clock clock;

    SaleQuoteArchive(NamedParameterJdbcTemplate sql, PlatformTransactionManager manager, Clock clock) {
        this.sql = Objects.requireNonNull(sql);
        this.clock = Objects.requireNonNull(clock);
        tx = new TransactionTemplate(Objects.requireNonNull(manager));
        tx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }

    record Binding(UUID quoteId, UUID saleKeyId, boolean duplicate) {}
    private record DraftLine(String barcode, String stockCode, int quantity) {}

    void store(CanonicalSaleQuote quote) {
        Objects.requireNonNull(quote);
        if (quote.issuedAt().getNano() % 1000 != 0 || quote.expiresAt().getNano() % 1000 != 0) {
            throw new IllegalArgumentException("Quote header requires PostgreSQL microsecond precision");
        }
        tx.executeWithoutResult(status -> {
            var p = params(quote.scope()).addValue("quote", quote.quoteId())
                .addValue("draft", quote.draft().draftId()).addValue("version", quote.draft().version())
                .addValue("issued", Timestamp.from(quote.issuedAt()))
                .addValue("expires", Timestamp.from(quote.expiresAt()))
                .addValue("digest", quote.sha256()).addValue("document", quote.canonicalBytes());
            lockDraft(p);
            var lines = sql.query("""
                SELECT item->>'barcode' AS barcode, item->>'stockCode' AS stock,
                       (item->>'quantity')::integer AS quantity
                FROM pos_identity_drafts d CROSS JOIN LATERAL
                    jsonb_array_elements(d.items_json) WITH ORDINALITY AS e(item, n)
                WHERE d.id=:draft AND d.merchant_id=:merchant AND d.store_id=:store
                    AND d.terminal_id=:terminal AND d.created_by_user_id=:actor AND d.version=:version
                ORDER BY n
                """, p, (rs, n) -> new DraftLine(rs.getString("barcode"), rs.getString("stock"),
                    rs.getInt("quantity")));
            if (!lines.equals(quote.lines().stream().map(line ->
                    new DraftLine(line.barcode(), line.stockCode(), line.quantity())).toList())
                    || !quote.matchesCurrentContext(quote.scope(), quote.draft(), now())) throw conflict();
            if (sql.update("""
                INSERT INTO pos_sale_quotes
                    (id,merchant_id,store_id,terminal_id,actor_user_id,draft_id,draft_version,
                     issued_at,expires_at,document_sha256,canonical_document)
                VALUES (:quote,:merchant,:store,:terminal,:actor,:draft,:version,
                    :issued,:expires,:digest,:document)
                """, p) != 1) throw conflict();
        });
    }

    /**
     * Bind an existing reservation carrying the server-computed quote digest.
     * Duplicate same binding is read-only evidence, never permission to retry.
     * Future admission must wrap reservation creation and binding atomically
     * and verify evidence, actual terminal rights and stock independently.
     */
    Binding bind(CanonicalSaleQuote quote, UUID saleKeyId) {
        Objects.requireNonNull(quote);
        Objects.requireNonNull(saleKeyId);
        return Objects.requireNonNull(tx.execute(status -> {
            var p = params(quote.scope()).addValue("quote", quote.quoteId())
                .addValue("sale", saleKeyId).addValue("digest", quote.sha256());
            var rows = sql.query("""
                SELECT canonical_document, document_sha256, draft_id, draft_version, issued_at, expires_at
                FROM pos_sale_quotes WHERE id=:quote AND merchant_id=:merchant AND store_id=:store
                  AND terminal_id=:terminal AND actor_user_id=:actor FOR UPDATE
                """, p, (rs, n) -> new Stored(rs.getBytes("canonical_document"), rs.getString("document_sha256"),
                    rs.getObject("draft_id", UUID.class), rs.getInt("draft_version"),
                    rs.getTimestamp("issued_at").toInstant(), rs.getTimestamp("expires_at").toInstant()));
            if (rows.size() != 1) throw conflict();
            var stored = rows.getFirst();
            if (!stored.digest().equals(quote.sha256())
                    || !stored.digest().equals(sha256(stored.document()))
                    || !MessageDigest.isEqual(stored.document(), quote.canonicalBytes())
                    || !stored.draft().equals(quote.draft().draftId())
                    || stored.version() != quote.draft().version()
                    || !stored.issued().equals(quote.issuedAt()) || !stored.expires().equals(quote.expiresAt())) {
                throw conflict();
            }
            var bound = sql.query("""
                SELECT sale_key_id FROM pos_sale_quote_bindings WHERE quote_id=:quote
                """, p, (rs, n) -> rs.getObject("sale_key_id", UUID.class));
            if (!bound.isEmpty()) {
                if (bound.size() != 1 || !saleKeyId.equals(bound.getFirst())) throw conflict();
                return new Binding(quote.quoteId(), saleKeyId, true);
            }
            p.addValue("draft", stored.draft()).addValue("version", stored.version());
            lockDraft(p);
            // Scoped reservation must exist and carry the exact immutable digest.
            var reservations = sql.query("""
                SELECT id FROM pos_sale_idempotency_keys
                WHERE id=:sale AND merchant_id=:merchant AND store_id=:store
                  AND terminal_id=:terminal AND created_by_user_id=:actor
                  AND payload_sha256=:digest AND state='RESERVED' FOR UPDATE
                """, p, (rs, n) -> rs.getObject("id", UUID.class));
            if (reservations.size() != 1) throw conflict();
            // Do not bind to a reservation already used by the lifecycle model.
            Integer events = sql.queryForObject("""
                SELECT count(*) FROM pos_sale_lifecycle_events
                WHERE merchant_id=:merchant AND sale_key_id=:sale
                """, p, Integer.class);
            Instant at = now();
            if (events == null || events != 0 ||
                    !quote.matchesCurrentContext(quote.scope(), quote.draft(), at)) throw conflict();
            if (sql.update("""
                INSERT INTO pos_sale_quote_bindings
                    (quote_id,merchant_id,store_id,terminal_id,actor_user_id,sale_key_id,document_sha256,bound_at)
                VALUES (:quote,:merchant,:store,:terminal,:actor,:sale,:digest,:at)
                """, p.addValue("at", Timestamp.from(at))) != 1) throw conflict();
            return new Binding(quote.quoteId(), saleKeyId, false);
        }));
    }

    private record Stored(byte[] document, String digest, UUID draft, int version, Instant issued, Instant expires) {}

    private void lockDraft(MapSqlParameterSource p) {
        var rows = sql.query("""
            SELECT id FROM pos_identity_drafts
            WHERE id=:draft AND merchant_id=:merchant AND store_id=:store AND terminal_id=:terminal
              AND created_by_user_id=:actor AND version=:version FOR UPDATE
            """, p, (rs, n) -> rs.getObject("id", UUID.class));
        if (rows.size() != 1) throw conflict();
    }

    private Instant now() { return clock.instant().truncatedTo(ChronoUnit.MICROS); }

    private static String sha256(byte[] document) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(document));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 unavailable", impossible);
        }
    }

    private static MapSqlParameterSource params(Scope scope) {
        return new MapSqlParameterSource().addValue("merchant", scope.merchantId())
            .addValue("store", scope.storeId()).addValue("terminal", scope.terminalId())
            .addValue("actor", scope.actorId());
    }

    private static IllegalStateException conflict() {
        return new IllegalStateException("Quote scope, content, draft or binding conflict");
    }
}
