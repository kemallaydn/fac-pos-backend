package com.fac.pos.drafts.repository;

import com.fac.pos.drafts.model.IdentityDraftLine;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/** Only writes nonmonetary item identity JSON; no payment transition exists. */
@Repository
public class IdentityDraftRepository {
    public record Row(
        UUID id, UUID merchantId, UUID storeId, UUID terminalId, UUID userId,
        int version, List<IdentityDraftLine> items, Instant updatedAt) {}

    private final NamedParameterJdbcTemplate sql;
    private final ObjectMapper mapper;

    public IdentityDraftRepository(NamedParameterJdbcTemplate sql, ObjectMapper mapper) {
        this.sql = sql;
        this.mapper = mapper;
    }

    public int insert(UUID id, UUID merchantId, UUID storeId, UUID terminalId,
            UUID userId, List<IdentityDraftLine> items, Instant at) {
        return sql.update("""
            INSERT INTO pos_identity_drafts
              (id, merchant_id, store_id, terminal_id, created_by_user_id,
               items_json, version, created_at, updated_at)
            VALUES (:id, :merchant, :store, :terminal, :user,
                    cast(:items as jsonb), 1, :at, :at)
            ON CONFLICT (id) DO NOTHING
            """, params(id, merchantId, storeId, terminalId, userId)
                .addValue("items", json(items)).addValue("at", java.sql.Timestamp.from(at)));
    }

    public int update(UUID id, UUID merchantId, UUID storeId, UUID terminalId,
            UUID userId, int expectedVersion, List<IdentityDraftLine> items, Instant at) {
        return sql.update("""
            UPDATE pos_identity_drafts
               SET items_json = cast(:items as jsonb),
                   version = version + 1,
                   updated_at = :at
             WHERE id = :id AND merchant_id = :merchant AND store_id = :store
               AND terminal_id = :terminal AND created_by_user_id = :user
               AND version = :version AND version < 2147483647
            """, params(id, merchantId, storeId, terminalId, userId)
                .addValue("version", expectedVersion)
                .addValue("items", json(items)).addValue("at", java.sql.Timestamp.from(at)));
    }

    /** Hard delete only the exact author/terminal-scoped row and version. */
    public int delete(UUID id, UUID merchantId, UUID storeId, UUID terminalId,
            UUID userId, int expectedVersion) {
        return sql.update("""
            DELETE FROM pos_identity_drafts
             WHERE id = :id AND merchant_id = :merchant AND store_id = :store
               AND terminal_id = :terminal AND created_by_user_id = :user
               AND version = :version
            """, params(id, merchantId, storeId, terminalId, userId)
                .addValue("version", expectedVersion));
    }

    /** Exact owned draft: scope in SQL before any foreign JSON is materialized. */
    public Optional<Row> findOwned(UUID merchant, UUID store, UUID terminal, UUID user, UUID id) {
        var rows = sql.query("""
            SELECT id, merchant_id, store_id, terminal_id, created_by_user_id,
                   version, items_json::text AS items_json, updated_at
              FROM pos_identity_drafts
             WHERE id = :id AND merchant_id = :merchant AND store_id = :store
               AND terminal_id = :terminal AND created_by_user_id = :user
            """, params(id, merchant, store, terminal, user),
            (rs, row) -> new Row(
                rs.getObject("id", UUID.class),
                rs.getObject("merchant_id", UUID.class),
                rs.getObject("store_id", UUID.class),
                rs.getObject("terminal_id", UUID.class),
                rs.getObject("created_by_user_id", UUID.class),
                rs.getInt("version"), parse(rs.getString("items_json")),
                rs.getTimestamp("updated_at").toInstant()));
        return rows.stream().findFirst();
    }

    /** Latest owned, same-tenant terminal draft; no cross-user draft enumeration. */
    public Optional<Row> latest(UUID merchant, UUID store, UUID terminal, UUID user) {
        var rows = sql.query("""
            SELECT id, merchant_id, store_id, terminal_id, created_by_user_id,
                   version, items_json::text AS items_json, updated_at
              FROM pos_identity_drafts
             WHERE merchant_id = :merchant AND store_id = :store
               AND terminal_id = :terminal AND created_by_user_id = :user
             ORDER BY updated_at DESC, id DESC
             LIMIT 1
            """, new MapSqlParameterSource().addValue("merchant", merchant)
                .addValue("store", store).addValue("terminal", terminal)
                .addValue("user", user),
            (rs, index) -> new Row(
                rs.getObject("id", UUID.class),
                rs.getObject("merchant_id", UUID.class),
                rs.getObject("store_id", UUID.class),
                rs.getObject("terminal_id", UUID.class),
                rs.getObject("created_by_user_id", UUID.class),
                rs.getInt("version"), parse(rs.getString("items_json")),
                rs.getTimestamp("updated_at").toInstant()));
        return rows.stream().findFirst();
    }

    /** Bounded, owner/merchant/store/terminal-scoped history metadata; no JSON payload exposed. */
    public record Summary(UUID id, int version, int itemCount, Instant updatedAt) {}

    public List<Summary> history(UUID merchant, UUID store, UUID terminal, UUID user, int limit) {
        if (limit < 1 || limit > 20) throw new IllegalArgumentException("Invalid draft history limit");
        return sql.query("""
            SELECT id, version, jsonb_array_length(items_json) AS item_count, updated_at
              FROM pos_identity_drafts
             WHERE merchant_id = :merchant AND store_id = :store
               AND terminal_id = :terminal AND created_by_user_id = :user
             ORDER BY updated_at DESC, id DESC
             LIMIT :limit
            """, new MapSqlParameterSource().addValue("merchant", merchant)
                .addValue("store", store).addValue("terminal", terminal)
                .addValue("user", user).addValue("limit", limit),
            (rs, row) -> new Summary(rs.getObject("id", UUID.class),
                rs.getInt("version"), rs.getInt("item_count"),
                rs.getTimestamp("updated_at").toInstant()));
    }

    /** Exclusive timestamp/UUID cursor, with full author and terminal scope. */
    public List<Summary> historyBefore(UUID merchant, UUID store, UUID terminal, UUID user,
            int limit, Instant before, UUID beforeId) {
        if (limit < 1 || limit > 20 || before == null || beforeId == null) {
            throw new IllegalArgumentException("Invalid draft history cursor");
        }
        return sql.query("""
            SELECT id, version, jsonb_array_length(items_json) AS item_count, updated_at
              FROM pos_identity_drafts
             WHERE merchant_id = :merchant AND store_id = :store
               AND terminal_id = :terminal AND created_by_user_id = :user
               AND (updated_at, id) < (:before, :beforeId)
             ORDER BY updated_at DESC, id DESC
             LIMIT :limit
            """, new MapSqlParameterSource().addValue("merchant", merchant)
                .addValue("store", store).addValue("terminal", terminal)
                .addValue("user", user).addValue("limit", limit)
                .addValue("before", java.sql.Timestamp.from(before)).addValue("beforeId", beforeId),
            (rs, row) -> new Summary(rs.getObject("id", UUID.class),
                rs.getInt("version"), rs.getInt("item_count"),
                rs.getTimestamp("updated_at").toInstant()));
    }

    private MapSqlParameterSource params(
            UUID id, UUID merchant, UUID store, UUID terminal, UUID user) {
        return new MapSqlParameterSource()
            .addValue("id", id)
            .addValue("merchant", merchant)
            .addValue("store", store)
            .addValue("terminal", terminal)
            .addValue("user", user);
    }

    private String json(List<IdentityDraftLine> items) {
        try {
            return mapper.writeValueAsString(items);
        } catch (JsonProcessingException ex) {
            throw new IllegalArgumentException("Invalid identity draft payload", ex);
        }
    }

    private List<IdentityDraftLine> parse(String json) {
        try {
            return mapper.readValue(json, new TypeReference<List<IdentityDraftLine>>() {});
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Persisted identity draft is invalid", ex);
        }
    }
}
