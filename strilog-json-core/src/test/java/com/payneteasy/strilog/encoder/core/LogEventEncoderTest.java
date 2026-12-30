package com.payneteasy.strilog.encoder.core;

import com.dslplatform.json.DslJson;
import com.dslplatform.json.SerializationException;
import org.junit.Test;

import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.Map;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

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

    /**
     * Known limitation: an unpaired surrogate (for example a text cut in the middle of an emoji)
     * cannot be serialized, so the event is lost. The next event must not be affected.
     */
    @Test
    public void known_limitation_unpaired_surrogate_is_rejected() {
        try {
            encoder.toBytesArray(new LogEvent().setTemplate("cut \uD83D"));
            fail("Expected SerializationException");
        } catch (SerializationException expected) {
            assertEquals("{\"template\":\"next\"}\n", encode(new LogEvent().setTemplate("next")));
        }
    }

    private String encode(LogEvent event) {
        return new String(encoder.toBytesArray(event), UTF_8);
    }
}
