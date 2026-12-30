package com.payneteasy.strilog.encoder.json;

import ch.qos.logback.classic.spi.ThrowableProxy;
import com.payneteasy.strilog.encoder.core.ErrorInfo;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class ErrorInfosTest {

    @Test
    public void returns_empty_without_throwable() {
        ErrorInfo info = ErrorInfos.createErrorInfo(null);

        assertSame(ErrorInfo.EMPTY, info);
        assertNull(info.getStackTrace());
        assertNull(info.getExceptionLine());
        assertNull(info.getExceptionMessage());
        assertNull(info.getExceptionType());
    }

    @Test
    public void describes_throwable_with_cause() {
        Exception exception = new IllegalStateException("outer", new IllegalArgumentException("inner"));
        exception.setStackTrace(new StackTraceElement[]{
                new StackTraceElement("com.example.Service", "run", "Service.java", 10)
                , new StackTraceElement("com.example.Main", "main", "Main.java", 20)
        });

        ErrorInfo info = ErrorInfos.createErrorInfo(new ThrowableProxy(exception));

        assertEquals("java.lang.IllegalStateException", info.getExceptionType());
        assertEquals("outer", info.getExceptionMessage());
        assertEquals("at com.example.Service.run(Service.java:10)", info.getExceptionLine());

        String stackTrace = info.getStackTrace();
        assertTrue(stackTrace.startsWith("java.lang.IllegalStateException: outer"), stackTrace);
        assertTrue(stackTrace.contains("\tat com.example.Main.main(Main.java:20)"), stackTrace);
        assertTrue(stackTrace.contains("Caused by: java.lang.IllegalArgumentException: inner"), stackTrace);
    }

    @Test
    public void supports_throwable_without_message_and_stack_trace() {
        Exception exception = new Exception();
        exception.setStackTrace(new StackTraceElement[0]);

        ErrorInfo info = ErrorInfos.createErrorInfo(new ThrowableProxy(exception));

        assertEquals("java.lang.Exception", info.getExceptionType());
        assertNull(info.getExceptionMessage());
        assertNull(info.getExceptionLine());
        // the text is produced by logback: 1.6 writes "java.lang.Exception", 1.3 wrote "java.lang.Exception: null"
        assertTrue(info.getStackTrace().startsWith("java.lang.Exception"), info.getStackTrace());
    }
}
