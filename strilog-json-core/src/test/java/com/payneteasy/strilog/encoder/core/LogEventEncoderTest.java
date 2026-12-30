package com.payneteasy.strilog.encoder.core;

import com.dslplatform.json.DslJson;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class LogEventEncoderTest {

    private final LogEventEncoder encoder = new LogEventEncoder(null, null);

    @Test
    public void writes_all_fields_in_fixed_order() {
        LogEvent event = new LogEvent()
                .setDate("2023-11-14 22:13:20.007 +0000")
                .setEpoch(1700000000007L)
                .setLevel("INFO")
                .setThread("main")
                .setClazz("com.example.Main")
                .setMdc(Collections.singletonMap("request", "1"))
                .setTemplate("Hello {} {}")
                .setArgs(Arrays.asList("world", null))
                .setKv(Collections.singletonMap("key", "value"))
                .setMessageId("id-1")
                .setStacktrace("trace")
                .setExceptionLine("line")
                .setExceptionMessage("message")
                .setAppName("app")
                .setAppInstance("app-1")
                .setHostname("host")
                .setCycle(5)
                .setExceptionType("java.lang.Exception")
                .setVersion("1.0-1");

        assertEquals("{\"date\":\"2023-11-14 22:13:20.007 +0000\""
                + ",\"epoch\":1700000000007"
                + ",\"level\":\"INFO\""
                + ",\"thread\":\"main\""
                + ",\"clazz\":\"com.example.Main\""
                + ",\"mdc\":{\"request\":\"1\"}"
                + ",\"template\":\"Hello {} {}\""
                + ",\"args\":[\"world\",null]"
                + ",\"kv\":{\"key\":\"value\"}"
                + ",\"message_id\":\"id-1\""
                + ",\"stacktrace\":\"trace\""
                + ",\"exception_line\":\"line\""
                + ",\"exception_message\":\"message\""
                + ",\"app_name\":\"app\""
                + ",\"app_instance\":\"app-1\""
                + ",\"hostname\":\"host\""
                + ",\"cycle\":5"
                + ",\"exception_type\":\"java.lang.Exception\""
                + ",\"version\":\"1.0-1\"}\n", encode(event));
    }

    @Test
    public void omits_fields_with_default_values() {
        assertEquals("{}\n", encode(new LogEvent()));
        assertEquals("{\"epoch\":1}\n", encode(new LogEvent().setEpoch(1).setCycle(0).setLevel(null)));
    }

    @Test
    public void escapes_special_characters_and_stays_on_one_line() {
        assertEquals("{\"template\":\"\\\"quoted\\\" \\\\ \\r\\n\\t\\b\\f \\u0000 \\u001F / <>\"}\n"
                , encode(new LogEvent().setTemplate("\"quoted\" \\ \r\n\t\b\f \u0000 \u001F / <>")));
    }

    @Test
    public void writes_unicode_as_utf8() {
        String text = "\u043f\u0440\u0438\u0432\u0435\u0442 \u20ac \uD83D\uDE00";
        assertEquals("{\"template\":\"" + text + "\"}\n", encode(new LogEvent().setTemplate(text)));
    }

    @Test
    public void writes_large_values_without_truncation() throws IOException {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < 100_000; i++) {
            text.append(i).append(" \u0436\n");
        }

        byte[] bytes = encoder.toBytesArray(new LogEvent().setTemplate("large").setStacktrace(text.toString()));

        Map<?, ?> json = new DslJson<Object>().deserialize(Map.class, bytes, bytes.length);
        assertEquals("large", json.get("template"));
        assertEquals(text.toString(), json.get("stacktrace"));
    }

    @Test
    public void wraps_event_with_stx_and_etx() {
        LogEventEncoder wrapping = new LogEventEncoder(new byte[]{0x02, 0x20}, new byte[]{0x03});

        assertArrayEquals("\u0002 {\"level\":\"INFO\"}\n\u0003".getBytes(UTF_8)
                , wrapping.toBytesArray(new LogEvent().setLevel("INFO")));
    }

    @Test
    public void replaces_unpaired_surrogates_in_every_text_field() throws Exception {
        LogEvent broken   = new LogEvent();
        LogEvent expected = new LogEvent();
        for (Field field : LogEvent.class.getDeclaredFields()) {
            if (field.isSynthetic() || Modifier.isStatic(field.getModifiers())) {
                continue; // added by tools, for example by JaCoCo
            }
            field.setAccessible(true);
            field.set(broken, sample(field, "\uD83D"));
            field.set(expected, sample(field, "?"));
        }

        assertEquals(encode(expected), encode(broken));
    }

    private static Object sample(Field field, String suffix) {
        String text = field.getName() + " \uD83D\uDE00 " + suffix;
        if (field.getType() == String.class) {
            return text;
        }
        if (field.getType() == long.class) {
            return 7L;
        }
        if (field.getType() == List.class) {
            return Arrays.asList(text, null);
        }
        if (field.getType() == Map.class) {
            Map<String, String> map = new LinkedHashMap<>();
            map.put(text, text);
            map.put("empty", null);
            return map;
        }
        throw new IllegalStateException("Add a sample for " + field);
    }

    @Test
    public void replaces_unpaired_surrogate_at_any_position() {
        assertEquals("{\"template\":\"a?b\"}\n", encode(new LogEvent().setTemplate("a\uD83Db")));
        assertEquals("{\"template\":\"a?b\"}\n", encode(new LogEvent().setTemplate("a\uDE00b")));
        assertEquals("{\"template\":\"??\"}\n", encode(new LogEvent().setTemplate("\uDE00\uD83D")));
    }

    @Test
    public void writes_event_once_when_unpaired_surrogate_follows_large_text() {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < 200_000; i++) {
            text.append('x');
        }
        LogEventEncoder wrapping = new LogEventEncoder(new byte[]{0x02, 0x20}, new byte[]{0x03});

        byte[] bytes = wrapping.toBytesArray(new LogEvent().setTemplate(text.toString()).setStacktrace("cut \uD83D"));

        assertEquals("\u0002 {\"template\":\"" + text + "\",\"stacktrace\":\"cut ?\"}\n\u0003", new String(bytes, UTF_8));
    }

    @Test
    public void does_not_change_source_event() {
        LogEvent event = new LogEvent().setTemplate("cut \uD83D");
        encoder.toBytesArray(event);
        assertEquals("cut \uD83D", event.getTemplate());
    }

    /**
     * Logback creates a new encoder every time it reloads logback.xml.
     */
    @Test
    public void does_not_keep_old_encoders_in_memory() {
        LogEvent event = new LogEvent().setTemplate("message");
        encoder.toBytesArray(event);
        long before = usedMemory();

        for (int i = 0; i < 10_000; i++) {
            new LogEventEncoder(null, null).toBytesArray(event);
        }

        long grownMb = (usedMemory() - before) / 1024 / 1024;
        assertTrue(grownMb < 30, "Memory has grown by " + grownMb + " MB"); // it was about 100 MB
    }

    private static long usedMemory() {
        System.gc();
        return Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory();
    }

    private String encode(LogEvent event) {
        return new String(encoder.toBytesArray(event), UTF_8);
    }
}
