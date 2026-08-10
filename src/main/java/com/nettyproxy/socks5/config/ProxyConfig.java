package com.nettyproxy.socks5.config;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

/**
 * CLI / environment configuration for the SOCKS5 server.
 */
public final class ProxyConfig {

    private final String bindAddress;
    private final int port;
    private final int connectTimeoutMs;
    private final int idleReadSeconds;
    private final String username;
    private final String password;

    public ProxyConfig(
            String bindAddress,
            int port,
            int connectTimeoutMs,
            int idleReadSeconds,
            String username,
            String password) {
        this.bindAddress = bindAddress;
        this.port = port;
        this.connectTimeoutMs = connectTimeoutMs;
        this.idleReadSeconds = idleReadSeconds;
        this.username = username;
        this.password = password;
    }

    public String bindAddress() {
        return bindAddress;
    }

    public int port() {
        return port;
    }

    public int connectTimeoutMs() {
        return connectTimeoutMs;
    }

    public int idleReadSeconds() {
        return idleReadSeconds;
    }

    public String username() {
        return username;
    }

    public String password() {
        return password;
    }

    public boolean authEnabled() {
        return username != null && !username.isEmpty()
                && password != null && !password.isEmpty();
    }

    public static ProxyConfig parse(String[] args) throws UnknownHostException {
        return parse(args, System::getenv);
    }

    /**
     * @param env resolves environment variables (use {@code System::getenv} in production; stub in tests)
     */
    static ProxyConfig parse(String[] args, Function<String, String> env) throws UnknownHostException {
        Map<String, String> opts = new HashMap<>();
        for (int i = 0; i < args.length; i++) {
            String a = args[i];
            switch (a) {
                case "-h", "--help" -> {
                    throw new HelpRequestedException();
                }
                case "-p", "--port", "-b", "--bind", "--connect-timeout-ms", "--idle-read-seconds", "--user", "--password" -> {
                    if (i + 1 >= args.length) {
                        throw new IllegalArgumentException("Missing value for " + a);
                    }
                    opts.put(a, args[++i]);
                }
                default -> throw new IllegalArgumentException("Unknown argument: " + a);
            }
        }

        String bind = firstNonBlank(
                opts.get("--bind"),
                opts.get("-b"),
                env.apply("SOCKS5_BIND"),
                "0.0.0.0");
        int port = parseInt(
                firstNonBlank(opts.get("--port"), opts.get("-p"), env.apply("SOCKS5_PORT")),
                1080);
        int connectTimeoutMs = parseInt(
                firstNonBlank(opts.get("--connect-timeout-ms"), env.apply("SOCKS5_CONNECT_TIMEOUT_MS")),
                10_000);
        int idleReadSeconds = parseInt(
                firstNonBlank(opts.get("--idle-read-seconds"), env.apply("SOCKS5_IDLE_READ_SECONDS")),
                0);

        String user = firstNonBlank(opts.get("--user"), env.apply("SOCKS5_USER"));
        String pass = firstNonBlank(opts.get("--password"), env.apply("SOCKS5_PASSWORD"));

        if (user != null && pass == null || user == null && pass != null) {
            throw new IllegalArgumentException("Set both --user and --password (or neither) for authentication.");
        }

        InetAddress.getByName(bind);
        if (port < 1 || port > 65535) {
            throw new IllegalArgumentException("Invalid port: " + port);
        }
        if (connectTimeoutMs < 0) {
            throw new IllegalArgumentException("connect-timeout-ms must be >= 0");
        }
        if (idleReadSeconds < 0) {
            throw new IllegalArgumentException("idle-read-seconds must be >= 0");
        }

        return new ProxyConfig(bind, port, connectTimeoutMs, idleReadSeconds, user, pass);
    }

    public static void printHelp() {
        System.out.println("""
                SOCKS5 proxy (Netty) — TCP CONNECT + UDP ASSOCIATE (RFC 1928); BIND not supported.

                Usage: java -jar ... [options]

                Options:
                  -b, --bind ADDR              Bind address (default: 0.0.0.0, env: SOCKS5_BIND)
                  -p, --port PORT              Listen port (default: 1080, env: SOCKS5_PORT)
                  --connect-timeout-ms MS      Outbound connect timeout (default: 10000)
                  --idle-read-seconds N        Close if no inbound read for N seconds (0 = off)
                  --user USER                  Username (optional; env: SOCKS5_USER)
                  --password PASS              Password (optional; env: SOCKS5_PASSWORD)
                  -h, --help                   Show this help
                """);
    }

    private static String firstNonBlank(String... values) {
        if (values == null) {
            return null;
        }
        for (String v : values) {
            if (v != null && !v.isBlank()) {
                return v.trim();
            }
        }
        return null;
    }

    private static int parseInt(String raw, int defaultValue) {
        if (raw == null || raw.isBlank()) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid integer: " + raw);
        }
    }
}
