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

    public record Envelope(int keyVersion, Sealed sealed) {}
}
