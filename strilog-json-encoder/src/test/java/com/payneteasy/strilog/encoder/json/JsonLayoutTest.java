package com.payneteasy.strilog.encoder.json;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.spi.LoggingEvent;
import ch.qos.logback.classic.util.LogbackMDCAdapter;
import com.dslplatform.json.DslJson;
import com.payneteasy.strilog.encoder.core.CycleGenerator;
import com.payneteasy.strilog.encoder.core.LogEvents;
import org.junit.Before;
import org.junit.Test;
import org.slf4j.event.KeyValuePair;

import java.io.IOException;
import java.time.Instant;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class JsonLayoutTest {

    private final LoggerContext context = new LoggerContext();

    private final JsonLayout layout = new JsonLayout(
            null, null, "app", "app-1", "1.0-1", "host", new CycleGenerator());

    @Before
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
        assertTrue(stacktrace, stacktrace.startsWith("java.lang.IllegalStateException: broken"));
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

    /**
     * Known limitation: a null key is written without quotes, so the line is not valid JSON.
     */
    @Test
    public void known_limitation_null_key_produces_invalid_json() {
        LoggingEvent event = event(Level.INFO, "message", null);
        event.setKeyValuePairs(Collections.singletonList(new KeyValuePair(null, "value")));

        String json = new String(layout.doLayout(event), UTF_8);
        assertTrue(json, json.contains(",\"kv\":{null:\"value\"},"));
    }

    /**
     * Known limitation: when an argument fails in toString(), only the failure itself is logged.
     */
    @Test
    public void known_limitation_broken_argument_replaces_event_with_failure() throws IOException {
        Object broken = new Object() {
            @Override
            public String toString() {
                throw new IllegalStateException("broken toString");
            }
        };

        Map<String, Object> json = parse(layout.doLayout(event(Level.INFO, "Hello {}", null, broken)));

        assertEquals(new HashSet<>(Arrays.asList("epoch", "exception_message")), json.keySet());
        assertEquals("broken toString", json.get("exception_message"));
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
