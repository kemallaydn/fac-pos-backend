package com.fac.pos.sales.service;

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
class SplitTenderJournalIntegrationTest {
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

    private UUID bindQuote() {
        var sale=UUID.randomUUID();
        var at=Timestamp.from(NOW);
        jdbc.update("""
            INSERT INTO pos_sale_idempotency_keys
                (id,merchant_id,store_id,terminal_id,client_transaction_id,payload_sha256,created_by_user_id,state,created_at,updated_at)
            VALUES (?,?,?,?,?,?,?,'RESERVED',?,?)
            """,sale,scope.merchantId(),scope.storeId(),scope.terminalId(),UUID.randomUUID(),
                quote.sha256(),scope.actorId(),at,at);
        jdbc.update("""
            INSERT INTO pos_sale_quotes
                (id,merchant_id,store_id,terminal_id,actor_user_id,draft_id,draft_version,
                 issued_at,expires_at,document_sha256,canonical_document)
            VALUES (?,?,?,?,?,?,?,?,?,?,?)
            """,quote.quoteId(),scope.merchantId(),scope.storeId(),scope.terminalId(),scope.actorId(),
            draft.draftId(),draft.version(),at,Timestamp.from(quote.expiresAt()),quote.sha256(),quote.canonicalBytes());
        jdbc.update("""
            INSERT INTO pos_sale_quote_bindings
                (quote_id,merchant_id,store_id,terminal_id,actor_user_id,sale_key_id,document_sha256,bound_at)
            VALUES (?,?,?,?,?,?,?,?)
            """,quote.quoteId(),scope.merchantId(),scope.storeId(),scope.terminalId(),scope.actorId(),sale,quote.sha256(),at);
        return sale;
    }
    private SplitTenderJournal journal(Instant at) {
        return new SplitTenderJournal(named,manager,Clock.fixed(at,ZoneOffset.UTC));
    }
    private SplitTenderJournal.Command start(int version,UUID attempt,long amount) {
        return new SplitTenderJournal.Command(UUID.randomUUID(),version,attempt,
            SplitTenderJournal.Kind.START,com.fac.pos.sales.model.SplitTender.Method.CARD,amount,null);
    }
    private SplitTenderJournal.Command outcome(int version,UUID attempt,SplitTenderJournal.Kind kind,Long amount,UUID evidence) {
        return new SplitTenderJournal.Command(UUID.randomUUID(),version,attempt,kind,null,amount,evidence);
    }
    private SplitTenderJournal.Command cashStart(int version,UUID attempt,long amount) {
        return new SplitTenderJournal.Command(UUID.randomUUID(),version,attempt,
            SplitTenderJournal.Kind.START,com.fac.pos.sales.model.SplitTender.Method.CASH,amount,null);
    }

    @Test
    void cashConfirmationStoresGrossReceivedAndChangeExactlyOnceAfterCard() {
        UUID sale=bindQuote(), card=UUID.randomUUID(), cash=UUID.randomUUID();
        var j=journal(NOW);
        j.append(quote,sale,start(0,card,10000));
        j.append(quote,sale,outcome(1,card,SplitTenderJournal.Kind.CONFIRMED,10000L,UUID.randomUUID()));
        j.append(quote,sale,cashStart(2,cash,14000));
        var confirm=outcome(3,cash,SplitTenderJournal.Kind.CONFIRMED,14000L,UUID.randomUUID());
        var detail=new SplitTenderJournal.CashDetail(20000,6000);
        var recorded=j.appendCashConfirmation(quote,sale,confirm,detail);
        assertTrue(recorded.funding().fullyFunded());
        assertFalse(recorded.duplicate());
        assertEquals(24000L,recorded.funding().confirmedMinor());
        assertEquals(20000L,jdbc.queryForObject("SELECT received_minor FROM pos_sale_cash_confirmation_details WHERE sale_key_id=?",Long.class,sale));
        assertEquals(14000L,jdbc.queryForObject("SELECT applied_minor FROM pos_sale_cash_confirmation_details WHERE sale_key_id=?",Long.class,sale));
        assertEquals(6000L,jdbc.queryForObject("SELECT change_minor FROM pos_sale_cash_confirmation_details WHERE sale_key_id=?",Long.class,sale));
        assertFalse(j.seal(quote,sale,4).duplicate());
        assertTrue(journal(NOW.plusSeconds(300)).appendCashConfirmation(quote,sale,confirm,detail).duplicate());
        assertThrows(IllegalStateException.class,()->j.appendCashConfirmation(quote,sale,confirm,
            new SplitTenderJournal.CashDetail(21000,7000)));
        assertThrows(IllegalStateException.class,()->j.append(quote,sale,confirm));
        assertEquals(1,jdbc.queryForObject("SELECT count(*) FROM pos_sale_cash_confirmation_details WHERE sale_key_id=?",Integer.class,sale));
        assertThrows(DataIntegrityViolationException.class,()->jdbc.update(
            "DELETE FROM pos_sale_cash_confirmation_details WHERE sale_key_id=?",sale));
    }

    @Test
    void partialCashCannotReturnChangeAndRejectedConfirmationLeavesNoEvidence() {
        UUID sale=bindQuote(), cash=UUID.randomUUID();
        var j=journal(NOW);
        j.append(quote,sale,cashStart(0,cash,10000));
        var confirm=outcome(1,cash,SplitTenderJournal.Kind.CONFIRMED,10000L,UUID.randomUUID());
        assertThrows(IllegalStateException.class,()->j.appendCashConfirmation(quote,sale,confirm,
            new SplitTenderJournal.CashDetail(12000,2000)));
        assertThrows(IllegalStateException.class,()->j.appendCashConfirmation(quote,sale,confirm,
            new SplitTenderJournal.CashDetail(9999,0)));
        assertEquals(1,j.read(quote,sale).version());
        assertEquals(0,jdbc.queryForObject("SELECT count(*) FROM pos_sale_cash_confirmation_details WHERE sale_key_id=?",Integer.class,sale));
        assertEquals(14000L,j.appendCashConfirmation(quote,sale,confirm,
            new SplitTenderJournal.CashDetail(10000,0)).funding().remainingMinor());
        assertThrows(IllegalStateException.class,()->j.seal(quote,sale,2));
    }

    @Test
    void cardCannotClaimCashDetailAndSqlCannotBindItToCardConfirmation() {
        UUID sale=bindQuote(), card=UUID.randomUUID();
        var j=journal(NOW);
        j.append(quote,sale,start(0,card,24000));
        var confirm=outcome(1,card,SplitTenderJournal.Kind.CONFIRMED,24000L,UUID.randomUUID());
        assertThrows(IllegalStateException.class,()->j.appendCashConfirmation(quote,sale,confirm,
            new SplitTenderJournal.CashDetail(25000,1000)));
        assertEquals(1,j.read(quote,sale).version());
        j.append(quote,sale,confirm);
        assertThrows(DataIntegrityViolationException.class,()->jdbc.update("""
            INSERT INTO pos_sale_cash_confirmation_details
                (merchant_id,store_id,terminal_id,actor_user_id,sale_key_id,quote_id,attempt_id,
                 confirmation_version,confirmation_event_id,received_minor,applied_minor,change_minor)
            VALUES (?,?,?,?,?,?,?,2,?,25000,24000,1000)
            """,scope.merchantId(),scope.storeId(),scope.terminalId(),scope.actorId(),sale,
                quote.quoteId(),card,confirm.eventId()));
        assertThrows(IllegalStateException.class,()->j.appendCashConfirmation(quote,sale,confirm,
            new SplitTenderJournal.CashDetail(25000,1000)));
    }

    private DaySalesSnapshotReader.Report cashReport(UUID store) {
        var scopeForReport=new com.fac.pos.reporting.model.DaySalesSummary.Scope(scope.merchantId(),store);
        var day=new com.fac.pos.reporting.model.DaySalesSummary.Window(
            java.time.LocalDate.of(2026,11,24),java.time.ZoneId.of("Europe/Istanbul"));
        return new DaySalesSnapshotReader(named,manager,Clock.fixed(NOW,ZoneOffset.UTC)).readWithCash(scopeForReport,day);
    }

    private DaySalesReportService authorizedDayReport() {
        var auth=org.mockito.Mockito.mock(com.fac.pos.authorization.service.PosAuthorizationService.class);
        var authorized=new com.fac.pos.authorization.service.PosAuthorizationService.AuthorizedStore(
            scope.actorId(),scope.merchantId(),scope.storeId(),com.fac.pos.authorization.entity.MerchantRole.MANAGER);
        org.mockito.Mockito.when(auth.requireStorePermission("manager",scope.merchantId(),scope.storeId(),
            com.fac.pos.authorization.service.PosPermission.VIEW_REPORTS)).thenReturn(authorized);
        var clock=Clock.fixed(NOW,ZoneOffset.UTC);
        return new DaySalesReportService(auth,new DaySalesSnapshotReader(named,manager,clock),true,clock);
    }

    @Test
    void optionalCashSubtotalOverflowDoesNotInvalidateLegacySaleAndRefundReport() {
        UUID sale=bindQuote(),first=UUID.randomUUID(),second=UUID.randomUUID();
        var j=journal(NOW);
        j.append(quote,sale,cashStart(0,first,10000));
        j.appendCashConfirmation(quote,sale,
            outcome(1,first,SplitTenderJournal.Kind.CONFIRMED,10000L,UUID.randomUUID()),
            new SplitTenderJournal.CashDetail(10000,0));
        j.append(quote,sale,cashStart(2,second,14000));
        j.appendCashConfirmation(quote,sale,
            outcome(3,second,SplitTenderJournal.Kind.CONFIRMED,14000L,UUID.randomUUID()),
            new SplitTenderJournal.CashDetail(Long.MAX_VALUE,Long.MAX_VALUE-14000));
        // Each synthetic receipt is individually valid; their received sum
        // exceeds int64. The sale's confirmed applied amount still fits.
        assertEquals(24000L,j.read(quote,sale).funding().confirmedMinor());
        assertEquals(2,jdbc.queryForObject(
            "SELECT count(*) FROM pos_sale_cash_confirmation_details WHERE sale_key_id=?",Integer.class,sale));
        var reportScope=new com.fac.pos.reporting.model.DaySalesSummary.Scope(scope.merchantId(),scope.storeId());
        var day=new com.fac.pos.reporting.model.DaySalesSummary.Window(
            java.time.LocalDate.of(2026,11,24),java.time.ZoneId.of("Europe/Istanbul"));
        var reader=new DaySalesSnapshotReader(named,manager,Clock.fixed(NOW,ZoneOffset.UTC));
        assertThrows(ArithmeticException.class,()->reader.readWithCash(reportScope,day));
        var legacy=reader.read(reportScope,day);
        assertEquals(24000L,legacy.summary().byCurrency().get(quote.policy().currency()).pendingConfirmedMinor());
        assertEquals(legacy.summary(),legacy.refunds().original());
        assertTrue(legacy.cashFunding().isEmpty());
        assertEquals(2,jdbc.queryForObject(
            "SELECT count(*) FROM pos_sale_cash_confirmation_details WHERE sale_key_id=?",Integer.class,sale));
    }

    @Test
    void cashReportDoesNotInventReceivedOrChangeForHistoricalCash() {
        UUID sale=bindQuote(), first=UUID.randomUUID(), second=UUID.randomUUID();
        var j=journal(NOW);
        j.append(quote,sale,cashStart(0,first,10000));
        j.append(quote,sale,outcome(1,first,SplitTenderJournal.Kind.CONFIRMED,10000L,UUID.randomUUID()));
        j.append(quote,sale,cashStart(2,second,14000));
        j.appendCashConfirmation(quote,sale,outcome(3,second,SplitTenderJournal.Kind.CONFIRMED,14000L,UUID.randomUUID()),
            new SplitTenderJournal.CashDetail(20000,6000));
        var key=new DaySalesSnapshotReader.CashKey(quote.policy().currency(),DaySalesSnapshotReader.CashBucket.PENDING);
        var report=cashReport(scope.storeId());
        var total=report.cashFunding().get(key);
        assertEquals(new DaySalesSnapshotReader.CashTotals(1,1,14000,10000,20000,6000),total);
        assertFalse(total.detailComplete());
        assertEquals(24000L,total.confirmedAppliedMinor());
        assertEquals(24000L,report.summary().byCurrency().get(quote.policy().currency()).pendingConfirmedMinor());
        var pending=authorizedDayReport().report("manager",scope.merchantId(),scope.storeId(),"2026-11-24").currencies().getFirst();
        assertEquals(1,pending.pendingCount());
        assertEquals("24000",pending.pendingConfirmedMinor());
        assertEquals("0",pending.completedGrossMinor());
        assertTrue(cashReport(UUID.randomUUID()).cashFunding().isEmpty());
        assertThrows(UnsupportedOperationException.class,()->report.cashFunding().clear());

        // The same cohort changes classification only after the existing lifecycle completes.
        j.seal(quote,sale,4);
        var ls=new SaleLifecycleJournal.Scope(scope.merchantId(),scope.storeId(),scope.terminalId(),sale);
        var lifecycle=new SaleLifecycleJournal(named,manager,Clock.fixed(NOW,ZoneOffset.UTC));
        new TmsRecordingIntent(named,manager,Clock.fixed(NOW,ZoneOffset.UTC)).prepare(quote,sale,UUID.randomUUID());
        lifecycle.append(ls,new SaleLifecycleJournal.Command(UUID.randomUUID(),1,scope.actorId(),
            com.fac.pos.sales.model.SaleLifecycle.Event.VERIFIED_RECORDED,UUID.randomUUID()));
        new FiscalReceiptIntent(named,manager,Clock.fixed(NOW,ZoneOffset.UTC)).prepare(quote,sale,UUID.randomUUID(),2);
        lifecycle.append(ls,new SaleLifecycleJournal.Command(UUID.randomUUID(),3,scope.actorId(),
            com.fac.pos.sales.model.SaleLifecycle.Event.VERIFIED_RECEIPT_ISSUED,UUID.randomUUID()));
        new SaleSyncIntent(named,manager,Clock.fixed(NOW,ZoneOffset.UTC)).prepare(quote,sale,UUID.randomUUID(),4);
        lifecycle.append(ls,new SaleLifecycleJournal.Command(UUID.randomUUID(),5,scope.actorId(),
            com.fac.pos.sales.model.SaleLifecycle.Event.VERIFIED_SYNCED,UUID.randomUUID()));
        var complete=cashReport(scope.storeId());
        assertFalse(complete.cashFunding().containsKey(key));
        assertEquals(total,complete.cashFunding().get(new DaySalesSnapshotReader.CashKey(
            quote.policy().currency(),DaySalesSnapshotReader.CashBucket.COMPLETED)));
        assertEquals(24000L,complete.summary().byCurrency().get(quote.policy().currency()).completedCashMinor());
        var completed=authorizedDayReport().report("manager",scope.merchantId(),scope.storeId(),"2026-11-24").currencies().getFirst();
        assertEquals(1,completed.completedCount());
        assertEquals(0,completed.pendingCount());
        assertEquals("24000",completed.completedGrossMinor());
        assertEquals("24000",completed.completedCashMinor());
        assertEquals("0",completed.pendingConfirmedMinor());
    }

    @Test
    void cashReportKeepsConfirmedCashInReconciliationWhenCardIsUnknown() {
        UUID sale=bindQuote(), cash=UUID.randomUUID(), card=UUID.randomUUID();
        var j=journal(NOW);
        j.append(quote,sale,cashStart(0,cash,10000));
        j.appendCashConfirmation(quote,sale,outcome(1,cash,SplitTenderJournal.Kind.CONFIRMED,10000L,UUID.randomUUID()),
            new SplitTenderJournal.CashDetail(10000,0));
        j.append(quote,sale,start(2,card,14000));
        j.append(quote,sale,outcome(3,card,SplitTenderJournal.Kind.UNKNOWN,null,null));
        var report=cashReport(scope.storeId());
        var key=new DaySalesSnapshotReader.CashKey(quote.policy().currency(),DaySalesSnapshotReader.CashBucket.RECONCILIATION);
        var totals=report.cashFunding().get(key);
        assertEquals(new DaySalesSnapshotReader.CashTotals(1,0,10000,0,10000,0),totals);
        assertTrue(totals.detailComplete());
        assertEquals(1,report.cashFunding().size());
        assertEquals(10000L,report.summary().byCurrency().get(quote.policy().currency()).reconciliationConfirmedMinor());
        var reconciliation=authorizedDayReport().report("manager",scope.merchantId(),scope.storeId(),"2026-11-24").currencies().getFirst();
        assertEquals(1,reconciliation.reconciliationCount());
        assertEquals("10000",reconciliation.reconciliationConfirmedMinor());
        assertEquals("14000",reconciliation.unresolvedRequestedMinor());
        assertEquals("0",reconciliation.completedGrossMinor());
    }

    @Test
    void historicalPrematureCashChangeBlocksFurtherTenderCommandsAndFundingSeal() {
        UUID sale=bindQuote(),cash=UUID.randomUUID(),card=UUID.randomUUID();
        var j=journal(NOW);
        j.append(quote,sale,cashStart(0,cash,10000));
        var confirmed=outcome(1,cash,SplitTenderJournal.Kind.CONFIRMED,10000L,UUID.randomUUID());
        j.append(quote,sale,confirmed);
        // Synthetic historic row: V61 checks event identity and arithmetic,
        // while the application must enforce no change before full funding.
        jdbc.update("""
            INSERT INTO pos_sale_cash_confirmation_details
                (merchant_id,store_id,terminal_id,actor_user_id,sale_key_id,quote_id,attempt_id,
                 confirmation_version,confirmation_event_id,received_minor,applied_minor,change_minor)
            VALUES (?,?,?,?,?,?,?,2,?,12000,10000,2000)
            """,scope.merchantId(),scope.storeId(),scope.terminalId(),scope.actorId(),sale,
            quote.quoteId(),cash,confirmed.eventId());
        assertEquals(14000L,j.read(quote,sale).funding().remainingMinor());
        assertThrows(IllegalStateException.class,()->j.append(quote,sale,start(2,card,14000)));
        assertThrows(IllegalStateException.class,()->j.appendCashConfirmation(quote,sale,confirmed,
            new SplitTenderJournal.CashDetail(12000,2000)));
        assertEquals(2,j.read(quote,sale).version());

        // Model an already-existing fully funded historical tender sequence,
        // not a new authorized payment. Both synthetic rows bypass the Java
        // admission path solely to exercise the independent seal guard.
        jdbc.update("""
            INSERT INTO pos_sale_tender_events
                (merchant_id,store_id,terminal_id,actor_user_id,sale_key_id,quote_id,
                 event_version,event_id,attempt_id,kind,method,amount_minor,evidence_id,recorded_at)
            VALUES (?,?,?,?,?,?,3,?,?,'START','CARD',14000,NULL,?)
            """,scope.merchantId(),scope.storeId(),scope.terminalId(),scope.actorId(),sale,
            quote.quoteId(),UUID.randomUUID(),card,Timestamp.from(NOW));
        jdbc.update("""
            INSERT INTO pos_sale_tender_events
                (merchant_id,store_id,terminal_id,actor_user_id,sale_key_id,quote_id,
                 event_version,event_id,attempt_id,kind,method,amount_minor,evidence_id,recorded_at)
            VALUES (?,?,?,?,?,?,4,?,?,'CONFIRMED',NULL,14000,?,?)
            """,scope.merchantId(),scope.storeId(),scope.terminalId(),scope.actorId(),sale,
            quote.quoteId(),UUID.randomUUID(),card,UUID.randomUUID(),Timestamp.from(NOW));
        assertTrue(j.read(quote,sale).funding().fullyFunded());
        assertThrows(IllegalStateException.class,()->j.seal(quote,sale,4));
        assertEquals(4,j.read(quote,sale).version());
        assertEquals(0,jdbc.queryForObject(
            "SELECT count(*) FROM pos_sale_funding_seals WHERE sale_key_id=?",Integer.class,sale));
        assertEquals(1,jdbc.queryForObject(
            "SELECT count(*) FROM pos_sale_cash_confirmation_details WHERE sale_key_id=?",Integer.class,sale));
    }

    @Test
    void replayUnknownRecoveryAndFunding() {
        UUID sale=bindQuote(), attempt=UUID.randomUUID();
        var j=journal(NOW);
        var begin=start(0,attempt,24000);
        assertEquals(1,j.append(quote,sale,begin).version());
        var unknown=outcome(1,attempt,SplitTenderJournal.Kind.UNKNOWN,null,null);
        assertTrue(j.append(quote,sale,unknown).funding().reconciliationRequired());
        assertTrue(journal(NOW.plusSeconds(300)).append(quote,sale,unknown).duplicate());
        assertThrows(IllegalStateException.class,()->j.append(quote,sale,start(2,UUID.randomUUID(),1)));
        assertTrue(journal(NOW.plusSeconds(300)).append(quote,sale,
            outcome(2,attempt,SplitTenderJournal.Kind.CONFIRMED,24000L,UUID.randomUUID())).funding().fullyFunded());
        assertEquals(24000,j.read(quote,sale).funding().confirmedMinor());
        assertThrows(IllegalStateException.class,()->j.seal(quote,sale,3));
        assertEquals(1,jdbc.queryForObject("""
            SELECT count(*) FROM pos_sale_reconciliation_cases c JOIN pos_sale_sync_outbox o
                ON o.reconciliation_case_id=c.id WHERE c.sale_key_id=? AND c.reason_code='PAYMENT_UNCERTAIN'
            """,Integer.class,sale));
        assertThrows(DataIntegrityViolationException.class,()->jdbc.update(
            "DELETE FROM pos_sale_tender_events WHERE sale_key_id=?",sale));
        var single=new SaleLifecycleJournal(named,manager,Clock.fixed(NOW,ZoneOffset.UTC));
        assertThrows(IllegalStateException.class,()->single.append(
            new SaleLifecycleJournal.Scope(scope.merchantId(),scope.storeId(),scope.terminalId(),sale),
            new SaleLifecycleJournal.Command(UUID.randomUUID(),0,scope.actorId(),
                com.fac.pos.sales.model.SaleLifecycle.Event.START_PAYMENT,null)));
    }

    @Test
    void rejectsUnboundSaleAndExpiredNewAttempt() {
        assertThrows(IllegalStateException.class,()->journal(NOW).read(quote,UUID.randomUUID()));
        UUID sale=bindQuote();
        assertThrows(IllegalStateException.class,()->journal(quote.expiresAt()).append(quote,sale,start(0,UUID.randomUUID(),1)));
        assertEquals(0,journal(NOW).read(quote,sale).version());
    }

    @Test
    void onlyExactFundingCanSealAndEnterDownstreamLifecycle() {
        var sale=bindQuote();
        var j=journal(NOW);
        var ls=new SaleLifecycleJournal.Scope(scope.merchantId(),scope.storeId(),scope.terminalId(),sale);
        var lifecycle=new SaleLifecycleJournal(named,manager,Clock.fixed(NOW,ZoneOffset.UTC));
        var startRecording=new SaleLifecycleJournal.Command(UUID.randomUUID(),0,scope.actorId(),
            com.fac.pos.sales.model.SaleLifecycle.Event.START_RECORDING,null);
        assertThrows(IllegalStateException.class,()->lifecycle.append(ls,startRecording));
        var a=UUID.randomUUID();
        j.append(quote,sale,start(0,a,10000));
        j.append(quote,sale,outcome(1,a,SplitTenderJournal.Kind.CONFIRMED,10000L,UUID.randomUUID()));
        assertThrows(IllegalStateException.class,()->j.seal(quote,sale,2));
        var b=UUID.randomUUID();
        j.append(quote,sale,start(2,b,14000));
        var finalEvent=outcome(3,b,SplitTenderJournal.Kind.CONFIRMED,14000L,UUID.randomUUID());
        j.append(quote,sale,finalEvent);
        assertThrows(IllegalStateException.class,()->j.seal(quote,sale,3));
        assertFalse(j.seal(quote,sale,4).duplicate());
        assertEquals(com.fac.pos.sales.model.SaleLifecycle.Phase.AWAITING_RECORDING,lifecycle.read(ls).state().phase());
        assertThrows(IllegalStateException.class,()->lifecycle.append(ls,
            new SaleLifecycleJournal.Command(UUID.randomUUID(),0,scope.actorId(),
                com.fac.pos.sales.model.SaleLifecycle.Event.START_PAYMENT,null)));
        assertThrows(IllegalStateException.class,()->lifecycle.append(ls,startRecording));
        var tms=new TmsRecordingIntent(named,manager,Clock.fixed(NOW,ZoneOffset.UTC));
        var prepared=tms.prepare(quote,sale,startRecording.eventId());
        assertFalse(prepared.duplicate());
        assertEquals(com.fac.pos.sales.model.SaleLifecycle.Phase.RECORDING_IN_PROGRESS,prepared.phase());
        assertTrue(tms.prepare(quote,sale,startRecording.eventId()).duplicate());
        assertThrows(IllegalStateException.class,()->tms.prepare(quote,sale,UUID.randomUUID()));
        assertTrue(lifecycle.append(ls,startRecording).duplicate());
        assertEquals(1,jdbc.queryForObject("SELECT count(*) FROM pos_tms_recording_intents WHERE sale_key_id=?",
            Integer.class,sale));
        assertThrows(DataIntegrityViolationException.class,()->jdbc.update(
            "DELETE FROM pos_tms_recording_intents WHERE sale_key_id=?",sale));
        var unknown=UUID.randomUUID();
        assertEquals(com.fac.pos.sales.model.SaleLifecycle.Phase.RECONCILIATION_REQUIRED,
            tms.markUnknown(ls,scope.actorId(),unknown,1).state().phase());
        assertTrue(tms.markUnknown(ls,scope.actorId(),unknown,1).duplicate());
        assertEquals(1,jdbc.queryForObject("""
            SELECT count(*) FROM pos_sale_reconciliation_cases c JOIN pos_sale_sync_outbox o
                ON o.reconciliation_case_id=c.id WHERE c.sale_key_id=? AND c.reason_code='TMS_UNCERTAIN'
            """,Integer.class,sale));
        assertTrue(tms.prepare(quote,sale,startRecording.eventId()).duplicate());
        assertTrue(journal(NOW.plusSeconds(300)).seal(quote,sale,4).duplicate());
        assertTrue(j.append(quote,sale,finalEvent).duplicate());
        assertThrows(IllegalStateException.class,()->j.append(quote,sale,start(4,UUID.randomUUID(),1)));
        assertThrows(DataIntegrityViolationException.class,()->jdbc.update(
            "DELETE FROM pos_sale_funding_seals WHERE sale_key_id=?",sale));
    }

    @Test
    void fiscalReceiptRequiresRecordedSaleAndOneDurableIntent() {
        var sale=bindQuote();
        var j=journal(NOW);
        var attempt=UUID.randomUUID();
        j.append(quote,sale,start(0,attempt,24000));
        j.append(quote,sale,outcome(1,attempt,SplitTenderJournal.Kind.CONFIRMED,24000L,UUID.randomUUID()));
        j.seal(quote,sale,2);
        var ls=new SaleLifecycleJournal.Scope(scope.merchantId(),scope.storeId(),scope.terminalId(),sale);
        var lifecycle=new SaleLifecycleJournal(named,manager,Clock.fixed(NOW,ZoneOffset.UTC));
        var tms=new TmsRecordingIntent(named,manager,Clock.fixed(NOW,ZoneOffset.UTC));
        var receipt=new FiscalReceiptIntent(named,manager,Clock.fixed(NOW,ZoneOffset.UTC));
        var event=UUID.randomUUID();
        assertThrows(IllegalStateException.class,()->receipt.prepare(quote,sale,event,2));
        tms.prepare(quote,sale,UUID.randomUUID());
        assertThrows(IllegalStateException.class,()->receipt.prepare(quote,sale,event,2));
        lifecycle.append(ls,new SaleLifecycleJournal.Command(UUID.randomUUID(),1,scope.actorId(),
            com.fac.pos.sales.model.SaleLifecycle.Event.VERIFIED_RECORDED,UUID.randomUUID()));
        assertThrows(IllegalStateException.class,()->lifecycle.append(ls,
            new SaleLifecycleJournal.Command(event,2,scope.actorId(),
                com.fac.pos.sales.model.SaleLifecycle.Event.START_RECEIPT,null)));
        assertFalse(receipt.prepare(quote,sale,event,2).duplicate());
        assertTrue(receipt.prepare(quote,sale,event,2).duplicate());
        assertThrows(IllegalStateException.class,()->receipt.prepare(quote,sale,UUID.randomUUID(),2));
        assertThrows(IllegalStateException.class,()->receipt.prepare(quote,sale,event,3));
        assertThrows(DataIntegrityViolationException.class,()->jdbc.update(
            "DELETE FROM pos_fiscal_receipt_intents WHERE sale_key_id=?",sale));
        var unknown=UUID.randomUUID();
        assertEquals(com.fac.pos.sales.model.SaleLifecycle.Phase.RECONCILIATION_REQUIRED,
            receipt.markUnknown(ls,scope.actorId(),unknown,3).state().phase());
        assertTrue(receipt.markUnknown(ls,scope.actorId(),unknown,3).duplicate());
        assertTrue(receipt.prepare(quote,sale,event,2).duplicate());
        assertEquals(1,jdbc.queryForObject("""
            SELECT count(*) FROM pos_sale_reconciliation_cases c JOIN pos_sale_sync_outbox o
                ON o.reconciliation_case_id=c.id WHERE c.sale_key_id=? AND c.reason_code='RECEIPT_UNCERTAIN'
            """,Integer.class,sale));
    }

    @Test
    void syncRequiresReceiptAndSingleIntentBeforeCompletion() {
        var sale=bindQuote();
        var j=journal(NOW);
        var attempt=UUID.randomUUID();
        j.append(quote,sale,start(0,attempt,24000));
        j.append(quote,sale,outcome(1,attempt,SplitTenderJournal.Kind.CONFIRMED,24000L,UUID.randomUUID()));
        j.seal(quote,sale,2);
        var ls=new SaleLifecycleJournal.Scope(scope.merchantId(),scope.storeId(),scope.terminalId(),sale);
        var lifecycle=new SaleLifecycleJournal(named,manager,Clock.fixed(NOW,ZoneOffset.UTC));
        var tms=new TmsRecordingIntent(named,manager,Clock.fixed(NOW,ZoneOffset.UTC));
        var receipt=new FiscalReceiptIntent(named,manager,Clock.fixed(NOW,ZoneOffset.UTC));
        var sync=new SaleSyncIntent(named,manager,Clock.fixed(NOW,ZoneOffset.UTC));
        var event=UUID.randomUUID();
        assertThrows(IllegalStateException.class,()->sync.prepare(quote,sale,event,4));
        tms.prepare(quote,sale,UUID.randomUUID());
        lifecycle.append(ls,new SaleLifecycleJournal.Command(UUID.randomUUID(),1,scope.actorId(),
            com.fac.pos.sales.model.SaleLifecycle.Event.VERIFIED_RECORDED,UUID.randomUUID()));
        receipt.prepare(quote,sale,UUID.randomUUID(),2);
        assertThrows(IllegalStateException.class,()->sync.prepare(quote,sale,event,4));
        lifecycle.append(ls,new SaleLifecycleJournal.Command(UUID.randomUUID(),3,scope.actorId(),
            com.fac.pos.sales.model.SaleLifecycle.Event.VERIFIED_RECEIPT_ISSUED,UUID.randomUUID()));
        assertThrows(IllegalStateException.class,()->lifecycle.append(ls,
            new SaleLifecycleJournal.Command(event,4,scope.actorId(),
                com.fac.pos.sales.model.SaleLifecycle.Event.START_SYNC,null)));
        assertFalse(sync.prepare(quote,sale,event,4).duplicate());
        assertTrue(sync.prepare(quote,sale,event,4).duplicate());
        assertThrows(IllegalStateException.class,()->sync.prepare(quote,sale,UUID.randomUUID(),4));
        assertThrows(IllegalStateException.class,()->sync.prepare(quote,sale,event,5));
        assertEquals(com.fac.pos.sales.model.SaleLifecycle.Phase.SYNC_IN_PROGRESS,lifecycle.read(ls).state().phase());
        assertThrows(DataIntegrityViolationException.class,()->jdbc.update(
            "DELETE FROM pos_sale_sync_intents WHERE sale_key_id=?",sale));
        var complete=new SaleLifecycleJournal.Command(UUID.randomUUID(),5,scope.actorId(),
            com.fac.pos.sales.model.SaleLifecycle.Event.VERIFIED_SYNCED,UUID.randomUUID());
        assertEquals(com.fac.pos.sales.model.SaleLifecycle.Phase.COMPLETE,lifecycle.append(ls,complete).state().phase());
        assertTrue(lifecycle.append(ls,complete).duplicate());
        assertTrue(sync.prepare(quote,sale,event,4).duplicate());
        assertEquals(com.fac.pos.sales.model.SaleLifecycle.Phase.COMPLETE,
            sync.prepare(quote,sale,event,4).phase());
    }

    @Test
    void unknownSyncCreatesReconciliationWithoutAnotherIntent() {
        var sale=bindQuote();
        var j=journal(NOW);
        var attempt=UUID.randomUUID();
        j.append(quote,sale,start(0,attempt,24000));
        j.append(quote,sale,outcome(1,attempt,SplitTenderJournal.Kind.CONFIRMED,24000L,UUID.randomUUID()));
        j.seal(quote,sale,2);
        var ls=new SaleLifecycleJournal.Scope(scope.merchantId(),scope.storeId(),scope.terminalId(),sale);
        var lifecycle=new SaleLifecycleJournal(named,manager,Clock.fixed(NOW,ZoneOffset.UTC));
        new TmsRecordingIntent(named,manager,Clock.fixed(NOW,ZoneOffset.UTC)).prepare(quote,sale,UUID.randomUUID());
        lifecycle.append(ls,new SaleLifecycleJournal.Command(UUID.randomUUID(),1,scope.actorId(),
            com.fac.pos.sales.model.SaleLifecycle.Event.VERIFIED_RECORDED,UUID.randomUUID()));
        new FiscalReceiptIntent(named,manager,Clock.fixed(NOW,ZoneOffset.UTC)).prepare(quote,sale,UUID.randomUUID(),2);
        lifecycle.append(ls,new SaleLifecycleJournal.Command(UUID.randomUUID(),3,scope.actorId(),
            com.fac.pos.sales.model.SaleLifecycle.Event.VERIFIED_RECEIPT_ISSUED,UUID.randomUUID()));
        var sync=new SaleSyncIntent(named,manager,Clock.fixed(NOW,ZoneOffset.UTC));
        var event=UUID.randomUUID();
        sync.prepare(quote,sale,event,4);
        var unknown=UUID.randomUUID();
        assertEquals(com.fac.pos.sales.model.SaleLifecycle.Phase.RECONCILIATION_REQUIRED,
            sync.markUnknown(ls,scope.actorId(),unknown,5).state().phase());
        assertTrue(sync.markUnknown(ls,scope.actorId(),unknown,5).duplicate());
        assertTrue(sync.prepare(quote,sale,event,4).duplicate());
        assertThrows(IllegalStateException.class,()->sync.prepare(quote,sale,UUID.randomUUID(),4));
        assertEquals(1,jdbc.queryForObject("""
            SELECT count(*) FROM pos_sale_reconciliation_cases c JOIN pos_sale_sync_outbox o
                ON o.reconciliation_case_id=c.id WHERE c.sale_key_id=? AND c.reason_code='SYNC_UNCERTAIN'
            """,Integer.class,sale));
    }

    @Test
    void reportReconstructsStoredQuoteAndSeparatesPendingAndUnbound() {
        UUID sale=bindQuote();
        var attempt=UUID.randomUUID();
        journal(NOW).append(quote,sale,start(0,attempt,10000));
        journal(NOW).append(quote,sale,outcome(1,attempt,SplitTenderJournal.Kind.CONFIRMED,10000L,UUID.randomUUID()));
        var at=Timestamp.from(NOW);
        jdbc.update("""
            INSERT INTO pos_sale_idempotency_keys
                (id,merchant_id,store_id,terminal_id,client_transaction_id,payload_sha256,created_by_user_id,state,created_at,updated_at)
            VALUES (?,?,?,?,?,?,?,'RESERVED',?,?)
            """,UUID.randomUUID(),scope.merchantId(),scope.storeId(),scope.terminalId(),UUID.randomUUID(),
            "a".repeat(64),scope.actorId(),at,at);
        var reportScope=new com.fac.pos.reporting.model.DaySalesSummary.Scope(scope.merchantId(),scope.storeId());
        var window=new com.fac.pos.reporting.model.DaySalesSummary.Window(
            java.time.LocalDate.of(2026,11,24),java.time.ZoneId.of("Europe/Istanbul"));
        var reader=new DaySalesSnapshotReader(named,manager,Clock.fixed(NOW,ZoneOffset.UTC));
        var report=reader.read(reportScope,window);
        assertEquals(1L,report.unboundReservationCount());
        var totals=report.summary().byCurrency().get(quote.policy().currency());
        assertEquals(1L,totals.pendingCount());
        assertEquals(10000L,totals.pendingConfirmedMinor());
        assertEquals(0L,totals.completedGrossMinor());
        var other=reader.read(new com.fac.pos.reporting.model.DaySalesSummary.Scope(
            scope.merchantId(),UUID.randomUUID()),window);
        assertTrue(other.summary().byCurrency().isEmpty());
        assertEquals(0L,other.unboundReservationCount());
    }

    private UUID completedSaleForRefund(UUID attempt) {
        var sale=bindQuote();
        var j=journal(NOW);
        j.append(quote,sale,start(0,attempt,24000));
        j.append(quote,sale,outcome(1,attempt,SplitTenderJournal.Kind.CONFIRMED,24000L,UUID.randomUUID()));
        j.seal(quote,sale,2);
        var ls=new SaleLifecycleJournal.Scope(scope.merchantId(),scope.storeId(),scope.terminalId(),sale);
        var lifecycle=new SaleLifecycleJournal(named,manager,Clock.fixed(NOW,ZoneOffset.UTC));
        new TmsRecordingIntent(named,manager,Clock.fixed(NOW,ZoneOffset.UTC)).prepare(quote,sale,UUID.randomUUID());
        lifecycle.append(ls,new SaleLifecycleJournal.Command(UUID.randomUUID(),1,scope.actorId(),
            com.fac.pos.sales.model.SaleLifecycle.Event.VERIFIED_RECORDED,UUID.randomUUID()));
        new FiscalReceiptIntent(named,manager,Clock.fixed(NOW,ZoneOffset.UTC)).prepare(quote,sale,UUID.randomUUID(),2);
        lifecycle.append(ls,new SaleLifecycleJournal.Command(UUID.randomUUID(),3,scope.actorId(),
            com.fac.pos.sales.model.SaleLifecycle.Event.VERIFIED_RECEIPT_ISSUED,UUID.randomUUID()));
        new SaleSyncIntent(named,manager,Clock.fixed(NOW,ZoneOffset.UTC)).prepare(quote,sale,UUID.randomUUID(),4);
        lifecycle.append(ls,new SaleLifecycleJournal.Command(UUID.randomUUID(),5,scope.actorId(),
            com.fac.pos.sales.model.SaleLifecycle.Event.VERIFIED_SYNCED,UUID.randomUUID()));
        return sale;
    }

    @Test
    void refundJournalReplayAndUnknownReviewAreDurableAndSeparate() {
        var attempt=UUID.randomUUID();
        var sale=completedSaleForRefund(attempt);
        var r=new RefundJournal(named,manager,Clock.fixed(NOW.plusSeconds(300),ZoneOffset.UTC));
        var refund=UUID.randomUUID();
        var begin=new RefundJournal.Command(UUID.randomUUID(),0,scope.actorId(),refund,attempt,
            RefundJournal.Kind.START,10000L,null);
        assertEquals(14000,r.append(quote,sale,begin).ledger().unallocatedMinor());
        assertTrue(r.append(quote,sale,begin).duplicate());
        var uncertain=new RefundJournal.Command(UUID.randomUUID(),1,scope.actorId(),refund,attempt,
            RefundJournal.Kind.UNKNOWN,null,null);
        assertTrue(r.append(quote,sale,uncertain).reviewRequired());
        var restarted=new RefundJournal(named,manager,Clock.fixed(NOW.plusSeconds(600),ZoneOffset.UTC));
        assertTrue(restarted.read(quote,sale).reviewRequired());
        assertTrue(restarted.append(quote,sale,uncertain).duplicate());
        var confirmed=new RefundJournal.Command(UUID.randomUUID(),2,scope.actorId(),refund,attempt,
            RefundJournal.Kind.CONFIRMED,10000L,UUID.randomUUID());
        assertEquals(10000,restarted.append(quote,sale,confirmed).ledger().confirmedRefundMinor());
        assertTrue(restarted.read(quote,sale).reviewRequired());
        assertThrows(IllegalStateException.class,()->r.append(quote,sale,
            new RefundJournal.Command(UUID.randomUUID(),3,scope.actorId(),UUID.randomUUID(),attempt,
                RefundJournal.Kind.START,1L,null)));
        assertEquals(1,jdbc.queryForObject("SELECT count(*) FROM pos_refund_review_intents WHERE sale_key_id=?",
            Integer.class,sale));
        assertEquals(0,jdbc.queryForObject("SELECT count(*) FROM pos_sale_reconciliation_cases WHERE sale_key_id=?",
            Integer.class,sale));
        assertThrows(DataIntegrityViolationException.class,()->jdbc.update(
            "DELETE FROM pos_refund_events WHERE sale_key_id=?",sale));
        assertThrows(DataIntegrityViolationException.class,()->jdbc.update(
            "DELETE FROM pos_refund_review_intents WHERE sale_key_id=?",sale));
    }

    @Test
    void itemRefundSharesMonetaryJournalAndReplaysExactAllocation() {
        var tenderId=UUID.randomUUID();
        var sale=completedSaleForRefund(tenderId);
        var r=new RefundJournal(named,manager,Clock.fixed(NOW,ZoneOffset.UTC));
        var refund=UUID.randomUUID();
        var event=UUID.randomUUID();
        var selection=new com.fac.pos.refund.model.ItemRefundLedger.Selection(0,1);
        var start=new RefundJournal.ItemStart(event,0,scope.actorId(),refund,tenderId,List.of(selection));
        var first=r.startItems(quote,sale,start);
        assertEquals(12000,first.ledger().unallocatedMinor());
        assertEquals(1,first.itemLedger().remainingQuantity(0));
        assertTrue(r.startItems(quote,sale,start).duplicate());
        assertThrows(IllegalStateException.class,()->r.startItems(quote,sale,
            new RefundJournal.ItemStart(event,0,scope.actorId(),refund,tenderId,
                List.of(new com.fac.pos.refund.model.ItemRefundLedger.Selection(0,2)))));
        assertThrows(IllegalStateException.class,()->r.append(quote,sale,
            new RefundJournal.Command(event,0,scope.actorId(),refund,tenderId,RefundJournal.Kind.START,12000L,null)));
        var confirmed=r.append(quote,sale,new RefundJournal.Command(UUID.randomUUID(),1,scope.actorId(),refund,tenderId,
            RefundJournal.Kind.CONFIRMED,12000L,UUID.randomUUID()));
        assertEquals(new Amounts(10000,2000,12000),confirmed.itemLedger().confirmedAmounts());
        var restart=new RefundJournal(named,manager,Clock.fixed(NOW.plusSeconds(300),ZoneOffset.UTC));
        assertEquals(confirmed.itemLedger().confirmedAmounts(),restart.read(quote,sale).itemLedger().confirmedAmounts());
        assertThrows(IllegalStateException.class,()->restart.append(quote,sale,
            new RefundJournal.Command(UUID.randomUUID(),2,scope.actorId(),UUID.randomUUID(),tenderId,RefundJournal.Kind.START,1L,null)));
        assertThrows(IllegalStateException.class,()->restart.startItems(quote,sale,
            new RefundJournal.ItemStart(UUID.randomUUID(),2,scope.actorId(),UUID.randomUUID(),tenderId,
                List.of(new com.fac.pos.refund.model.ItemRefundLedger.Selection(0,2)))));
        var second=restart.startItems(quote,sale,new RefundJournal.ItemStart(UUID.randomUUID(),2,scope.actorId(),
            UUID.randomUUID(),tenderId,List.of(selection)));
        assertEquals(0,second.itemLedger().remainingQuantity(0));
        assertEquals(2,jdbc.queryForObject("SELECT count(*) FROM pos_refund_item_allocations WHERE sale_key_id=?",
            Integer.class,sale));
        assertThrows(DataIntegrityViolationException.class,()->jdbc.update(
            "DELETE FROM pos_refund_item_allocations WHERE sale_key_id=?",sale));
    }

    @Test
    void reportProjectsConfirmedAndUncertainRefundsFromSameSnapshot() {
        var tenderId=UUID.randomUUID();
        var sale=completedSaleForRefund(tenderId);
        var r=new RefundJournal(named,manager,Clock.fixed(NOW.plusSeconds(300),ZoneOffset.UTC));
        var refund=UUID.randomUUID();
        r.append(quote,sale,new RefundJournal.Command(UUID.randomUUID(),0,scope.actorId(),refund,tenderId,
            RefundJournal.Kind.START,10000L,null));
        r.append(quote,sale,new RefundJournal.Command(UUID.randomUUID(),1,scope.actorId(),refund,tenderId,
            RefundJournal.Kind.CONFIRMED,10000L,UUID.randomUUID()));
        var second=UUID.randomUUID();
        r.append(quote,sale,new RefundJournal.Command(UUID.randomUUID(),2,scope.actorId(),second,tenderId,
            RefundJournal.Kind.START,1000L,null));
        r.append(quote,sale,new RefundJournal.Command(UUID.randomUUID(),3,scope.actorId(),second,tenderId,
            RefundJournal.Kind.UNKNOWN,null,null));
        var reportScope=new com.fac.pos.reporting.model.DaySalesSummary.Scope(scope.merchantId(),scope.storeId());
        var window=new com.fac.pos.reporting.model.DaySalesSummary.Window(
            java.time.LocalDate.of(2026,11,24),java.time.ZoneId.of("Europe/Istanbul"));
        var report=new DaySalesSnapshotReader(named,manager,Clock.fixed(NOW,ZoneOffset.UTC)).read(reportScope,window);
        var unit=quote.policy().currency();
        assertEquals(24000,report.summary().byCurrency().get(unit).completedGrossMinor());
        var totals=report.refunds().byCurrency().get(unit);
        assertEquals(10000,totals.confirmedRefundMinor());
        assertEquals(10000,totals.refundedCardMinor());
        assertEquals(14000,totals.retainedCompletedMinor());
        assertEquals(1000,totals.unresolvedRefundRequestedMinor());
        assertEquals(1,totals.refundReviewSaleCount());
        assertEquals(0,totals.excludedConfirmedRefundMinor());
    }

    @Test
    void refundFollowupRequiresConfirmedItemRefundAndIsExactlyReplayable() {
        var tenderId=UUID.randomUUID();
        var sale=completedSaleForRefund(tenderId);
        var r=new RefundJournal(named,manager,Clock.fixed(NOW,ZoneOffset.UTC));
        var f=new RefundFollowupIntent(named,manager,Clock.fixed(NOW,ZoneOffset.UTC));
        var refund=UUID.randomUUID();
        var intent=UUID.randomUUID();
        var selection=new com.fac.pos.refund.model.ItemRefundLedger.Selection(0,1);
        assertThrows(IllegalStateException.class,()->f.prepare(quote,sale,refund,intent,scope.actorId()));
        r.startItems(quote,sale,new RefundJournal.ItemStart(UUID.randomUUID(),0,scope.actorId(),refund,tenderId,List.of(selection)));
        assertThrows(IllegalStateException.class,()->f.prepare(quote,sale,refund,intent,scope.actorId()));
        r.append(quote,sale,new RefundJournal.Command(UUID.randomUUID(),1,scope.actorId(),refund,tenderId,
            RefundJournal.Kind.CONFIRMED,12000L,UUID.randomUUID()));
        var prepared=f.prepare(quote,sale,refund,intent,scope.actorId());
        assertFalse(prepared.duplicate());
        assertEquals(new Amounts(10000,2000,12000),prepared.correction());
        assertEquals(1,prepared.inspections().getFirst().quantity());
        var restarted=new RefundFollowupIntent(named,manager,Clock.fixed(NOW.plusSeconds(300),ZoneOffset.UTC));
        assertTrue(restarted.prepare(quote,sale,refund,intent,scope.actorId()).duplicate());
        assertThrows(IllegalStateException.class,()->f.prepare(quote,sale,refund,UUID.randomUUID(),scope.actorId()));
        assertThrows(IllegalStateException.class,()->f.prepare(quote,sale,refund,intent,UUID.randomUUID()));
        assertEquals(1,jdbc.queryForObject("SELECT count(*) FROM pos_refund_followup_intents WHERE sale_key_id=?",
            Integer.class,sale));
        assertEquals(1,jdbc.queryForObject("SELECT count(*) FROM pos_refund_stock_inspection_intents WHERE sale_key_id=?",
            Integer.class,sale));
        assertThrows(DataIntegrityViolationException.class,()->jdbc.update(
            "DELETE FROM pos_refund_stock_inspection_intents WHERE sale_key_id=?",sale));
        assertThrows(DataIntegrityViolationException.class,()->jdbc.update(
            "UPDATE pos_refund_followup_intents SET tax_minor=0 WHERE sale_key_id=?",sale));
        assertEquals(2,r.read(quote,sale).version());
    }

    @Test
    void monetaryHistoryCannotBeReinterpretedAsItemHistory() {
        var tenderId=UUID.randomUUID();
        var sale=completedSaleForRefund(tenderId);
        var r=new RefundJournal(named,manager,Clock.fixed(NOW,ZoneOffset.UTC));
        var refund=UUID.randomUUID();
        r.append(quote,sale,new RefundJournal.Command(UUID.randomUUID(),0,scope.actorId(),refund,tenderId,
            RefundJournal.Kind.START,100L,null));
        r.append(quote,sale,new RefundJournal.Command(UUID.randomUUID(),1,scope.actorId(),refund,tenderId,
            RefundJournal.Kind.CONFIRMED,100L,UUID.randomUUID()));
        assertThrows(IllegalStateException.class,()->r.startItems(quote,sale,
            new RefundJournal.ItemStart(UUID.randomUUID(),2,scope.actorId(),UUID.randomUUID(),tenderId,
                List.of(new com.fac.pos.refund.model.ItemRefundLedger.Selection(0,1)))));
        assertNull(r.read(quote,sale).itemLedger());
    }

    @Test
    void concurrentRefundStartsSerializeOnOriginalSale() throws Exception {
        var attempt=UUID.randomUUID();
        var sale=completedSaleForRefund(attempt);
        var r=new RefundJournal(named,manager,Clock.fixed(NOW,ZoneOffset.UTC));
        var ready=new CountDownLatch(2);
        var go=new CountDownLatch(1);
        Callable<Boolean> task=()->{
            ready.countDown();
            if(!go.await(10,TimeUnit.SECONDS))throw new IllegalStateException("start timeout");
            try {
                r.append(quote,sale,new RefundJournal.Command(UUID.randomUUID(),0,scope.actorId(),
                    UUID.randomUUID(),attempt,RefundJournal.Kind.START,20000L,null));
                return true;
            } catch(IllegalStateException expected){return false;}
        };
        try(var pool=Executors.newFixedThreadPool(2)){
            var a=pool.submit(task);var b=pool.submit(task);
            assertTrue(ready.await(10,TimeUnit.SECONDS));go.countDown();
            assertNotEquals(a.get(20,TimeUnit.SECONDS),b.get(20,TimeUnit.SECONDS));
        }
        assertEquals(1,r.read(quote,sale).version());
        assertEquals(4000,r.read(quote,sale).ledger().unallocatedMinor());
    }

    @Test
    void saleRecoveryMetadataIsScopedAndNeverTreatsAbsenceAsNoCharge() {
        var sale=bindQuote();
        UUID client=jdbc.queryForObject("SELECT client_transaction_id FROM pos_sale_idempotency_keys WHERE id=?",UUID.class,sale);
        var auth=org.mockito.Mockito.mock(com.fac.pos.authorization.service.PosAuthorizationService.class);
        var authorized=new com.fac.pos.authorization.service.PosAuthorizationService.AuthorizedStore(
            scope.actorId(),scope.merchantId(),scope.storeId(),com.fac.pos.authorization.entity.MerchantRole.MANAGER);
        org.mockito.Mockito.when(auth.requireStorePermission("manager",scope.merchantId(),scope.storeId(),
            com.fac.pos.authorization.service.PosPermission.VIEW_REPORTS)).thenReturn(authorized);
        var service=new SaleRecoveryStatusService(auth,named,true);
        var result=service.status("manager",scope.merchantId(),scope.storeId(),scope.terminalId(),client);
        assertEquals(client,result.clientTransactionId());
        assertTrue(result.quoteBound());
        assertFalse(result.tenderJournalPresent());
        assertFalse(result.lifecycleJournalPresent());
        assertFalse(result.localCancellationRecorded());
        assertFalse(result.openReconciliation());
        var missing=assertThrows(org.springframework.web.server.ResponseStatusException.class,
            ()->service.status("manager",scope.merchantId(),scope.storeId(),UUID.randomUUID(),client));
        assertEquals(404,missing.getStatusCode().value());
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
            ()->new SaleRecoveryStatusService(auth,named,false).status("manager",scope.merchantId(),scope.storeId(),scope.terminalId(),client));
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
            ()->service.status("other",scope.merchantId(),scope.storeId(),scope.terminalId(),client));
    }

    @Test
    void recoveryHandoffFindsOnlyExactOpenCaseAndNeverResolvesIt() {
        var sale=bindQuote();
        UUID client=jdbc.queryForObject("SELECT client_transaction_id FROM pos_sale_idempotency_keys WHERE id=?",UUID.class,sale);
        var auth=org.mockito.Mockito.mock(com.fac.pos.authorization.service.PosAuthorizationService.class);
        var authorized=new com.fac.pos.authorization.service.PosAuthorizationService.AuthorizedStore(
            scope.actorId(),scope.merchantId(),scope.storeId(),com.fac.pos.authorization.entity.MerchantRole.MANAGER);
        org.mockito.Mockito.when(auth.requireStorePermission("manager",scope.merchantId(),scope.storeId(),
            com.fac.pos.authorization.service.PosPermission.VIEW_REPORTS)).thenReturn(authorized);
        var service=new SaleRecoveryStatusService(auth,named,true);
        var missing=assertThrows(org.springframework.web.server.ResponseStatusException.class,
            ()->service.reconciliation("manager",scope.merchantId(),scope.storeId(),scope.terminalId(),client));
        assertEquals(404,missing.getStatusCode().value());
        var attempt=UUID.randomUUID();
        var journal=journal(NOW);
        journal.append(quote,sale,start(0,attempt,24000));
        journal.append(quote,sale,outcome(1,attempt,SplitTenderJournal.Kind.UNKNOWN,null,null));
        var result=service.reconciliation("manager",scope.merchantId(),scope.storeId(),scope.terminalId(),client);
        assertEquals(client,result.clientTransactionId());
        assertEquals("PAYMENT_UNCERTAIN",result.reason().name());
        assertEquals("OPEN",result.status().name());
        assertEquals(jdbc.queryForObject("SELECT id FROM pos_sale_reconciliation_cases WHERE sale_key_id=?",UUID.class,sale),result.caseId());
        assertEquals(result,service.reconciliation("manager",scope.merchantId(),scope.storeId(),scope.terminalId(),client));
        assertThrows(org.springframework.web.server.ResponseStatusException.class,
            ()->service.reconciliation("manager",scope.merchantId(),scope.storeId(),UUID.randomUUID(),client));
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
            ()->service.reconciliation("other",scope.merchantId(),scope.storeId(),scope.terminalId(),client));
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
            ()->new SaleRecoveryStatusService(auth,named,false).reconciliation("manager",scope.merchantId(),scope.storeId(),scope.terminalId(),client));
        assertEquals(1,jdbc.queryForObject("SELECT count(*) FROM pos_sale_reconciliation_cases WHERE sale_key_id=? AND status='OPEN'",Integer.class,sale));
    }

    @Test
    void financialReviewListsOnlyOtherPendingUnexpiredRequests() {
        var sale=bindQuote();
        var owner=UUID.randomUUID();
        var now=jdbc.queryForObject("SELECT statement_timestamp()",Timestamp.class).toInstant();
        var at=Timestamp.from(now);
        jdbc.update("INSERT INTO pos_users (id,identity_id,display_name,active,created_at,updated_at) VALUES (?,?,?,true,?,?)",
            owner,"owner-"+owner,"Owner",at,at);
        var auth=org.mockito.Mockito.mock(com.fac.pos.authorization.service.PosAuthorizationService.class);
        var managerScope=new com.fac.pos.authorization.service.PosAuthorizationService.AuthorizedStore(
            scope.actorId(),scope.merchantId(),scope.storeId(),com.fac.pos.authorization.entity.MerchantRole.MANAGER);
        var ownerScope=new com.fac.pos.authorization.service.PosAuthorizationService.AuthorizedStore(
            owner,scope.merchantId(),scope.storeId(),com.fac.pos.authorization.entity.MerchantRole.OWNER);
        for(var a:List.of(managerScope,ownerScope)) {
            var identity=a.userId().equals(owner)?"owner-"+owner:"quote-"+scope.actorId();
            org.mockito.Mockito.when(auth.requireStorePermission(identity,scope.merchantId(),scope.storeId(),
                com.fac.pos.authorization.service.PosPermission.REFUND)).thenReturn(a);
            org.mockito.Mockito.when(auth.requireActiveTerminalForSale(identity,scope.merchantId(),scope.storeId(),
                scope.terminalId())).thenReturn(a);
        }
        var gate=new FinancialActionApproval(named,manager,auth,Clock.fixed(now.minusSeconds(1),ZoneOffset.UTC));
        var action=new FinancialActionApproval.Cancel(UUID.randomUUID(),0);
        var request=UUID.randomUUID();
        gate.request("quote-"+scope.actorId(),quote,sale,request,action);
        gate.request("owner-"+owner,quote,sale,UUID.randomUUID(),new FinancialActionApproval.Cancel(UUID.randomUUID(),0));
        var expiredRequest=UUID.randomUUID();
        new FinancialActionApproval(named,manager,auth,Clock.fixed(now.minusSeconds(600),ZoneOffset.UTC))
            .request("quote-"+scope.actorId(),quote,sale,expiredRequest,new FinancialActionApproval.Cancel(UUID.randomUUID(),0));
        var review=new FinancialActionReviewService(auth,named,true);
        assertEquals(FinancialActionReviewService.DecisionState.EXPIRED,
            review.decisionStatus("owner-"+owner,scope.merchantId(),scope.storeId(),expiredRequest).state());
        var result=review.list("owner-"+owner,scope.merchantId(),scope.storeId(),0,20);
        assertEquals(1,result.entries().size());
        assertEquals(request,result.entries().getFirst().requestId());
        assertEquals("0",result.entries().getFirst().requestedAmountMinor());
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
            ()->review.list("quote-"+scope.actorId(),scope.merchantId(),scope.storeId(),0,20));
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
            ()->new FinancialActionReviewService(auth,named,false).list("owner-"+owner,scope.merchantId(),scope.storeId(),0,20));
        assertEquals(FinancialActionReviewService.DecisionState.PENDING,
            review.decisionStatus("owner-"+owner,scope.merchantId(),scope.storeId(),request).state());
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
            ()->new FinancialActionReviewService(auth,named,false).decisionStatus("owner-"+owner,scope.merchantId(),scope.storeId(),request));
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
            ()->review.decisionStatus("quote-"+scope.actorId(),scope.merchantId(),scope.storeId(),request));
        assertThrows(org.springframework.web.server.ResponseStatusException.class,
            ()->review.decisionStatus("owner-"+owner,scope.merchantId(),scope.storeId(),UUID.randomUUID()));
        var detail=review.detail("owner-"+owner,scope.merchantId(),scope.storeId(),request);
        assertEquals(request,detail.preview().requestId());
        assertTrue(detail.lines().isEmpty());
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
            ()->review.reject("owner-"+owner,scope.merchantId(),scope.storeId(),request));
        // Manually created service is not proxied: wrap it in the same transaction as production.
        var decisions=new FinancialActionReviewService(auth,named,true,true);
        var tx=new org.springframework.transaction.support.TransactionTemplate(manager);
        assertFalse(tx.execute(status->decisions.reject("owner-"+owner,scope.merchantId(),scope.storeId(),request)).duplicate());
        assertTrue(tx.execute(status->decisions.reject("owner-"+owner,scope.merchantId(),scope.storeId(),request)).duplicate());
        // Revocation after initial admission cannot leak a successful historical decision.
        org.mockito.Mockito.when(auth.requireStorePermission("owner-"+owner,scope.merchantId(),scope.storeId(),
            com.fac.pos.authorization.service.PosPermission.REFUND)).thenReturn(ownerScope)
            .thenThrow(new org.springframework.security.access.AccessDeniedException("revoked during replay"));
        assertThrows(org.springframework.security.access.AccessDeniedException.class, () ->
            tx.execute(status->decisions.reject("owner-"+owner,scope.merchantId(),scope.storeId(),request)));
        org.mockito.Mockito.doReturn(ownerScope).when(auth).requireStorePermission("owner-"+owner,
            scope.merchantId(),scope.storeId(),com.fac.pos.authorization.service.PosPermission.REFUND);
        assertEquals(1,jdbc.queryForObject("SELECT count(*) FROM pos_financial_action_rejections WHERE request_id=?",
            Integer.class,request));

        assertThrows(IllegalStateException.class,()->gate.approve("owner-"+owner,quote,sale,request,action));
        assertTrue(review.list("owner-"+owner,scope.merchantId(),scope.storeId(),0,20).entries().isEmpty());
        var first=review.history("owner-"+owner,scope.merchantId(),scope.storeId(),0,1);
        assertTrue(first.hasNext());
        assertEquals(request,first.entries().getFirst().requestId());
        assertEquals(FinancialActionReviewService.DecisionState.REJECTED,first.entries().getFirst().state());
        var second=review.history("owner-"+owner,scope.merchantId(),scope.storeId(),1,1);
        assertFalse(second.hasNext());
        assertEquals(expiredRequest,second.entries().getFirst().requestId());
        assertEquals(FinancialActionReviewService.DecisionState.EXPIRED,second.entries().getFirst().state());
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
            ()->review.history("quote-"+scope.actorId(),scope.merchantId(),scope.storeId(),0,20));
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
            ()->new FinancialActionReviewService(auth,named,false).history("owner-"+owner,scope.merchantId(),scope.storeId(),0,20));
        assertThrows(org.springframework.web.server.ResponseStatusException.class,
            ()->review.history("owner-"+owner,scope.merchantId(),scope.storeId(),0,51));
        var decision=review.decisionStatus("owner-"+owner,scope.merchantId(),scope.storeId(),request);
        assertEquals(FinancialActionReviewService.DecisionState.REJECTED,decision.state());
        assertEquals(request,decision.requestId());
        assertEquals(scope.merchantId(),decision.merchantId());
        assertEquals(scope.storeId(),decision.storeId());
        assertEquals(1,jdbc.queryForObject("SELECT count(*) FROM pos_audit_events WHERE approval_reference=? AND action='FINANCIAL_ACTION_REJECTED'",
            Integer.class,request.toString()));
        assertEquals(0,jdbc.queryForObject("SELECT count(*) FROM pos_local_sale_cancellations WHERE sale_key_id=?",Integer.class,sale));
        assertThrows(DataIntegrityViolationException.class,()->jdbc.update(
            "DELETE FROM pos_financial_action_rejections WHERE request_id=?",request));
        assertThrows(DataIntegrityViolationException.class,()->jdbc.update(
            "DELETE FROM pos_financial_action_review_details WHERE request_id=?",request));
    }

    @Test
    void financialApprovalRequiresDistinctOwnerAndCommitsAuditWithCancellation() {
        var sale=bindQuote();
        var owner=UUID.randomUUID();
        var at=Timestamp.from(NOW);
        jdbc.update("INSERT INTO pos_users (id,identity_id,display_name,active,created_at,updated_at) VALUES (?,?,?,true,?,?)",
            owner,"owner-"+owner,"Owner",at,at);
        var auth=org.mockito.Mockito.mock(com.fac.pos.authorization.service.PosAuthorizationService.class);
        var requesterIdentity="quote-"+scope.actorId();
        var ownerIdentity="owner-"+owner;
        var managerScope=new com.fac.pos.authorization.service.PosAuthorizationService.AuthorizedStore(
            scope.actorId(),scope.merchantId(),scope.storeId(),com.fac.pos.authorization.entity.MerchantRole.MANAGER);
        var ownerScope=new com.fac.pos.authorization.service.PosAuthorizationService.AuthorizedStore(
            owner,scope.merchantId(),scope.storeId(),com.fac.pos.authorization.entity.MerchantRole.OWNER);
        for(var a:List.of(managerScope,ownerScope)) {
            var identity=a.userId().equals(owner)?ownerIdentity:requesterIdentity;
            org.mockito.Mockito.when(auth.requireStorePermission(identity,scope.merchantId(),scope.storeId(),
                com.fac.pos.authorization.service.PosPermission.REFUND)).thenReturn(a);
            org.mockito.Mockito.when(auth.requireActiveTerminalForSale(identity,scope.merchantId(),scope.storeId(),
                scope.terminalId())).thenReturn(a);
        }
        var gate=new FinancialActionApproval(named,manager,auth,Clock.fixed(NOW,ZoneOffset.UTC));
        var request=UUID.randomUUID();
        var action=new FinancialActionApproval.Cancel(UUID.randomUUID(),0);
        assertFalse(gate.request(requesterIdentity,quote,sale,request,action).duplicate());
        assertTrue(gate.request(requesterIdentity,quote,sale,request,action).duplicate());
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
            ()->gate.approve(requesterIdentity,quote,sale,request,action));
        assertThrows(IllegalStateException.class,()->gate.approve(ownerIdentity,quote,sale,request,
            new FinancialActionApproval.Cancel(UUID.randomUUID(),0)));
        var expired=new FinancialActionApproval(named,manager,auth,Clock.fixed(NOW.plusSeconds(300),ZoneOffset.UTC));
        assertThrows(IllegalStateException.class,()->expired.approve(ownerIdentity,quote,sale,request,action));
        assertEquals(0,jdbc.queryForObject("SELECT count(*) FROM pos_local_sale_cancellations WHERE sale_key_id=?",
            Integer.class,sale));
        assertFalse(gate.approve(ownerIdentity,quote,sale,request,action).duplicate());
        assertTrue(expired.approve(ownerIdentity,quote,sale,request,action).duplicate());
        assertEquals(1,jdbc.queryForObject("SELECT count(*) FROM pos_local_sale_cancellations WHERE sale_key_id=?",
            Integer.class,sale));
        assertEquals(2,jdbc.queryForObject("SELECT count(*) FROM pos_audit_events WHERE subject_id=? AND approval_reference=?",
            Integer.class,sale,request.toString()));
        assertThrows(DataIntegrityViolationException.class,()->jdbc.update(
            "DELETE FROM pos_financial_action_approvals WHERE request_id=?",request));
    }

    @Test
    void localCancellationBlocksNewTenderAndIsExactlyReplayable() {
        var sale=bindQuote();
        var cancellation=UUID.randomUUID();
        var local=new LocalSaleCancellation(named,manager,Clock.fixed(NOW,ZoneOffset.UTC));
        assertFalse(local.cancel(quote,sale,cancellation,scope.actorId(),0).duplicate());
        assertTrue(local.cancel(quote,sale,cancellation,scope.actorId(),0).duplicate());
        assertThrows(IllegalStateException.class,()->local.cancel(quote,sale,UUID.randomUUID(),scope.actorId(),0));
        assertThrows(IllegalStateException.class,()->journal(NOW).append(quote,sale,start(0,UUID.randomUUID(),12000)));
        assertThrows(IllegalStateException.class,()->journal(NOW).seal(quote,sale,1));
        assertEquals(0,journal(NOW).read(quote,sale).version());
        assertThrows(DataIntegrityViolationException.class,()->jdbc.update(
            "DELETE FROM pos_local_sale_cancellations WHERE sale_key_id=?",sale));
    }

    @Test
    void localCancellationRejectsFundedAndOutstandingSales() {
        var sale=bindQuote();
        var tender=UUID.randomUUID();
        var local=new LocalSaleCancellation(named,manager,Clock.fixed(NOW,ZoneOffset.UTC));
        journal(NOW).append(quote,sale,start(0,tender,24000));
        assertThrows(IllegalStateException.class,()->local.cancel(quote,sale,UUID.randomUUID(),scope.actorId(),1));
        journal(NOW).append(quote,sale,outcome(1,tender,SplitTenderJournal.Kind.CONFIRMED,24000L,UUID.randomUUID()));
        assertThrows(IllegalStateException.class,()->local.cancel(quote,sale,UUID.randomUUID(),scope.actorId(),2));
        assertEquals(0,jdbc.queryForObject("SELECT count(*) FROM pos_local_sale_cancellations WHERE sale_key_id=?",
            Integer.class,sale));
    }

    @Test
    void concurrentStartsOnlyOneWins() throws Exception {
        UUID sale=bindQuote();
        var ready=new CountDownLatch(2);
        var go=new CountDownLatch(1);
        Callable<Boolean> task=()->{
            ready.countDown();
            if(!go.await(10,TimeUnit.SECONDS))throw new IllegalStateException("start timeout");
            try { journal(NOW).append(quote,sale,start(0,UUID.randomUUID(),12000));return true; }
            catch(IllegalStateException expected){return false;}
        };
        try(var pool=Executors.newFixedThreadPool(2)){
            var a=pool.submit(task);var b=pool.submit(task);
            assertTrue(ready.await(10,TimeUnit.SECONDS));go.countDown();
            assertNotEquals(a.get(20,TimeUnit.SECONDS),b.get(20,TimeUnit.SECONDS));
        }
        assertEquals(1,journal(NOW).read(quote,sale).version());
    }
}
