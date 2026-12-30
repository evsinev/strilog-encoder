package com.payneteasy.strilog.encoder.core;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static java.nio.charset.StandardCharsets.UTF_8;

public class LogEvents {

    private static final ZoneId            ZONE_ID        = ZoneId.systemDefault();
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS Z");

    public static final byte[] EMPTY_BYTES = new byte[0];

    public static List<String> toList(Object[] aArguments) {
        if (aArguments == null || aArguments.length == 0) {
            return null;
        }

        ArrayList<String> result = new ArrayList<>(aArguments.length);
        for (Object arg : aArguments) {
            result.add(toSafeString(arg));
        }
        return result;
    }

    /**
     * Converts a value to text. A value that fails in toString() must not break the whole event.
     */
    public static String toSafeString(Object aValue) {
        if (aValue == null) {
            return null;
        }
        try {
            return aValue.toString();
        } catch (Throwable e) {
            return "[FAILED toString(): " + e.getClass().getName() + "]";
        }
    }

    /**
     * Copies the event and replaces unpaired surrogates (for example an emoji cut in half) with '?',
     * because they cannot be written as UTF-8.
     */
    static LogEvent replaceUnpairedSurrogates(LogEvent aEvent) {
        return new LogEvent()
                .setDate             ( replaceUnpairedSurrogates(aEvent.getDate())             )
                .setEpoch            ( aEvent.getEpoch()                                       )
                .setLevel            ( replaceUnpairedSurrogates(aEvent.getLevel())            )
                .setThread           ( replaceUnpairedSurrogates(aEvent.getThread())           )
                .setClazz            ( replaceUnpairedSurrogates(aEvent.getClazz())            )
                .setMdc              ( replaceUnpairedSurrogates(aEvent.getMdc())              )
                .setTemplate         ( replaceUnpairedSurrogates(aEvent.getTemplate())         )
                .setArgs             ( replaceUnpairedSurrogates(aEvent.getArgs())             )
                .setKv               ( replaceUnpairedSurrogates(aEvent.getKv())               )
                .setMessageId        ( replaceUnpairedSurrogates(aEvent.getMessageId())        )
                .setStacktrace       ( replaceUnpairedSurrogates(aEvent.getStacktrace())       )
                .setExceptionLine    ( replaceUnpairedSurrogates(aEvent.getExceptionLine())    )
                .setExceptionMessage ( replaceUnpairedSurrogates(aEvent.getExceptionMessage()) )
                .setAppName          ( replaceUnpairedSurrogates(aEvent.getAppName())          )
                .setAppInstance      ( replaceUnpairedSurrogates(aEvent.getAppInstance())      )
                .setHostname         ( replaceUnpairedSurrogates(aEvent.getHostname())         )
                .setCycle            ( aEvent.getCycle()                                       )
                .setExceptionType    ( replaceUnpairedSurrogates(aEvent.getExceptionType())    )
                .setVersion          ( replaceUnpairedSurrogates(aEvent.getVersion())          );
    }

    private static String replaceUnpairedSurrogates(String aText) {
        // String.getBytes() writes '?' instead of an unpaired surrogate
        return aText != null ? new String(aText.getBytes(UTF_8), UTF_8) : null;
    }

    private static List<String> replaceUnpairedSurrogates(List<String> aList) {
        if (aList == null) {
            return null;
        }
        List<String> result = new ArrayList<>(aList.size());
        for (String text : aList) {
            result.add(replaceUnpairedSurrogates(text));
        }
        return result;
    }

    private static Map<String, String> replaceUnpairedSurrogates(Map<String, String> aMap) {
        if (aMap == null) {
            return null;
        }
        Map<String, String> result = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : aMap.entrySet()) {
            result.put(replaceUnpairedSurrogates(entry.getKey()), replaceUnpairedSurrogates(entry.getValue()));
        }
        return result;
    }

    public static LogEvent createLogEventWithException(Throwable e) {
        return new LogEvent()
                .setEpoch(System.currentTimeMillis())
                .setExceptionMessage(e.getMessage());
    }

    public static String formatDate(Instant aInstance) {
        return DATE_FORMATTER.format(aInstance.atZone(ZONE_ID));
    }

    public static Map<String, String> toMdc(Map<String, String> aMap) {
        if (aMap == null || aMap.isEmpty()) {
            return null;
        }
        // containsKey(null) is not allowed for some maps, for example for Map.of()
        for (String key : aMap.keySet()) {
            if (key == null) {
                return replaceNullKey(aMap);
            }
        }
        return aMap;
    }

    /**
     * A null key would produce invalid JSON.
     */
    private static Map<String, String> replaceNullKey(Map<String, String> aMap) {
        Map<String, String> result = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : aMap.entrySet()) {
            result.put(String.valueOf(entry.getKey()), entry.getValue());
        }
        return result;
    }

}
