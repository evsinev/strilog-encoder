package com.payneteasy.strilog.encoder.fuzz;

import com.code_intelligence.jazzer.api.FuzzedDataProvider;
import com.code_intelligence.jazzer.junit.FuzzTest;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.payneteasy.strilog.encoder.core.LogEvent;
import com.payneteasy.strilog.encoder.core.LogEventEncoder;

import java.util.ArrayList;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Any LogEvent must become one line of valid JSON with the same values.
 */
class LogEventEncoderFuzzTest {

    private static final LogEventEncoder ENCODER = new LogEventEncoder(null, null);
    private static final ObjectMapper    COPIER  = new ObjectMapper();

    @FuzzTest(maxDuration = "1m")
    void writes_every_event_as_valid_json(FuzzedDataProvider aData) {
        FuzzData data  = new FuzzData(aData);
        LogEvent event = new LogEvent()
                .setDate             ( data.nullableText() )
                .setEpoch            ( data.number(Long.MIN_VALUE, Long.MAX_VALUE) )
                .setLevel            ( data.nullableText() )
                .setThread           ( data.nullableText() )
                .setClazz            ( data.nullableText() )
                .setMdc              ( data.nullableMap()  )
                .setTemplate         ( data.nullableText() )
                .setArgs             ( data.nullableList() )
                .setKv               ( data.nullableMap()  )
                .setMessageId        ( data.nullableText() )
                .setStacktrace       ( data.nullableText() )
                .setExceptionLine    ( data.nullableText() )
                .setExceptionMessage ( data.nullableText() )
                .setAppName          ( data.nullableText() )
                .setAppInstance      ( data.nullableText() )
                .setHostname         ( data.nullableText() )
                .setCycle            ( data.number(Long.MIN_VALUE, Long.MAX_VALUE) )
                .setExceptionType    ( data.nullableText() )
                .setVersion          ( data.nullableText() );

        // a copy, so the check does not depend on what the encoder does with the event
        LogEvent expected = COPIER.convertValue(event, LogEvent.class);
        assertEquals(expected, event, "Wrong copy");

        JsonLine json = JsonLine.parse(ENCODER.toBytesArray(event), "", "");
        assertEquals(expected, event, "Source event must not change");

        json.assertText   ( "date"              , expected.getDate()             );
        json.assertNumber ( "epoch"             , expected.getEpoch()            );
        json.assertText   ( "level"             , expected.getLevel()            );
        json.assertText   ( "thread"            , expected.getThread()           );
        json.assertText   ( "clazz"             , expected.getClazz()            );
        json.assertMap    ( "mdc"               , entries(expected.getMdc())     );
        json.assertText   ( "template"          , expected.getTemplate()         );
        json.assertList   ( "args"              , expected.getArgs()             );
        json.assertMap    ( "kv"                , entries(expected.getKv())      );
        json.assertText   ( "message_id"        , expected.getMessageId()        );
        json.assertText   ( "stacktrace"        , expected.getStacktrace()       );
        json.assertText   ( "exception_line"    , expected.getExceptionLine()    );
        json.assertText   ( "exception_message" , expected.getExceptionMessage() );
        json.assertText   ( "app_name"          , expected.getAppName()          );
        json.assertText   ( "app_instance"      , expected.getAppInstance()      );
        json.assertText   ( "hostname"          , expected.getHostname()         );
        json.assertNumber ( "cycle"             , expected.getCycle()            );
        json.assertText   ( "exception_type"    , expected.getExceptionType()    );
        json.assertText   ( "version"           , expected.getVersion()          );
    }

    private static ArrayList<Map.Entry<String, String>> entries(Map<String, String> aMap) {
        return aMap != null ? new ArrayList<>(aMap.entrySet()) : null;
    }
}
