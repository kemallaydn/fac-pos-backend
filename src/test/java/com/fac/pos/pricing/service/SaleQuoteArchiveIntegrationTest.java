package com.fac.pos.pricing.service;

import static com.fac.pos.pricing.model.CanonicalSaleQuote.*;
import static com.fac.pos.pricing.model.QuoteAmountCalculator.*;
import static org.junit.jupiter.api.Assertions.*;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import com.fac.pos.pricing.model.CanonicalSaleQuote;

@Testcontainers
@SpringBootTest(properties = {
    "identity.login.jwt.secret=integration-test-secret-longer-than-32-characters",
    "identity.login.web.enabled=false",
    "identity.login.security.filter-enabled=false"
})
class SaleQuoteArchiveIntegrationTest {
    @Container static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");
    @DynamicPropertySource
    static void postgres(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }
    @Autowired JdbcTemplate jdbc;
    @Autowired NamedParameterJdbcTemplate named;
    @Autowired PlatformTransactionManager manager;
    private static final Instant NOW = Instant.parse("2026-11-24T10:00:00Z");
    private Scope scope;
    private DraftRef draft;
    private CanonicalSaleQuote quote;

    @BeforeEach
    void setup() {
        scope = new Scope(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
        draft = new DraftRef(UUID.randomUUID(), 1);
        Timestamp at = Timestamp.from(NOW);
        jdbc.update("INSERT INTO pos_merchants (id,code,name,status,created_at,updated_at) VALUES (?,?,?,'ACTIVE',?,?)",
            scope.merchantId(), "M-"+scope.merchantId(), "Merchant", at, at);
        jdbc.update("INSERT INTO pos_stores (id,merchant_id,code,name,status,created_at,updated_at) VALUES (?,?,?,?,'ACTIVE',?,?)",
            scope.storeId(), scope.merchantId(), "S-"+scope.storeId(), "Store", at, at);
        jdbc.update("INSERT INTO pos_terminals (id,merchant_id,store_id,code,status,created_at,updated_at) VALUES (?,?,?,?,'PENDING',?,?)",
            scope.terminalId(), scope.merchantId(), scope.storeId(), "T-"+scope.terminalId(), at, at);
        jdbc.update("INSERT INTO pos_users (id,identity_id,display_name,active,created_at,updated_at) VALUES (?,?,?,true,?,?)",
            scope.actorId(), "quote-"+scope.actorId(), "Actor", at, at);
        jdbc.update("""
            INSERT INTO pos_identity_drafts
                (id,merchant_id,store_id,terminal_id,created_by_user_id,items_json,version,created_at,updated_at)
            VALUES (?,?,?,?,?,CAST(? AS jsonb),1,?,?)
            """, draft.draftId(), scope.merchantId(), scope.storeId(), scope.terminalId(), scope.actorId(),
            "[{\"barcode\":\"001\",\"stockCode\":\"STOCK-A\",\"description\":\"Item\",\"quantity\":2}]", at, at);
        quote = assemble(UUID.randomUUID(), scope, draft, NOW, NOW.plusSeconds(120),
            new Policy(new CurrencyUnit("TRY",2),TaxTreatment.INCLUDED,TaxRounding.HALF_UP),
            List.of(new PricedLine("001","STOCK-A",12000,2,2000,UUID.randomUUID(),NOW.plusSeconds(120))));
    }

    private SaleQuoteArchive archive(Instant at) {
        return new SaleQuoteArchive(named, manager, Clock.fixed(at, ZoneOffset.UTC));
    }

    private UUID reservation(String digest) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
            INSERT INTO pos_sale_idempotency_keys
                (id,merchant_id,store_id,terminal_id,client_transaction_id,payload_sha256,created_by_user_id,state,created_at,updated_at)
            VALUES (?,?,?,?,?,?,?,'RESERVED',?,?)
            """, id,scope.merchantId(),scope.storeId(),scope.terminalId(),UUID.randomUUID(),
            digest,scope.actorId(),Timestamp.from(NOW),Timestamp.from(NOW));
        return id;
    }

    @Test
    void exactReplaySurvivesExpiryAndDifferentReservationIsDenied() {
        var archive = archive(NOW);
        archive.store(quote);
        UUID sale = reservation(quote.sha256());
        assertFalse(archive.bind(quote,sale).duplicate());
        assertTrue(archive(NOW.plusSeconds(300)).bind(quote,sale).duplicate());
        assertThrows(IllegalStateException.class, () -> archive.bind(quote,reservation(quote.sha256())));
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM pos_sale_quote_bindings WHERE quote_id=?",
            Integer.class,quote.quoteId()));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
            "DELETE FROM pos_sale_quote_bindings WHERE quote_id=?",quote.quoteId()));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
            "UPDATE pos_sale_quotes SET document_sha256=? WHERE id=?","b".repeat(64),quote.quoteId()));
    }

    @Test
    void mismatchedDigestExpiredAndStaleDraftCannotBind() {
        archive(NOW).store(quote);
        assertThrows(IllegalStateException.class, () -> archive(NOW).bind(quote,reservation("b".repeat(64))));
        UUID sale = reservation(quote.sha256());
        assertThrows(IllegalStateException.class, () -> archive(quote.expiresAt()).bind(quote,sale));
        jdbc.update("UPDATE pos_identity_drafts SET version=2 WHERE id=?",draft.draftId());
        assertThrows(IllegalStateException.class, () -> archive(NOW).bind(quote,sale));
        assertEquals(0,jdbc.queryForObject("SELECT count(*) FROM pos_sale_quote_bindings WHERE quote_id=?",
            Integer.class,quote.quoteId()));
    }

    @Test
    void differentProductOrQuantityCannotBeArchivedAgainstCurrentDraft() {
        var invalid = assemble(UUID.randomUUID(),scope,draft,NOW,quote.expiresAt(),quote.policy(),
            List.of(new PricedLine("001","STOCK-A",12000,3,2000,UUID.randomUUID(),quote.expiresAt())));
        assertThrows(IllegalStateException.class, () -> archive(NOW).store(invalid));
    }

    @Test
    void twoReservationsRacingForOneQuoteHaveExactlyOneWinner() throws Exception {
        archive(NOW).store(quote);
        UUID a=reservation(quote.sha256()), b=reservation(quote.sha256());
        var ready=new CountDownLatch(2);
        var go=new CountDownLatch(1);
        java.util.function.Function<UUID,Callable<Boolean>> attempt = id -> () -> {
            ready.countDown();
            if (!go.await(10,TimeUnit.SECONDS)) throw new IllegalStateException("start timeout");
            try { return !archive(NOW).bind(quote,id).duplicate(); }
            catch (IllegalStateException expected) { return false; }
        };
        try(var pool=Executors.newFixedThreadPool(2)) {
            var left=pool.submit(attempt.apply(a)); var right=pool.submit(attempt.apply(b));
            assertTrue(ready.await(10,TimeUnit.SECONDS));
            go.countDown();
            assertNotEquals(left.get(20,TimeUnit.SECONDS),right.get(20,TimeUnit.SECONDS));
        }
        assertEquals(1,jdbc.queryForObject("SELECT count(*) FROM pos_sale_quote_bindings WHERE quote_id=?",
            Integer.class,quote.quoteId()));
    }
}
