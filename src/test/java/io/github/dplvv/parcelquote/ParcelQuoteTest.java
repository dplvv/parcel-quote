package io.github.dplvv.parcelquote;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ParcelQuoteTest {
    private record Result(int status, String stdout, String stderr) {}

    // Run a separate JVM to check the actual exit status and both output streams.
    private Result run(String... args) throws Exception {
        String program = File.separatorChar == '\\' ? "java.exe" : "java";
        Path java = Path.of(System.getProperty("java.home"), "bin", program);
        Path classes = Path.of(ParcelQuote.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        ProcessBuilder command = new ProcessBuilder(java.toString(), "-cp", classes.toString(),
                ParcelQuote.class.getName());
        command.command().addAll(List.of(args));
        Process child = command.start();
        try {
            assertTrue(child.waitFor(10, TimeUnit.SECONDS), "CLI timed out");
            return new Result(child.exitValue(),
                    new String(child.getInputStream().readAllBytes(), UTF_8),
                    new String(child.getErrorStream().readAllBytes(), UTF_8));
        } finally {
            child.destroyForcibly();
        }
    }

    @Test
    void noArgumentsRunTheRegionalExample() throws Exception {
        String json = "{\"zone\":\"regional\",\"grams\":1250,\"rubles\":390}";
        Result expected = new Result(0, json + System.lineSeparator(), "");
        assertEquals(expected, run());
        assertEquals(expected, run("regional", "1250"));
    }

    @Test
    void leadingZeroesAreRemovedFromNumericOutput() throws Exception {
        String json = "{\"zone\":\"local\",\"grams\":501,\"rubles\":220}";
        assertEquals(new Result(0, json + System.lineSeparator(), ""), run("local", "00501"));
    }

    @Test
    void helpExplainsTheArgumentsAndDefault() throws Exception {
        Result help = run("--help");
        assertEquals(0, help.status());
        assertEquals("", help.stderr());
        assertTrue(help.stdout().contains("<local|regional> <grams>"));
        assertTrue(help.stdout().contains("30000"));
        assertTrue(help.stdout().contains("regional 1250"));
        assertTrue(help.stdout().contains("serve"));
        assertTrue(help.stdout().contains("8080"));
    }

    @Test
    void rejectsPartialAndExtraArguments() throws Exception {
        Result error = new Result(2, "", "Expected <zone> <grams>. Try --help." + System.lineSeparator());
        assertEquals(error, run("local"));
        assertEquals(error, run("local", "500", "extra"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "LOCAL", "regional ", "remote"})
    void rejectsUnknownZone(String zone) throws Exception {
        String message = "Zone must be local or regional." + System.lineSeparator();
        assertEquals(new Result(2, "", message), run(zone, "500"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "0", "30001", "-1", "+500", "500.0", " 500", "500 ", "５００", "99999999999"})
    void rejectsInvalidGramsWithoutPrintingAQuote(String grams) throws Exception {
        String message = "Weight must be an integer from 1 to 30000 grams (ASCII digits only)."
                + System.lineSeparator();
        assertEquals(new Result(2, "", message), run("local", grams));
    }
}
