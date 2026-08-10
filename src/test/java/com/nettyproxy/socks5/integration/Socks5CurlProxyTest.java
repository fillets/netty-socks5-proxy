package com.nettyproxy.socks5.integration;

import com.nettyproxy.socks5.config.ProxyConfig;
import com.nettyproxy.socks5.server.Socks5ServerInitializer;
import com.sun.net.httpserver.HttpServer;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.Channel;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Spawns the SOCKS5 server and runs {@code curl} with {@code --proxy socks5h://...} against a local HTTP echo.
 * Skips cleanly when {@code curl} is not installed.
 */
class Socks5CurlProxyTest {

    @BeforeAll
    static void requireCurl() {
        assumeTrue(curlAvailable(), "curl not on PATH (install curl or add to PATH)");
    }

    @Test
    @Timeout(60)
    void curlGetsLocalHttpThroughSocks5NoAuth() throws Exception {
        byte[] body = "socks5-ok".getBytes(StandardCharsets.UTF_8);
        HttpServer http = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        http.createContext("/", ex -> {
            try {
                ex.getResponseHeaders().add("Content-Type", "text/plain; charset=UTF-8");
                ex.sendResponseHeaders(200, body.length);
                ex.getResponseBody().write(body);
            } finally {
                ex.close();
            }
        });
        http.setExecutor(null);
        http.start();
        int httpPort = http.getAddress().getPort();

        NioEventLoopGroup boss = new NioEventLoopGroup(1);
        NioEventLoopGroup worker = new NioEventLoopGroup();
        Channel proxyChannel = null;
        try {
            ProxyConfig config = new ProxyConfig("127.0.0.1", 0, 15_000, 0, null, null);
            ServerBootstrap boot = new ServerBootstrap();
            boot.group(boss, worker)
                    .channel(NioServerSocketChannel.class)
                    .childHandler(new Socks5ServerInitializer(config));
            proxyChannel = boot.bind(new InetSocketAddress("127.0.0.1", 0)).sync().channel();
            int proxyPort = ((InetSocketAddress) proxyChannel.localAddress()).getPort();

            CurlResult r = runCurl(
                    "socks5h://127.0.0.1:" + proxyPort,
                    null,
                    "http://127.0.0.1:" + httpPort + "/");
            assertEquals(0, r.exitCode, "curl output:\n" + r.output);
            assertEquals("socks5-ok", r.output.trim());
        } finally {
            if (proxyChannel != null) {
                proxyChannel.close();
            }
            boss.shutdownGracefully().sync();
            worker.shutdownGracefully().sync();
            http.stop(0);
        }
    }

    @Test
    @Timeout(60)
    void curlGetsLocalHttpThroughSocks5WithPasswordAuth() throws Exception {
        byte[] body = "auth-ok".getBytes(StandardCharsets.UTF_8);
        HttpServer http = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        http.createContext("/", ex -> {
            try {
                ex.getResponseHeaders().add("Content-Type", "text/plain; charset=UTF-8");
                ex.sendResponseHeaders(200, body.length);
                ex.getResponseBody().write(body);
            } finally {
                ex.close();
            }
        });
        http.setExecutor(null);
        http.start();
        int httpPort = http.getAddress().getPort();

        NioEventLoopGroup boss = new NioEventLoopGroup(1);
        NioEventLoopGroup worker = new NioEventLoopGroup();
        Channel proxyChannel = null;
        try {
            ProxyConfig config = new ProxyConfig("127.0.0.1", 0, 15_000, 0, "curluser", "curlpass");
            ServerBootstrap boot = new ServerBootstrap();
            boot.group(boss, worker)
                    .channel(NioServerSocketChannel.class)
                    .childHandler(new Socks5ServerInitializer(config));
            proxyChannel = boot.bind(new InetSocketAddress("127.0.0.1", 0)).sync().channel();
            int proxyPort = ((InetSocketAddress) proxyChannel.localAddress()).getPort();

            CurlResult r = runCurl(
                    "socks5h://127.0.0.1:" + proxyPort,
                    "curluser:curlpass",
                    "http://127.0.0.1:" + httpPort + "/");
            assertEquals(0, r.exitCode, "curl output:\n" + r.output);
            assertEquals("auth-ok", r.output.trim());
        } finally {
            if (proxyChannel != null) {
                proxyChannel.close();
            }
            boss.shutdownGracefully().sync();
            worker.shutdownGracefully().sync();
            http.stop(0);
        }
    }

    private static boolean curlAvailable() {
        ProcessBuilder pb = new ProcessBuilder("curl", "--version");
        pb.redirectErrorStream(true);
        try {
            Process p = pb.start();
            if (!p.waitFor(5, TimeUnit.SECONDS)) {
                p.destroyForcibly();
                return false;
            }
            return p.exitValue() == 0;
        } catch (IOException e) {
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    private static CurlResult runCurl(String proxyUrl, String proxyUserPass, String targetUrl) throws Exception {
        List<String> cmd = new ArrayList<>();
        cmd.add("curl");
        cmd.add("-s");
        cmd.add("-S");
        cmd.add("--fail");
        cmd.add("--max-time");
        cmd.add("25");
        cmd.add("--proxy");
        cmd.add(proxyUrl);
        if (proxyUserPass != null) {
            cmd.add("--proxy-user");
            cmd.add(proxyUserPass);
        }
        cmd.add(targetUrl);

        ProcessBuilder pb = new ProcessBuilder(cmd);
        pb.redirectErrorStream(true);
        Process p = pb.start();
        byte[] outBytes;
        try (InputStream in = p.getInputStream()) {
            outBytes = in.readAllBytes();
        }
        assertTrue(p.waitFor(40, TimeUnit.SECONDS), "curl timed out");
        String output = new String(outBytes, StandardCharsets.UTF_8);
        return new CurlResult(p.exitValue(), output);
    }

    private record CurlResult(int exitCode, String output) {}
}
