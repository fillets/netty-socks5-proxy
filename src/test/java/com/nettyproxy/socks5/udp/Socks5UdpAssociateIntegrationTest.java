package com.nettyproxy.socks5.udp;

import com.nettyproxy.socks5.config.ProxyConfig;
import com.nettyproxy.socks5.server.Socks5ServerInitializer;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.Channel;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * Binds a real SOCKS5 server and a UDP echo socket; verifies UDP ASSOCIATE relay end-to-end.
 */
class Socks5UdpAssociateIntegrationTest {

    @Test
    @Timeout(30)
    void udpAssociateRelaysDatagramToUdpEcho() throws Exception {
        DatagramSocket echoSocket = new DatagramSocket(0);
        int echoPort = echoSocket.getLocalPort();
        AtomicBoolean echoStop = new AtomicBoolean();

        Thread echoThread = new Thread(() -> runUdpEcho(echoSocket, echoStop), "socks5-test-udp-echo");
        echoThread.setDaemon(true);
        echoThread.start();

        ProxyConfig config = new ProxyConfig("127.0.0.1", 0, 10_000, 0, null, null);
        NioEventLoopGroup boss = new NioEventLoopGroup(1);
        NioEventLoopGroup worker = new NioEventLoopGroup();
        Channel serverChannel = null;
        try {
            ServerBootstrap boot = new ServerBootstrap();
            boot.group(boss, worker)
                    .channel(NioServerSocketChannel.class)
                    .childHandler(new Socks5ServerInitializer(config));

            serverChannel = boot.bind(new InetSocketAddress("127.0.0.1", 0)).sync().channel();
            int proxyTcpPort = ((InetSocketAddress) serverChannel.localAddress()).getPort();

            try (Socket tcp = new Socket()) {
                tcp.connect(new InetSocketAddress("127.0.0.1", proxyTcpPort), 10_000);
                tcp.setSoTimeout(10_000);
                doNoAuthHandshake(tcp.getOutputStream(), new DataInputStream(tcp.getInputStream()));
                InetSocketAddress relayUdp = doUdpAssociate(tcp.getOutputStream(), new DataInputStream(tcp.getInputStream()));

                byte[] socksPayload = buildSocks5UdpFrameIpv4(
                        InetAddress.getByName("127.0.0.1"), echoPort, "ping".getBytes(StandardCharsets.UTF_8));

                try (DatagramSocket clientUdp = new DatagramSocket()) {
                    clientUdp.setSoTimeout(10_000);
                    DatagramPacket out = new DatagramPacket(socksPayload, socksPayload.length, relayUdp.getAddress(), relayUdp.getPort());
                    clientUdp.send(out);

                    byte[] recvBuf = new byte[2048];
                    DatagramPacket in = new DatagramPacket(recvBuf, recvBuf.length);
                    clientUdp.receive(in);

                    ByteBuf wrapped = Unpooled.wrappedBuffer(in.getData(), in.getOffset(), in.getLength());
                    try {
                        Socks5UdpFraming.Parsed parsed = Socks5UdpFraming.tryParse(wrapped);
                        assertNotNull(parsed);
                        try {
                            byte[] body = new byte[parsed.payload.readableBytes()];
                            parsed.payload.readBytes(body);
                            assertArrayEquals("ping".getBytes(StandardCharsets.UTF_8), body);
                        } finally {
                            parsed.payload.release();
                        }
                    } finally {
                        wrapped.release();
                    }
                }
            }
        } finally {
            echoStop.set(true);
            echoSocket.close();
            echoThread.join(5_000);
            if (serverChannel != null) {
                serverChannel.close();
            }
            boss.shutdownGracefully().sync();
            worker.shutdownGracefully().sync();
        }
    }

    private static void runUdpEcho(DatagramSocket socket, AtomicBoolean stop) {
        byte[] buf = new byte[2048];
        while (!stop.get()) {
            try {
                socket.setSoTimeout(250);
                DatagramPacket p = new DatagramPacket(buf, buf.length);
                socket.receive(p);
                int n = p.getLength();
                byte[] copy = new byte[n];
                System.arraycopy(p.getData(), p.getOffset(), copy, 0, n);
                socket.send(new DatagramPacket(copy, n, p.getAddress(), p.getPort()));
            } catch (SocketTimeoutException e) {
                // keep polling stop
            } catch (SocketException e) {
                if (!stop.get()) {
                    throw new RuntimeException(e);
                }
                return;
            } catch (IOException e) {
                if (!stop.get()) {
                    throw new RuntimeException(e);
                }
                return;
            }
        }
    }

    private static void doNoAuthHandshake(OutputStream out, DataInputStream in) throws IOException {
        out.write(new byte[]{0x05, 0x01, 0x00});
        out.flush();
        assertEquals(0x05, in.readByte() & 0xff);
        assertEquals(0x00, in.readByte() & 0xff);
    }

    private static InetSocketAddress doUdpAssociate(OutputStream out, DataInputStream in) throws IOException {
        out.write(new byte[]{0x05, 0x03, 0x00, 0x01, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00});
        out.flush();
        return readSocks5CommandBind(in);
    }

    private static InetSocketAddress readSocks5CommandBind(DataInputStream in) throws IOException {
        int ver = in.readByte() & 0xff;
        if (ver != 5) {
            throw new IOException("unexpected SOCKS version: " + ver);
        }
        int rep = in.readByte() & 0xff;
        if (rep != 0) {
            throw new IOException("SOCKS5 command failed, rep=" + rep);
        }
        in.readByte();
        int atyp = in.readByte() & 0xff;
        InetAddress host = switch (atyp) {
            case 0x01 -> {
                byte[] b = new byte[4];
                in.readFully(b);
                yield InetAddress.getByAddress(b);
            }
            case 0x04 -> {
                byte[] b = new byte[16];
                in.readFully(b);
                yield InetAddress.getByAddress(b);
            }
            case 0x03 -> {
                int len = in.readByte() & 0xff;
                byte[] b = new byte[len];
                in.readFully(b);
                yield InetAddress.getByName(new String(b, StandardCharsets.US_ASCII));
            }
            default -> throw new IOException("unsupported ATYP: " + atyp);
        };
        int port = in.readUnsignedShort();
        return new InetSocketAddress(host, port);
    }

    private static byte[] buildSocks5UdpFrameIpv4(InetAddress dst, int dstPort, byte[] payload) {
        byte[] ip = dst.getAddress();
        if (ip.length != 4) {
            throw new IllegalArgumentException("IPv4 required");
        }
        ByteBuf b = Unpooled.buffer(4 + 1 + 1 + 4 + 2 + payload.length);
        try {
            b.writeShort(0);
            b.writeByte(0);
            b.writeByte(0x01);
            b.writeBytes(ip);
            b.writeShort(dstPort);
            b.writeBytes(payload);
            byte[] out = new byte[b.readableBytes()];
            b.readBytes(out);
            return out;
        } finally {
            b.release();
        }
    }
}
