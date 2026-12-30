package com.payneteasy.strilog.encoder.json;

import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.joran.JoranConfigurator;
import ch.qos.logback.classic.util.LogbackMDCAdapter;
import ch.qos.logback.core.FileAppender;
import ch.qos.logback.core.PropertyDefinerBase;
import com.dslplatform.json.DslJson;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.Logger;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.payneteasy.strilog.encoder.core.Hostnames.getHostname;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Checks encoders the way applications use them: configured from logback.xml and attached to an appender.
 */
public class JsonEncoderTest {

    @TempDir
    File folder;

    private LoggerContext context;
    private File          logFile;

    @BeforeEach
    public void setUp() throws IOException {
        context = new LoggerContext();
        // done by LoggerFactory for the default context
        context.setMDCAdapter(new LogbackMDCAdapter());
        logFile = new File(folder, "json.log");
    }

    @AfterEach
    public void tearDown() {
        context.stop();
    }

    @Test
    public void json_encoder_writes_one_json_per_line() throws Exception {
        configure(JsonEncoder.class, "");

        Logger logger = context.getLogger("com.example.Main");
        logger.info("first {}", 1);
        logger.warn("second\nline");
        context.stop();

        List<String> lines = Files.readAllLines(logFile.toPath(), UTF_8);
        assertEquals(2, lines.size());

        Map<String, Object> first = parse(lines.get(0));
        assertEquals("INFO", first.get("level"));
        assertEquals("com.example.Main", first.get("clazz"));
        assertEquals("first {}", first.get("template"));
        assertEquals("example", first.get("app_name"));
        assertEquals("example-1", first.get("app_instance"));
        assertEquals(getHostname(), first.get("hostname"));
        assertEquals(1L, first.get("cycle"));
        assertFalse(first.containsKey("version"));

        Map<String, Object> second = parse(lines.get(1));
        assertEquals("second\nline", second.get("template"));
        assertEquals(2L, second.get("cycle"));
    }

    @Test
    public void json_encoder_writes_version_from_provider() throws Exception {
        configure(JsonEncoder.class, "<versionProvider class='" + TestVersionProvider.class.getName() + "'/>");

        context.getLogger("test").info("message");
        context.stop();

        assertEquals("1.0-test", parse(Files.readAllLines(logFile.toPath(), UTF_8).get(0)).get("version"));
    }

    @Test
    public void stx_etx_encoder_wraps_every_event() throws Exception {
        configure(JsonEncoderStxEtx.class, "<versionProvider class='" + TestVersionProvider.class.getName() + "'/>");

        context.getLogger("test").info("first");
        context.getLogger("test").info("second");
        context.stop();

        String text = new String(Files.readAllBytes(logFile.toPath()), UTF_8);
        assertTrue(text.matches("\u0002 \\{[^\n]*\\}\n\u0003\u0002 \\{[^\n]*\\}\n\u0003"), text);

        String[] events = text.split("\u0003");
        Map<String, Object> first = parse(events[0].substring(2));
        assertEquals("first", first.get("template"));
        assertEquals("example", first.get("app_name"));
        assertEquals("example-1", first.get("app_instance"));
        assertEquals("1.0-test", first.get("version"));
        assertEquals(1L, first.get("cycle"));
        assertEquals("second", parse(events[1].substring(2)).get("template"));
    }

    @Test
    public void stx_etx_encoder_omits_version_without_provider() throws Exception {
        configure(JsonEncoderStxEtx.class, "");

        context.getLogger("test").info("message");
        context.stop();

        String text = new String(Files.readAllBytes(logFile.toPath()), UTF_8);
        assertFalse(parse(text.substring(2, text.length() - 1)).containsKey("version"));
    }

    @Test
    public void header_and_footer_are_empty() {
        assertArrayEquals(new byte[0], new JsonEncoder<>().headerBytes());
        assertArrayEquals(new byte[0], new JsonEncoder<>().footerBytes());
        assertArrayEquals(new byte[0], new JsonEncoderStxEtx<>().headerBytes());
        assertArrayEquals(new byte[0], new JsonEncoderStxEtx<>().footerBytes());
    }

    @Test
    public void concurrent_logging_keeps_every_event_with_unique_cycle() throws Exception {
        configure(JsonEncoder.class, "");

        final int threadsCount = 8;
        final int eventsCount  = 500;
        List<Thread> threads = new ArrayList<>();
        for (int i = 0; i < threadsCount; i++) {
            final int threadIndex = i;
            Thread thread = new Thread(() -> {
                for (int j = 0; j < eventsCount; j++) {
                    context.getLogger("test").info("message {} {}", threadIndex, j);
                }
            });
            threads.add(thread);
            thread.start();
        }
        for (Thread thread : threads) {
            thread.join();
        }
        context.stop();

        List<String> lines = Files.readAllLines(logFile.toPath(), UTF_8);
        Set<Object> cycles = new HashSet<>();
        Set<Object> args   = new HashSet<>();
        for (String line : lines) {
            Map<String, Object> json = parse(line);
            assertEquals("message {} {}", json.get("template"));
            cycles.add(json.get("cycle"));
            args.add(json.get("args"));
        }

        Set<Object> expectedCycles = new HashSet<>();
        Set<Object> expectedArgs   = new HashSet<>();
        for (int i = 0; i < threadsCount; i++) {
            for (int j = 0; j < eventsCount; j++) {
                expectedCycles.add((long) (i * eventsCount + j + 1));
                expectedArgs.add(Arrays.asList(String.valueOf(i), String.valueOf(j)));
            }
        }
        assertEquals(threadsCount * eventsCount, lines.size());
        assertEquals(expectedCycles, cycles);
        assertEquals(expectedArgs, args);
    }

    private void configure(Class<?> encoder, String encoderBody) throws Exception {
        context.putProperty("LOG_FILE", logFile.getAbsolutePath());
        String xml = "<configuration>"
                + "<property scope='context' name='app-name' value='example'/>"
                + "<property scope='context' name='app-instance' value='example-1'/>"
                + "<appender name='FILE' class='" + FileAppender.class.getName() + "'>"
                + "<file>${LOG_FILE}</file>"
                + "<encoder class='" + encoder.getName() + "'>" + encoderBody + "</encoder>"
                + "</appender>"
                + "<root level='INFO'><appender-ref ref='FILE'/></root>"
                + "</configuration>";

        JoranConfigurator configurator = new JoranConfigurator();
        configurator.setContext(context);
        configurator.doConfigure(new ByteArrayInputStream(xml.getBytes(UTF_8)));
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> parse(String line) throws IOException {
        byte[] bytes = line.getBytes(UTF_8);
        return new DslJson<Object>().deserialize(Map.class, bytes, bytes.length);
    }

    public static class TestVersionProvider extends PropertyDefinerBase {
        @Override
        public String getPropertyValue() {
            return "1.0-test";
        }
    }
}
