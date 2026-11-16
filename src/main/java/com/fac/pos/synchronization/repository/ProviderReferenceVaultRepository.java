package com.fac.pos.synchronization.repository;

import com.fac.pos.synchronization.port.ProviderReferenceAttestation.Kind;
import com.fac.pos.synchronization.service.ProviderReferenceCipher.Sealed;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Versioned bytea ciphertext storage. No plaintext reference is ever persisted.
 * All mutations belong to the caller's Spring JDBC/JPA transaction.
 */
@Repository
public class ProviderReferenceVaultRepository {
    private final JdbcTemplate jdbc;

    public ProviderReferenceVaultRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public int insertIfAbsent(UUID bindingId, UUID merchantId, UUID storeId,
            UUID terminalId, UUID saleKeyId, Kind kind, Sealed sealed, Instant now) {
        return jdbc.update("""
            INSERT INTO pos_sale_provider_reference_vault
              (binding_id, merchant_id, store_id, terminal_id, sale_key_id,
               provider_kind, key_version, nonce, sealed_reference, created_at)
            VALUES (?, ?, ?, ?, ?, ?, 1, ?, ?, ?)
            ON CONFLICT (binding_id) DO NOTHING
            """,
            bindingId, merchantId, storeId, terminalId, saleKeyId, kind.name(),
            sealed.nonce(), sealed.ciphertext(), Timestamp.from(now));
    }

    public Optional<Envelope> findScoped(UUID bindingId, UUID merchantId, UUID storeId,
            UUID terminalId, UUID saleKeyId, Kind kind) {
        List<Envelope> result = jdbc.query("""
            SELECT key_version, nonce, sealed_reference
            FROM pos_sale_provider_reference_vault
            WHERE binding_id = ? AND merchant_id = ? AND store_id = ?
              AND terminal_id = ? AND sale_key_id = ? AND provider_kind = ?
            """, (rs, row) -> new Envelope(rs.getInt(1),
                new Sealed(rs.getBytes(2), rs.getBytes(3))),
            bindingId, merchantId, storeId, terminalId, saleKeyId, kind.name());
        return result.stream().findFirst();
    }

    /** Append-only V2 rewrap, never UPDATE/DELETE the original V1 row. */
    public int insertVersionTwoIfAbsent(UUID bindingId, UUID merchantId,
            UUID storeId, UUID terminalId, UUID saleKeyId, Kind kind,
            Sealed sealed, UUID actorUserId, Instant now) {
        return jdbc.update("""
            INSERT INTO pos_sale_provider_reference_vault_versions
              (binding_id, key_version, merchant_id, store_id, terminal_id,
               sale_key_id, provider_kind, nonce, sealed_reference, created_by_user_id, created_at)
            VALUES (?, 2, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT (binding_id, key_version) DO NOTHING
            """, bindingId, merchantId, storeId, terminalId, saleKeyId,
            kind.name(), sealed.nonce(), sealed.ciphertext(), actorUserId, Timestamp.from(now));
    }

    public Optional<Envelope> findVersionTwoScoped(UUID bindingId, UUID merchantId,
            UUID storeId, UUID terminalId, UUID saleKeyId, Kind kind) {
        List<Envelope> rows = jdbc.query("""
            SELECT key_version, nonce, sealed_reference
            FROM pos_sale_provider_reference_vault_versions
            WHERE binding_id = ? AND key_version = 2
              AND merchant_id = ? AND store_id = ? AND terminal_id = ?
              AND sale_key_id = ? AND provider_kind = ?
            """, (rs, row) -> new Envelope(rs.getInt(1),
                new Sealed(rs.getBytes(2), rs.getBytes(3))),
            bindingId, merchantId, storeId, terminalId, saleKeyId, kind.name());
        return rows.stream().findFirst();
    }

    /** Counts for an authorized owner only; no provider IDs returned. */
    public long countVersionOneMissingV2(UUID merchantId, UUID storeId) {
        Long count = jdbc.queryForObject("""
            SELECT count(*) FROM pos_sale_provider_reference_vault v1
            WHERE v1.merchant_id = ? AND v1.store_id = ?
              AND NOT EXISTS (
                SELECT 1 FROM pos_sale_provider_reference_vault_versions v2
                WHERE v2.binding_id = v1.binding_id AND v2.key_version = 2
              )
            """, Long.class, merchantId, storeId);
        return java.util.Objects.requireNonNull(count);
    }

    public long countVersionTwo(UUID merchantId, UUID storeId) {
        Long count = jdbc.queryForObject("""
            SELECT count(*) FROM pos_sale_provider_reference_vault_versions
            WHERE merchant_id = ? AND store_id = ? AND key_version = 2
            """, Long.class, merchantId, storeId);
        return java.util.Objects.requireNonNull(count);
    }

    public long countVerifiedWithoutEscrow(UUID merchantId, UUID storeId) {
        Long count = jdbc.queryForObject("""
            SELECT count(*) FROM pos_sale_provider_reference_bindings b
            WHERE b.merchant_id = ? AND b.store_id = ?
              AND NOT EXISTS (
                SELECT 1 FROM pos_sale_provider_reference_vault v1
                WHERE v1.binding_id = b.id
              )
              AND NOT EXISTS (
                SELECT 1 FROM pos_sale_provider_reference_vault_versions v2
                WHERE v2.binding_id = b.id
              )
            """, Long.class, merchantId, storeId);
        return java.util.Objects.requireNonNull(count);
    }

    /**
     * One SQL snapshot, deployment-wide (all merchants/stores).
     * Intentionally no raw transaction IDs, vendor references or PII.
     * Do NOT expose this method via a merchant-scoped HTTP endpoint.
     */
    public GlobalCutoverSnapshot globalCutoverSnapshot() {
        var items = jdbc.query("""
            SELECT p.v1_writes_allowed,
              (SELECT count(*) FROM pos_sale_provider_reference_vault v1
                 WHERE NOT EXISTS (
                   SELECT 1 FROM pos_sale_provider_reference_vault_versions v2
                   WHERE v2.binding_id = v1.binding_id AND v2.key_version = 2)),
              (SELECT count(*) FROM pos_sale_provider_reference_vault_versions
                 WHERE key_version = 2),
              (SELECT count(*) FROM pos_sale_provider_reference_bindings b
                 WHERE NOT EXISTS (SELECT 1 FROM pos_sale_provider_reference_vault v1
                                    WHERE v1.binding_id = b.id)
                   AND NOT EXISTS (SELECT 1 FROM pos_sale_provider_reference_vault_versions v2
                                    WHERE v2.binding_id = b.id))
            FROM pos_provider_reference_write_policy p
            WHERE p.singleton_id = 1
            """, (rs, row) -> new GlobalCutoverSnapshot(rs.getBoolean(1),
                rs.getLong(2), rs.getLong(3), rs.getLong(4)));
        if (items.size() != 1) {
            throw new IllegalStateException("Provider reference write policy is missing");
        }
        return items.getFirst();
    }

    public record GlobalCutoverSnapshot(boolean v1WritesAllowed,
            long v1OnlyReferences, long versionTwoReferences,
            long verifiedWithoutEscrow) {}

    /**
     * Fixed-size keyset page for independent cryptographic recovery checks.
     * No plaintext references are selected and no offset-based page drift.
     * UUID sorting is performed in PostgreSQL; callers reuse the LAST
     * binding ID as an exclusive cursor. Never expose rows to REST/telemetry.
     */
    public List<V2AuditRow> listVersionTwoAuditPage(UUID afterBindingId, int limit) {
        if (limit < 1 || limit > 101) {
            throw new IllegalArgumentException("Invalid provider vault audit page limit");
        }
        String sql = """
            SELECT binding_id, merchant_id, store_id, terminal_id, sale_key_id,
                   provider_kind, key_version, nonce, sealed_reference
            FROM pos_sale_provider_reference_vault_versions
            """ + (afterBindingId == null ? "" : "WHERE binding_id > ? ") +
                "ORDER BY binding_id LIMIT ?";
        org.springframework.jdbc.core.RowMapper<V2AuditRow> mapper = (rs, index) ->
            new V2AuditRow(
                rs.getObject("binding_id", UUID.class),
                rs.getObject("merchant_id", UUID.class),
                rs.getObject("store_id", UUID.class),
                rs.getObject("terminal_id", UUID.class),
                rs.getObject("sale_key_id", UUID.class),
                Kind.valueOf(rs.getString("provider_kind")),
                rs.getInt("key_version"),
                new Sealed(rs.getBytes("nonce"), rs.getBytes("sealed_reference")));
        return afterBindingId == null
            ? jdbc.query(sql, mapper, limit)
            : jdbc.query(sql, mapper, afterBindingId, limit);
    }

    public record V2AuditRow(UUID bindingId, UUID merchantId, UUID storeId,
            UUID terminalId, UUID saleKeyId, Kind providerKind, int keyVersion,
            Sealed sealed) {}

    public record Envelope(int keyVersion, Sealed sealed) {}
}
