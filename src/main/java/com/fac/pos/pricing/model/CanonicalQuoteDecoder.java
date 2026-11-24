package com.fac.pos.pricing.model;

import static com.fac.pos.pricing.model.CanonicalSaleQuote.*;
import static com.fac.pos.pricing.model.QuoteAmountCalculator.*;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.ArrayList;
import java.util.UUID;

/** Internal V1 archive decoding; content integrity, NOT authentication. */
public final class CanonicalQuoteDecoder {
    private CanonicalQuoteDecoder() {}

    public static CanonicalSaleQuote decode(byte[] document, String expectedSha256) {
        if (document == null || document.length == 0 || document.length > 262144
                || expectedSha256 == null || !expectedSha256.matches("[0-9a-f]{64}")) throw invalid();
        byte[] bytes = document.clone();
        try (var in = new DataInputStream(new ByteArrayInputStream(bytes))) {
            if (!"FAC-POS-CANONICAL-QUOTE-V1".equals(text(in, 64))) throw invalid();
            UUID quoteId = uuid(in);
            var scope = new Scope(uuid(in),uuid(in),uuid(in),uuid(in));
            var draft = new DraftRef(uuid(in),in.readInt());
            var issued = instant(in);
            var expires = instant(in);
            var policy = new Policy(new CurrencyUnit(text(in,3),in.readInt()),
                TaxTreatment.valueOf(text(in,16)),TaxRounding.valueOf(text(in,16)));
            int count = in.readInt();
            if (count < 1 || count > 500) throw invalid();
            var lines = new ArrayList<PricedLine>(count);
            for (int i=0;i<count;i++) {
                lines.add(new PricedLine(text(in,64),text(in,128),in.readLong(),
                    in.readInt(),in.readInt(),uuid(in),instant(in)));
                skipAmounts(in);
            }
            skipAmounts(in);
            if (in.read()!=-1) throw invalid();
            var quote=assemble(quoteId,scope,draft,issued,expires,policy,lines);
            // Recompute every amount, and reject any noncanonical representation,
            // including malformed UTF-8, altered totals and trailing data.
            if (!quote.sha256().equals(expectedSha256)
                    || !MessageDigest.isEqual(quote.canonicalBytes(),bytes)) throw invalid();
            return quote;
        } catch (IOException | RuntimeException malformed) {
            throw invalid();
        }
    }

    private static String text(DataInputStream in,int max) throws IOException {
        int length=in.readInt();
        if(length<1 || length>max) throw invalid();
        byte[] bytes=in.readNBytes(length);
        if(bytes.length!=length) throw invalid();
        return new String(bytes,StandardCharsets.UTF_8);
    }
    private static UUID uuid(DataInputStream in) throws IOException {
        return new UUID(in.readLong(),in.readLong());
    }
    private static Instant instant(DataInputStream in) throws IOException {
        long seconds=in.readLong();
        int nano=in.readInt();
        if(nano<0 || nano>=1_000_000_000) throw invalid();
        return Instant.ofEpochSecond(seconds,nano);
    }
    private static void skipAmounts(DataInputStream in) throws IOException {
        in.readLong();in.readLong();in.readLong();
    }
    private static IllegalArgumentException invalid() {
        return new IllegalArgumentException("Invalid canonical quote archive");
    }
}
