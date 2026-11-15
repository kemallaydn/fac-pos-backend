package com.fac.pos.integration.pms.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class JdkPmsJsonTransportTest {
    private final JdkPmsJsonTransport transport = new JdkPmsJsonTransport(
        JsonMapper.builder().build());

    @Test
    void parsesJsonBodyWithoutContactingAnyProvider() throws IOException {
        var response = transport.readBoundedJson(new ByteArrayInputStream(
            "{\"responseHeader\":{\"errorCode\":\"SUCCESSFUL\"}}".getBytes(StandardCharsets.UTF_8)));
        assertEquals("SUCCESSFUL",
            ((java.util.Map<?, ?>) response.get("responseHeader")).get("errorCode"));
    }

    @Test
    void rejectsOversizePayloadAndMalformedJson() {
        assertThrows(IOException.class, () -> transport.readBoundedJson(
            new ByteArrayInputStream(new byte[262_145])));
        assertThrows(IOException.class, () -> transport.readBoundedJson(
            new ByteArrayInputStream("{invalid".getBytes(StandardCharsets.UTF_8))));
    }

    @Test
    void rejectsNonObjectBody() throws IOException {
        assertNull(transport.readBoundedJson(
            new ByteArrayInputStream("[]".getBytes(StandardCharsets.UTF_8))));
    }
}
