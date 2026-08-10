package com.nettyproxy.socks5.udp;

import com.nettyproxy.socks5.config.ProxyConfig;
import io.netty.bootstrap.Bootstrap;
import io.netty.buffer.ByteBuf;
import io.netty.channel.*;
import io.netty.channel.socket.DatagramChannel;
import io.netty.channel.socket.DatagramPacket;
import io.netty.channel.socket.nio.NioDatagramChannel;
import io.netty.handler.codec.socksx.v5.Socks5CommandRequest;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Receives SOCKS5-framed UDP on the relay port; forwards payload to the target and wraps replies for the client.
 */
final class Socks5UdpRelayHandler extends SimpleChannelInboundHandler<DatagramPacket> {

    private static final Logger logger = Logger.getLogger(Socks5UdpRelayHandler.class.getName());

    private final ProxyConfig config;
    private final Socks5CommandRequest associate;
    private final DatagramChannel relayChannel;

    Socks5UdpRelayHandler(ProxyConfig config, Socks5CommandRequest associate, DatagramChannel relayChannel) {
        this.config = config;
        this.associate = associate;
        this.relayChannel = relayChannel;
    }

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, DatagramPacket packet) {
        InetSocketAddress sender = packet.sender();
        if (!acceptUdpClient(sender)) {
            return;
        }
        ByteBuf content = packet.content();
        Socks5UdpFraming.Parsed parsed = Socks5UdpFraming.tryParse(content.duplicate());
        if (parsed == null) {
            return;
        }

        EventLoop loop = ctx.channel().eventLoop();
        Bootstrap ub = new Bootstrap();
        ub.group(loop)
                .channel(NioDatagramChannel.class)
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, config.connectTimeoutMs())
                .handler(new ChannelInitializer<DatagramChannel>() {
                    @Override
                    protected void initChannel(DatagramChannel ch) {
                        ch.pipeline().addLast(new DownstreamUdpReplyHandler(relayChannel, sender));
                    }
                });

        ChannelFuture connectFut = ub.connect(parsed.dstHost, parsed.dstPort);
        connectFut.addListener((ChannelFutureListener) f -> {
            if (!f.isSuccess()) {
                parsed.payload.release();
                logger.log(Level.FINE, "UDP connect failed: {0}:{1}", new Object[] {parsed.dstHost, parsed.dstPort});
                return;
            }
            DatagramChannel out = (DatagramChannel) f.channel();
            out.writeAndFlush(parsed.payload).addListener((ChannelFutureListener) w -> {
                if (!w.isSuccess()) {
                    out.close();
                }
            });
        });
    }

    /**
     * RFC 1928: DST in UDP ASSOCIATE is the address the client will send datagrams from; 0.0.0.0:0 / ::0 means any.
     */
    private boolean acceptUdpClient(InetSocketAddress sender) {
        String dstHost = associate.dstAddr();
        int dstPort = associate.dstPort();
        if (isWildcard(dstHost, dstPort)) {
            return true;
        }
        try {
            InetAddress expected = InetAddress.getByName(dstHost);
            if (expected.isAnyLocalAddress()) {
                return dstPort == 0 || dstPort == sender.getPort();
            }
            if (expected.isLoopbackAddress()) {
                if (!sender.getAddress().isLoopbackAddress()) {
                    return false;
                }
                return dstPort == 0 || dstPort == sender.getPort();
            }
            if (!expected.equals(sender.getAddress())) {
                return false;
            }
            return dstPort == 0 || dstPort == sender.getPort();
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean isWildcard(String host, int port) {
        if (port != 0) {
            return false;
        }
        return "0.0.0.0".equals(host)
                || "::0".equals(host)
                || "::".equals(host)
                || "0:0:0:0:0:0:0:0".equals(host);
    }

    private static final class DownstreamUdpReplyHandler extends SimpleChannelInboundHandler<DatagramPacket> {

        private final DatagramChannel relayChannel;
        private final InetSocketAddress socksClient;

        DownstreamUdpReplyHandler(DatagramChannel relayChannel, InetSocketAddress socksClient) {
            this.relayChannel = relayChannel;
            this.socksClient = socksClient;
        }

        @Override
        protected void channelRead0(ChannelHandlerContext ctx, DatagramPacket msg) {
            ByteBuf wrapped = Socks5UdpFraming.encodeFrame(ctx.alloc(), msg.sender(), msg.content().retain());
            relayChannel.writeAndFlush(new DatagramPacket(wrapped, socksClient));
            ctx.close();
        }

        @Override
        public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
            logger.log(Level.FINE, "downstream UDP error", cause);
            ctx.close();
        }
    }
}
