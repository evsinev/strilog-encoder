package com.payneteasy.strilog.encoder.core;

import com.dslplatform.json.DslJson;
import com.dslplatform.json.SerializationException;

import java.io.ByteArrayOutputStream;
import java.io.IOException;

public class LogEventEncoder {

    // One thread-safe instance for all encoders: every thread that has used an instance keeps it in memory forever.
    // The class loader of the library is used, because the loader of the current thread may belong to an application.
    private static final DslJson<LogEvent> DSL_JSON = new DslJson<>(
            new DslJson.Settings<LogEvent>().includeServiceLoader(LogEventEncoder.class.getClassLoader()));

    private final byte[] stx;
    private final byte[] etx;

    public LogEventEncoder(byte[] stx, byte[] etx) {
        this.stx = stx;
        this.etx = etx;
    }

    public byte[] toBytesArray(LogEvent log) {
        try {
            return serialize(log);
        } catch (SerializationException e) {
            // rare case, so the text is checked only after a failure
            return serialize(LogEvents.replaceUnpairedSurrogates(log));
        }
    }

    private byte[] serialize(LogEvent log) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            if (stx != null) {
                out.write(stx);
            }

            DSL_JSON.serialize(log, out);

            out.write('\n');

            if (etx != null) {
                out.write(etx);
            }
        } catch (IOException e) {
            //noinspection CallToPrintStackTrace
            e.printStackTrace();
        }

        return out.toByteArray();
    }


}
