package com.fac.pos.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.Test;

class SystemControllerTest {
    @Test
    void respondsToPing() {
        assertEquals("UP", new SystemController().ping().get("status"));
    }
}
