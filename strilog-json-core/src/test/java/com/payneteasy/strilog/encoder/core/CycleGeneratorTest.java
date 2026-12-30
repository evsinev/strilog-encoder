package com.payneteasy.strilog.encoder.core;

import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class CycleGeneratorTest {

    @Test
    public void starts_from_one() {
        CycleGenerator generator = new CycleGenerator();
        assertEquals(1, generator.nextCycle());
        assertEquals(2, generator.nextCycle());
    }

    @Test
    public void wraps_to_zero_after_overflow() {
        CycleGenerator generator = new CycleGenerator(new AtomicLong(Long.MAX_VALUE));
        assertEquals(0, generator.nextCycle());
        assertEquals(1, generator.nextCycle());
    }
}
