package com.fac.pos.sales.model;

import static com.fac.pos.sales.model.SplitTender.Method.*;
import static com.fac.pos.sales.model.SplitTender.Outcome.*;
import static org.junit.jupiter.api.Assertions.*;
import com.fac.pos.pricing.model.QuoteAmountCalculator.CurrencyUnit;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SplitTenderTest {
    private final CurrencyUnit tryUnit = new CurrencyUnit("TRY", 2);

    @Test
    void cashThenCardRequiresExactFundingAndNeverOvercharges() {
        var cash = UUID.randomUUID();
        var card = UUID.randomUUID();
        var initial = SplitTender.open(tryUnit, 10000);
        var started = initial.start(cash, CASH, tryUnit, 3000);
        assertEquals(10000, started.remainingMinor());
        assertFalse(started.fullyFunded());
        var partial = started.verify(cash, CONFIRMED, tryUnit, 3000, UUID.randomUUID());
        assertEquals(7000, partial.remainingMinor());
        assertThrows(IllegalStateException.class, () -> partial.start(card, CARD, tryUnit, 7001));
        var full = partial.start(card, CARD, tryUnit, 7000)
            .verify(card, CONFIRMED, tryUnit, 7000, UUID.randomUUID());
        assertTrue(full.fullyFunded());
        assertEquals(10000, full.confirmedMinor());
        assertThrows(IllegalStateException.class, () -> full.start(UUID.randomUUID(), CASH, tryUnit, 1));
        assertTrue(initial.attempts().isEmpty());
        assertThrows(UnsupportedOperationException.class, () -> full.attempts().clear());
    }

    @Test
    void unknownBlocksEveryOtherTenderUntilIndependentOutcome() {
        var id = UUID.randomUUID();
        var active = SplitTender.open(tryUnit, 500).start(id, CARD, tryUnit, 500);
        assertThrows(IllegalStateException.class, () -> active.start(UUID.randomUUID(), CASH, tryUnit, 1));
        var unknown = active.uncertain(id);
        assertTrue(unknown.reconciliationRequired());
        assertFalse(unknown.fullyFunded());
        assertThrows(IllegalStateException.class, () -> unknown.start(UUID.randomUUID(), CASH, tryUnit, 500));
        assertThrows(IllegalStateException.class, () -> unknown.verify(id, CONFIRMED, tryUnit, 499, UUID.randomUUID()));
        assertThrows(IllegalStateException.class, () -> unknown.verify(id, DECLINED, tryUnit, 1, UUID.randomUUID()));
        var resolved = unknown.verify(id, CONFIRMED, tryUnit, 500, UUID.randomUUID());
        assertTrue(resolved.fullyFunded());
        assertFalse(resolved.reconciliationRequired());
    }

    @Test
    void verifiedZeroDeclineAllowsDistinctAttemptButNoIdOrEvidenceReuse() {
        var id = UUID.randomUUID();
        var evidence = UUID.randomUUID();
        var declined = SplitTender.open(tryUnit, 1000).start(id, CARD, tryUnit, 1000)
            .verify(id, DECLINED, tryUnit, 0, evidence);
        assertEquals(1000, declined.remainingMinor());
        assertThrows(IllegalStateException.class, () -> declined.start(id, CARD, tryUnit, 1000));
        var next = UUID.randomUUID();
        var started = declined.start(next, CASH, tryUnit, 1000);
        assertThrows(IllegalStateException.class, () -> started.verify(next, CONFIRMED, tryUnit, 1000, evidence));
        assertThrows(IllegalStateException.class, () -> started.verify(next, CONFIRMED, new CurrencyUnit("USD",2), 1000, UUID.randomUUID()));
        assertThrows(IllegalStateException.class, () -> started.verify(next, CONFIRMED, tryUnit, 1000, null));
        assertTrue(started.verify(next, CONFIRMED, tryUnit, 1000, UUID.randomUUID()).fullyFunded());
    }

    @Test
    void rejectsNonpositiveAmountsAndBoundsAttempts() {
        assertThrows(IllegalArgumentException.class, () -> SplitTender.open(tryUnit, 0));
        var model = SplitTender.open(tryUnit, Long.MAX_VALUE);
        assertThrows(IllegalStateException.class, () -> model.start(UUID.randomUUID(), CASH, tryUnit, 0));
        var state = model;
        for (int i=0;i<20;i++) {
            var id=UUID.randomUUID();
            state=state.start(id,CARD,tryUnit,1).verify(id,DECLINED,tryUnit,0,UUID.randomUUID());
        }
        var capped=state;
        assertThrows(IllegalStateException.class, () -> capped.start(UUID.randomUUID(), CARD, tryUnit, 1));
        assertEquals(Long.MAX_VALUE,capped.remainingMinor());
    }
}
