package com.payneteasy.strilog.encoder.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

public class HostnamesTest {

    @Test
    public void returns_non_empty_hostname() {
        String hostname = Hostnames.getHostname();
        assertNotNull(hostname);
        assertFalse(hostname.isEmpty());
    }
}
