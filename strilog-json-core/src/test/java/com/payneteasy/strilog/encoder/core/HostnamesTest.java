package com.payneteasy.strilog.encoder.core;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;

public class HostnamesTest {

    @Test
    public void returns_non_empty_hostname() {
        String hostname = Hostnames.getHostname();
        assertNotNull(hostname);
        assertFalse(hostname.isEmpty());
    }
}
