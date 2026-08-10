package com.nettyproxy.socks5.config;

import org.junit.jupiter.api.Test;

import java.net.UnknownHostException;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.*;

class ProxyConfigTest {

    /** Ignore environment variables so tests are deterministic. */
    private static final Function<String, String> NO_ENV = k -> null;

    @Test
    void defaults() throws UnknownHostException {
        ProxyConfig c = ProxyConfig.parse(new String[] {}, NO_ENV);
        assertEquals("0.0.0.0", c.bindAddress());
        assertEquals(1080, c.port());
        assertEquals(10_000, c.connectTimeoutMs());
        assertEquals(0, c.idleReadSeconds());
        assertFalse(c.authEnabled());
    }

    @Test
    void portAndBindShortOptions() throws UnknownHostException {
        ProxyConfig c = ProxyConfig.parse(new String[] {"-p", "9999", "-b", "127.0.0.1"}, NO_ENV);
        assertEquals(9999, c.port());
        assertEquals("127.0.0.1", c.bindAddress());
    }

    @Test
    void longOptions() throws UnknownHostException {
        ProxyConfig c = ProxyConfig.parse(new String[] {
                "--port", "8080",
                "--bind", "::1",
                "--connect-timeout-ms", "5000",
                "--idle-read-seconds", "120"
        }, NO_ENV);
        assertEquals(8080, c.port());
        assertEquals("::1", c.bindAddress());
        assertEquals(5000, c.connectTimeoutMs());
        assertEquals(120, c.idleReadSeconds());
    }

    @Test
    void authPair() throws UnknownHostException {
        ProxyConfig c = ProxyConfig.parse(new String[] {"--user", "u", "--password", "p"}, NO_ENV);
        assertTrue(c.authEnabled());
        assertEquals("u", c.username());
        assertEquals("p", c.password());
    }

    @Test
    void helpThrows() {
        assertThrows(HelpRequestedException.class, () -> ProxyConfig.parse(new String[] {"-h"}, NO_ENV));
        assertThrows(HelpRequestedException.class, () -> ProxyConfig.parse(new String[] {"--help"}, NO_ENV));
    }

    @Test
    void invalidPort() {
        assertThrows(IllegalArgumentException.class, () -> ProxyConfig.parse(new String[] {"-p", "0"}, NO_ENV));
        assertThrows(IllegalArgumentException.class, () -> ProxyConfig.parse(new String[] {"-p", "70000"}, NO_ENV));
    }

    @Test
    void authRequiresBoth() {
        assertThrows(IllegalArgumentException.class, () -> ProxyConfig.parse(new String[] {"--user", "u"}, NO_ENV));
        assertThrows(IllegalArgumentException.class, () -> ProxyConfig.parse(new String[] {"--password", "p"}, NO_ENV));
    }

    @Test
    void unknownArgument() {
        assertThrows(IllegalArgumentException.class, () -> ProxyConfig.parse(new String[] {"--nope"}, NO_ENV));
    }

    @Test
    void missingValue() {
        assertThrows(IllegalArgumentException.class, () -> ProxyConfig.parse(new String[] {"-p"}, NO_ENV));
    }

    @Test
    void invalidInteger() {
        assertThrows(IllegalArgumentException.class, () -> ProxyConfig.parse(new String[] {"-p", "abc"}, NO_ENV));
    }

    @Test
    void envOverridesWhenNoCli() throws UnknownHostException {
        Function<String, String> env = k -> switch (k) {
            case "SOCKS5_PORT" -> "7777";
            case "SOCKS5_BIND" -> "10.0.0.1";
            default -> null;
        };
        ProxyConfig c = ProxyConfig.parse(new String[] {}, env);
        assertEquals(7777, c.port());
        assertEquals("10.0.0.1", c.bindAddress());
    }
}
