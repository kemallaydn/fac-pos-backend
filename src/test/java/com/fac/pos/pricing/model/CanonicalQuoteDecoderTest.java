package com.fac.pos.pricing.model;

import static com.fac.pos.pricing.model.CanonicalSaleQuote.*;
import static com.fac.pos.pricing.model.QuoteAmountCalculator.*;
import static org.junit.jupiter.api.Assertions.*;
import java.time.Instant;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CanonicalQuoteDecoderTest {
    private final Instant at=Instant.parse("2026-11-24T10:00:00.123456Z");
    private final CanonicalSaleQuote quote=assemble(UUID.randomUUID(),
        new Scope(UUID.randomUUID(),UUID.randomUUID(),UUID.randomUUID(),UUID.randomUUID()),
        new DraftRef(UUID.randomUUID(),3),at,at.plusSeconds(60),
        new Policy(new CurrencyUnit("TRY",2),TaxTreatment.INCLUDED,TaxRounding.HALF_UP),
        List.of(new PricedLine("001","STOCK-A",12000,2,2000,UUID.randomUUID(),at.plusSeconds(90))));

    @Test void exactRoundTripReconstructsAllFields() {
        var read=CanonicalQuoteDecoder.decode(quote.canonicalBytes(),quote.sha256());
        assertEquals(quote.scope(),read.scope());
        assertEquals(quote.draft(),read.draft());
        assertEquals(quote.lines(),read.lines());
        assertEquals(quote.calculated(),read.calculated());
        assertArrayEquals(quote.canonicalBytes(),read.canonicalBytes());
    }

    @Test void rejectsCorruptionEvenWithRecomputedDigest() throws Exception {
        byte[] altered=quote.canonicalBytes();
        altered[altered.length-1]^=1;
        String digest=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(altered));
        assertThrows(IllegalArgumentException.class,()->CanonicalQuoteDecoder.decode(altered,digest));
        var extra=Arrays.copyOf(quote.canonicalBytes(),quote.canonicalBytes().length+1);
        assertThrows(IllegalArgumentException.class,()->CanonicalQuoteDecoder.decode(extra,quote.sha256()));
        var shortBytes=Arrays.copyOf(quote.canonicalBytes(),quote.canonicalBytes().length-1);
        assertThrows(IllegalArgumentException.class,()->CanonicalQuoteDecoder.decode(shortBytes,quote.sha256()));
        byte[] length=quote.canonicalBytes();
        length[0]=127;
        assertThrows(IllegalArgumentException.class,()->CanonicalQuoteDecoder.decode(length,quote.sha256()));
        assertThrows(IllegalArgumentException.class,()->CanonicalQuoteDecoder.decode(quote.canonicalBytes(),"0".repeat(64)));
        assertThrows(IllegalArgumentException.class,()->CanonicalQuoteDecoder.decode(new byte[262145],quote.sha256()));
    }
}
