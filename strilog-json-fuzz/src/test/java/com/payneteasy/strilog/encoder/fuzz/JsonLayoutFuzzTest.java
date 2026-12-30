package com.payneteasy.strilog.encoder.fuzz;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.spi.LoggingEvent;
import ch.qos.logback.classic.spi.ThrowableProxy;
import ch.qos.logback.classic.spi.ThrowableProxyUtil;
import com.code_intelligence.jazzer.api.FuzzedDataProvider;
import com.code_intelligence.jazzer.junit.FuzzTest;
import com.payneteasy.strilog.encoder.core.CycleGenerator;
import com.payneteasy.strilog.encoder.json.JsonLayout;
import org.slf4j.event.KeyValuePair;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.AbstractMap.SimpleEntry;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Any Logback event must be logged completely, even if some of its values are broken.
 */
class JsonLayoutFuzzTest {

    private static final long YEAR_9999 = 253_370_764_800_000L;

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss.SSS Z");

    private static final Level[] LEVELS = {null, Level.TRACE, Level.DEBUG, Level.INFO, Level.WARN, Level.ERROR};

    // Shared by all runs like in a real application: dsl-json keeps every new instance in memory of the thread
    private static final CycleGenerator CYCLE  = new CycleGenerator();
    private static final JsonLayout     PLAIN  = layout(null, null);
    private static final JsonLayout     FRAMED = layout(new byte[]{0x02, 0x20}, new byte[]{0x03});

    private static long lastCycle;

    @FuzzTest(maxDuration = "1m")
    void keeps_every_event(FuzzedDataProvider aData) {
        FuzzData data = new FuzzData(aData);

        boolean    framed = data.bool();
        JsonLayout layout = framed ? FRAMED : PLAIN;

        long   epoch    = data.number(0, YEAR_9999);
        Level  level    = LEVELS[data.number(0, LEVELS.length - 1)];
        String message  = data.nullableText();
        String thread   = data.text();
        String logger   = data.nullableText();

        List<String> expectedArgs = new ArrayList<>();
        Object[]     args         = new Object[data.itemsCount()];
        for (int i = 0; i < args.length; i++) {
            Value value = value(data);
            args[i] = value.object;
            expectedArgs.add(value.text);
        }

        List<Map.Entry<String, String>> expectedKv = new ArrayList<>();
        List<KeyValuePair>              kv         = new ArrayList<>();
        for (int i = data.itemsCount(); i > 0; i--) {
            String key   = data.nullableText();
            Value  value = value(data);
            kv.add(new KeyValuePair(key, value.object));
            expectedKv.add(new SimpleEntry<>(String.valueOf(key), value.object == null ? "null" : value.text));
        }

        List<Map.Entry<String, String>> expectedMdc = new ArrayList<>();
        Map<String, String>             mdc         = new LinkedHashMap<>();
        for (int i = data.itemsCount(); i > 0; i--) {
            mdc.put(data.nullableText(), data.nullableText());
        }
        mdc.forEach((key, value) -> expectedMdc.add(new SimpleEntry<>(String.valueOf(key), value)));

        Throwable throwable = data.bool() ? throwable(data, 3) : null;

        LoggingEvent event = new LoggingEvent();
        event.setInstant(Instant.ofEpochMilli(epoch));
        event.setLevel(level);
        event.setMessage(message);
        event.setThreadName(thread);
        event.setLoggerName(logger);
        event.setArgumentArray(args);
        event.setKeyValuePairs(kv);
        event.setMDCPropertyMap(mdc);
        String stackTrace    = null;
        String exceptionLine = null;
        if (throwable != null) {
            ThrowableProxy proxy = new ThrowableProxy(throwable);
            event.setThrowableProxy(proxy);
            stackTrace = ThrowableProxyUtil.asString(proxy);
            if (throwable.getStackTrace().length > 0) {
                exceptionLine = "at " + throwable.getStackTrace()[0];
            }
        }

        lastCycle++;
        JsonLine json = JsonLine.parse(layout.doLayout(event), framed ? "\u0002 " : "", framed ? "\u0003" : "");

        assertEquals(epoch, OffsetDateTime.parse(json.text("date"), DATE_FORMAT).toInstant().toEpochMilli(), "date");
        json.assertNumber ( "epoch"             , epoch                                       );
        json.assertText   ( "level"             , level != null ? level.toString() : "DEBUG"  );
        json.assertText   ( "template"          , message                                     );
        json.assertText   ( "thread"            , thread                                      );
        json.assertText   ( "clazz"             , logger                                      );
        json.assertList   ( "args"              , expectedArgs.isEmpty() ? null : expectedArgs );
        json.assertMap    ( "kv"                , expectedKv.isEmpty()   ? null : expectedKv  );
        json.assertMap    ( "mdc"               , expectedMdc.isEmpty()  ? null : expectedMdc );
        json.assertText   ( "exception_type"    , throwable != null ? throwable.getClass().getName() : null );
        json.assertText   ( "exception_message" , throwable != null ? throwable.getMessage() : null         );
        json.assertText   ( "exception_line"    , exceptionLine                               );
        json.assertText   ( "stacktrace"        , stackTrace                                  );
        json.assertText   ( "app_name"          , "app"                                       );
        json.assertText   ( "app_instance"      , "app-1"                                     );
        json.assertText   ( "hostname"          , "host"                                      );
        json.assertText   ( "version"           , "1.0-1"                                     );
        json.assertNumber ( "cycle"             , lastCycle                                   );
    }

    private static JsonLayout layout(byte[] aStx, byte[] aEtx) {
        return new JsonLayout(aStx, aEtx, "app", "app-1", "1.0-1", "host", CYCLE);
    }

    private static Throwable throwable(FuzzData aData, int aDepth) {
        Throwable throwable = new IllegalStateException(aData.nullableText());

        StackTraceElement[] elements = new StackTraceElement[aData.itemsCount()];
        for (int i = 0; i < elements.length; i++) {
            elements[i] = new StackTraceElement(aData.text(), aData.text(), aData.nullableText(), aData.number(-2, 1000));
        }
        throwable.setStackTrace(elements);

        if (aDepth > 0 && aData.bool()) {
            throwable.initCause(throwable(aData, aDepth - 1));
        }
        if (aDepth > 0 && aData.bool()) {
            throwable.addSuppressed(throwable(aData, aDepth - 1));
        }
        return throwable;
    }

    private static Value value(FuzzData aData) {
        switch (aData.number(0, 4)) {
            case 0:
                return new Value(null, null);

            case 1:
                int number = aData.number(Integer.MIN_VALUE, Integer.MAX_VALUE);
                return new Value(number, String.valueOf(number));

            case 2: // toString() returns this text, it may be null
                String text = aData.nullableText();
                return new Value(new Object() {
                    @Override
                    public String toString() {
                        return text;
                    }
                }, text);

            case 3:
                return new Value(new Object() {
                    @Override
                    public String toString() {
                        throw new IllegalStateException("broken toString");
                    }
                }, "[FAILED toString(): java.lang.IllegalStateException]");

            default:
                String string = aData.text();
                return new Value(string, string);
        }
    }

    private static final class Value {
        private final Object object;
        private final String text;

        private Value(Object aObject, String aText) {
            object = aObject;
            text   = aText;
        }
    }
}
