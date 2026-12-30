package com.payneteasy.strilog.encoder.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class ErrorInfoTest {

    @Test
    public void builder_fills_all_fields() {
        ErrorInfo info = ErrorInfo.builder()
                .stackTrace("trace")
                .exceptionLine("line")
                .exceptionMessage("message")
                .exceptionType("type")
                .build();

        assertEquals("trace", info.getStackTrace());
        assertEquals("line", info.getExceptionLine());
        assertEquals("message", info.getExceptionMessage());
        assertEquals("type", info.getExceptionType());
    }

    @Test
    public void empty_has_no_values() {
        assertEquals(ErrorInfo.builder().build(), ErrorInfo.EMPTY);
    }
}
