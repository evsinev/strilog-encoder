package com.payneteasy.strilog.encoder.core;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Collections;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class LogEventsTest {

    @Test
    public void to_list_returns_null_for_missing_arguments() {
        assertNull(LogEvents.toList(null));
        assertNull(LogEvents.toList(new Object[0]));
    }

    @Test
    public void to_list_converts_arguments_and_keeps_nulls() {
        assertEquals(Arrays.asList("text", "1", null, "true"), LogEvents.toList(new Object[]{"text", 1, null, true}));
    }

    @Test
    public void to_list_keeps_other_arguments_when_one_fails() {
        Object broken = new Object() {
            @Override
            public String toString() {
                throw new IllegalStateException("broken toString");
            }
        };
        Object endless = new Object() {
            @Override
            public String toString() {
                return "endless " + this;
            }
        };

        assertEquals(
                Arrays.asList("first"
                        , "[FAILED toString(): java.lang.IllegalStateException]"
                        , "[FAILED toString(): java.lang.StackOverflowError]"
                        , "last")
                , LogEvents.toList(new Object[]{"first", broken, endless, "last"}));
    }

    @Test
    public void to_mdc_returns_null_for_missing_values() {
        assertNull(LogEvents.toMdc(null));
        assertNull(LogEvents.toMdc(Collections.<String, String>emptyMap()));
    }

    @Test
    public void to_mdc_returns_same_map() {
        Map<String, String> mdc = Collections.singletonMap("key", "value");
        assertSame(mdc, LogEvents.toMdc(mdc));
    }

    @Test
    public void format_date_has_millis_and_offset() {
        Instant instant = Instant.ofEpochMilli(1_700_000_000_007L);

        String text = LogEvents.formatDate(instant);

        assertTrue(text.matches("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}\\.007 [+-]\\d{4}"), text);
        // the formatted text must denote exactly the same instant in any system time zone
        OffsetDateTime parsed = OffsetDateTime.parse(text, DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS Z"));
        assertEquals(instant, parsed.toInstant());
    }

    @Test
    public void create_log_event_with_exception_keeps_only_epoch_and_message() {
        long before = System.currentTimeMillis();
        LogEvent event = LogEvents.createLogEventWithException(new IllegalStateException("broken"));
        long after = System.currentTimeMillis();

        assertTrue(event.getEpoch() >= before && event.getEpoch() <= after);
        assertEquals(new LogEvent().setEpoch(event.getEpoch()).setExceptionMessage("broken"), event);
    }
}
