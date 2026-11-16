package com.fac.pos.system;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Operator migration job must fail closed before invoking the Flyway binary. */
class ProductionMigrationScriptTest {
    @TempDir Path temp;

    @Test
    void refusesMissingMigrationCredentialsBeforeInvokingFlyway() throws Exception {
        Result result = execute(Map.of(
            "FLYWAY_URL", "jdbc:postgresql://localhost:5432/test",
            "FLYWAY_USER", "migration"
        ));
        assertNotEquals(0, result.exitCode());
        assertFalse(result.output().contains("Migration executed"));
    }

    @Test
    void refusesMissingExpectedDatabaseTarget() throws Exception {
        Result result = execute(Map.of(
            "FLYWAY_URL", "jdbc:postgresql://localhost:5432/test",
            "FLYWAY_USER", "migration",
            "FLYWAY_PASSWORD", "test-only-secret",
            "DB_APP_USER", "runtime"
        ));
        assertNotEquals(0, result.exitCode());
        assertFalse(result.output().contains("Migration executed"));
    }

    @Test
    void refusesRuntimeAccountReusedAsMigrator() throws Exception {
        Result result = execute(Map.of(
            "FLYWAY_URL", "jdbc:postgresql://localhost:5432/test",
            "FLYWAY_USER", "runtime",
            "FLYWAY_PASSWORD", "test-only-secret",
            "DB_APP_USER", "runtime"
        ));
        assertNotEquals(0, result.exitCode());
        assertFalse(result.output().contains("Migration executed"));
    }

    @Test
    void refusesWrongDatabaseTargetEvenWithValidDistinctCredentials() throws Exception {
        Result result = execute(Map.of(
            "FLYWAY_URL", "jdbc:postgresql://localhost:5432/other",
            "DB_URL", "jdbc:postgresql://localhost:5432/app",
            "FLYWAY_USER", "migration",
            "FLYWAY_PASSWORD", "test-only-secret",
            "DB_APP_USER", "runtime"
        ));
        assertNotEquals(0, result.exitCode());
        assertFalse(result.output().contains("Migration executed"));
    }

    @Test
    void approvedMigrationInvocationDoesNotPassCredentialsAsArguments() throws Exception {
        Result result = execute(Map.of(
            "FLYWAY_URL", "jdbc:postgresql://localhost:5432/test",
            "DB_URL", "jdbc:postgresql://localhost:5432/test",
            "FLYWAY_USER", "migration",
            "FLYWAY_PASSWORD", "test-only-secret",
            "DB_APP_USER", "runtime"
        ));
        assertEquals(0, result.exitCode(), result.output());
        assertTrue(result.output().contains("-locations=filesystem:"));
        assertTrue(result.output().contains("src/main/resources/db/migration"));
        assertTrue(result.output().contains("migrate"));
        assertFalse(result.output().contains("test-only-secret"));
        assertFalse(result.output().contains("Migration credentials"));
    }

    private Result execute(Map<String, String> overrides) throws Exception {
        Path fakeFlyway = temp.resolve("flyway");
        Files.writeString(fakeFlyway, "#!/bin/sh\necho Migration executed \"$@\"\n",
            StandardCharsets.UTF_8);
        assertTrue(fakeFlyway.toFile().setExecutable(true));

        ProcessBuilder builder = new ProcessBuilder("bash",
            "scripts/run-production-flyway.sh");
        var env = builder.environment();
        env.keySet().removeIf(key -> key.startsWith("FLYWAY_")
            || key.equals("DB_APP_USER") || key.equals("DB_URL"));
        env.put("PATH", temp.toAbsolutePath() + ":" + env.getOrDefault("PATH", ""));
        env.putAll(overrides);
        builder.redirectErrorStream(true);
        Process process = builder.start();
        boolean finished = process.waitFor(8, TimeUnit.SECONDS);
        if (!finished) {
            process.destroyForcibly();
            fail("Migration script must exit promptly");
        }
        return new Result(process.exitValue(),
            new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8));
    }

    private record Result(int exitCode, String output) {}
}
