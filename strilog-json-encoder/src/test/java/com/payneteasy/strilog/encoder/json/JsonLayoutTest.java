package com.payneteasy.strilog.encoder.json;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.spi.IThrowableProxy;
import ch.qos.logback.classic.spi.LoggingEvent;
import ch.qos.logback.classic.util.LogbackMDCAdapter;
import com.dslplatform.json.DslJson;
import com.payneteasy.strilog.encoder.core.CycleGenerator;
import com.payneteasy.strilog.encoder.core.LogEvents;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.event.KeyValuePair;

import java.io.IOException;
import java.time.Instant;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class JsonLayoutTest {

    private static final Object BROKEN = new Object() {
        @Override
        public String toString() {
            throw new IllegalStateException("broken toString");
        }
    };

    private final LoggerContext context = new LoggerContext();

    private final JsonLayout layout = new JsonLayout(
            null, null, "app", "app-1", "1.0-1", "host", new CycleGenerator());

    @BeforeEach
    public void setUp() {
        // done by LoggerFactory for the default context
        context.setMDCAdapter(new LogbackMDCAdapter());
    }

    @Test
    public void writes_complete_event() {
        LoggingEvent event = event(Level.WARN, "Hello {} {}", null, "world", null);
        event.setMDCPropertyMap(Collections.singletonMap("request", "1"));
        event.setKeyValuePairs(Collections.singletonList(new KeyValuePair("key", 1)));

        assertEquals("{\"date\":\"" + LogEvents.formatDate(Instant.ofEpochMilli(event.getTimeStamp())) + "\""
                + ",\"epoch\":" + event.getTimeStamp()
                + ",\"level\":\"WARN\""
                + ",\"thread\":\"worker-1\""
                + ",\"clazz\":\"com.example.Main\""
                + ",\"mdc\":{\"request\":\"1\"}"
                + ",\"template\":\"Hello {} {}\""
                + ",\"args\":[\"world\",null]"
                + ",\"kv\":{\"key\":\"1\"}"
                + ",\"app_name\":\"app\""
                + ",\"app_instance\":\"app-1\""
                + ",\"hostname\":\"host\""
                + ",\"cycle\":1"
                + ",\"version\":\"1.0-1\"}\n", new String(layout.doLayout(event), UTF_8));
    }

    @Test
    public void writes_exception_fields() throws IOException {
        Exception exception = new IllegalStateException("broken");
        exception.setStackTrace(new StackTraceElement[]{
                new StackTraceElement("com.example.Service", "run", "Service.java", 10)
        });

        Map<String, Object> json = parse(layout.doLayout(event(Level.ERROR, "Failed", exception)));

        assertEquals("ERROR", json.get("level"));
        assertEquals("Failed", json.get("template"));
        assertEquals("java.lang.IllegalStateException", json.get("exception_type"));
        assertEquals("broken", json.get("exception_message"));
        assertEquals("at com.example.Service.run(Service.java:10)", json.get("exception_line"));
        String stacktrace = (String) json.get("stacktrace");
        assertTrue(stacktrace.startsWith("java.lang.IllegalStateException: broken"), stacktrace);
    }

    @Test
    public void increments_cycle_for_every_event() throws IOException {
        assertEquals(1L, parse(layout.doLayout(event(Level.INFO, "first", null))).get("cycle"));
        assertEquals(2L, parse(layout.doLayout(event(Level.INFO, "second", null))).get("cycle"));
    }

    @Test
    public void uses_debug_when_level_is_missing() {
        LoggingEvent event = new LoggingEvent();
        assertEquals("DEBUG", JsonLayout.getLevel(event));

        event.setLevel(Level.TRACE);
        assertEquals("TRACE", JsonLayout.getLevel(event));
    }

    @Test
    public void writes_key_value_pairs() throws IOException {
        LoggingEvent event = event(Level.INFO, "message", null);
        event.setKeyValuePairs(Arrays.asList(
                new KeyValuePair("first", 1)
                , new KeyValuePair("empty", null)
                , new KeyValuePair("same", "old")
                , new KeyValuePair("same", "new")
        ));

        Map<String, String> expected = new HashMap<>();
        expected.put("first", "1");
        expected.put("empty", "null");
        expected.put("same", "new");
        assertEquals(expected, parse(layout.doLayout(event)).get("kv"));
    }

    @Test
    public void omits_empty_key_value_pairs() throws IOException {
        LoggingEvent event = event(Level.INFO, "message", null);
        event.setKeyValuePairs(Collections.<KeyValuePair>emptyList());

        Map<String, Object> json = parse(layout.doLayout(event));
        assertEquals("message", json.get("template"));
        assertFalse(json.containsKey("kv"));
    }

    @Test
    public void writes_null_key_as_text() throws IOException {
        LoggingEvent event = event(Level.INFO, "message", null);
        event.setKeyValuePairs(Collections.singletonList(new KeyValuePair(null, "value")));

        assertEquals(Collections.singletonMap("null", "value"), parse(layout.doLayout(event)).get("kv"));
    }

    @Test
    public void writes_null_mdc_key_as_text() throws IOException {
        Map<String, String> mdc = new HashMap<>();
        mdc.put(null, "value");
        mdc.put("request", "1");
        context.getMDCAdapter().setContextMap(mdc);

        Map<String, String> expected = new HashMap<>();
        expected.put("null", "value");
        expected.put("request", "1");
        assertEquals(expected, parse(layout.doLayout(event(Level.INFO, "message", null))).get("mdc"));
    }

    @Test
    public void keeps_event_when_key_value_fails() throws IOException {
        LoggingEvent event = event(Level.INFO, "message", null);
        event.setKeyValuePairs(Arrays.asList(new KeyValuePair("bad", BROKEN), new KeyValuePair("good", 1)));

        Map<String, Object> json = parse(layout.doLayout(event));

        Map<String, String> expected = new HashMap<>();
        expected.put("bad", "[FAILED toString(): java.lang.IllegalStateException]");
        expected.put("good", "1");
        assertEquals("message", json.get("template"));
        assertEquals(expected, json.get("kv"));
    }

    @Test
    public void keeps_event_when_argument_fails() throws IOException {
        Map<String, Object> json = parse(layout.doLayout(
                event(Level.INFO, "Hello {} {}", new Exception("original"), BROKEN, "world")));

        assertEquals("Hello {} {}", json.get("template"));
        assertEquals(Arrays.asList("[FAILED toString(): java.lang.IllegalStateException]", "world"), json.get("args"));
        assertEquals("original", json.get("exception_message"));
        assertEquals("app", json.get("app_name"));
    }

    @Test
    public void keeps_event_with_unpaired_surrogate() throws IOException {
        Map<String, Object> json = parse(layout.doLayout(event(Level.INFO, "cut \uD83D", null)));

        assertEquals("cut ?", json.get("template"));
        assertEquals("INFO", json.get("level"));
        assertEquals(1L, json.get("cycle"));
    }

    @Test
    public void writes_failure_when_event_cannot_be_read() throws IOException {
        LoggingEvent event = new LoggingEvent() {
            @Override
            public IThrowableProxy getThrowableProxy() {
                throw new IllegalStateException("broken event");
            }
        };

        Map<String, Object> json = parse(layout.doLayout(event));

        assertEquals(new HashSet<>(Arrays.asList("epoch", "exception_message")), json.keySet());
        assertEquals("broken event", json.get("exception_message"));
    }

    private LoggingEvent event(Level level, String message, Throwable throwable, Object... args) {
        LoggingEvent event = new LoggingEvent(
                "fqcn", context.getLogger("com.example.Main"), level, message, throwable, args);
        event.setThreadName("worker-1");
        return event;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> parse(byte[] bytes) throws IOException {
        return new DslJson<Object>().deserialize(Map.class, bytes, bytes.length);
    }
}
