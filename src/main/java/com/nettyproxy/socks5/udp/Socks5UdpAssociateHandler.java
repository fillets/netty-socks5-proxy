package com.nettyproxy.socks5.udp;

import com.nettyproxy.socks5.config.ProxyConfig;
import com.nettyproxy.socks5.util.ProxyUtils;
import io.netty.bootstrap.Bootstrap;
import io.netty.channel.*;
import io.netty.channel.socket.DatagramChannel;
import io.netty.channel.socket.nio.NioDatagramChannel;
import io.netty.handler.codec.socksx.v5.*;

import java.net.*;
import java.util.Collections;
import java.util.Enumeration;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Handles SOCKS5 UDP ASSOCIATE: binds a UDP relay port and keeps the TCP control channel open.
 */
public final class Socks5UdpAssociateHandler extends SimpleChannelInboundHandler<Socks5CommandRequest> {

    private static final Logger logger = Logger.getLogger(Socks5UdpAssociateHandler.class.getName());

    private final ProxyConfig config;

    public Socks5UdpAssociateHandler(ProxyConfig config) {
        this.config = config;
    }

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, Socks5CommandRequest request) throws Exception {
        if (request.type() != Socks5CommandType.UDP_ASSOCIATE) {
            ctx.writeAndFlush(new DefaultSocks5CommandResponse(
                    Socks5CommandStatus.COMMAND_UNSUPPORTED,
                    request.dstAddrType()));
            ProxyUtils.closeOnFlush(ctx.channel());
            return;
        }

        Channel tcp = ctx.channel();
        EventLoop loop = tcp.eventLoop();

        InetAddress bindAddr = bndInetAddress(tcp);
        Bootstrap db = new Bootstrap();
        db.group(loop)
                .channel(NioDatagramChannel.class)
                .option(ChannelOption.SO_REUSEADDR, true)
                .handler(new ChannelInitializer<DatagramChannel>() {
                    @Override
                    protected void initChannel(DatagramChannel ch) {
                        ch.pipeline().addLast(new Socks5UdpRelayHandler(config, request, ch));
                    }
                });

        ChannelFuture bindFut = db.bind(new InetSocketAddress(bindAddr, 0));
        bindFut.addListener((ChannelFutureListener) f -> {
            if (!f.isSuccess()) {
                logger.log(Level.FINE, "UDP relay bind failed", f.cause());
                tcp.writeAndFlush(new DefaultSocks5CommandResponse(
                        Socks5CommandStatus.FAILURE,
                        request.dstAddrType()));
                ProxyUtils.closeOnFlush(tcp);
                return;
            }
            DatagramChannel udp = (DatagramChannel) f.channel();
            DefaultSocks5CommandResponse resp = relaySuccessResponse(udp);
            tcp.writeAndFlush(resp).addListener((ChannelFutureListener) wf -> {
                if (!wf.isSuccess()) {
                    udp.close();
                    ProxyUtils.closeOnFlush(tcp);
                    return;
                }
                try {
                    stripPipelineExceptNothing(tcp);
                    tcp.pipeline().addLast(new UdpAssociateTcpLifecycleHandler(udp));
                } catch (Exception e) {
                    logger.log(Level.WARNING, "pipeline strip failed", e);
                    udp.close();
                    tcp.close();
                }
            });
        });
    }

    private static void stripPipelineExceptNothing(Channel tcp) {
        ChannelPipeline p = tcp.pipeline();
        ChannelHandlerContext first;
        while ((first = p.firstContext()) != null) {
            p.remove(first.handler());
        }
    }

    /**
     * BND address the client must send UDP to; avoid returning 0.0.0.0 when TCP is bound on all interfaces.
     */
    private static InetAddress bndInetAddress(Channel tcp) {
        InetSocketAddress local = (InetSocketAddress) tcp.localAddress();
        InetAddress a = local.getAddress();
        if (!a.isAnyLocalAddress()) {
            return a;
        }
        InetSocketAddress remote = (InetSocketAddress) tcp.remoteAddress();
        if (remote != null && remote.getAddress().isLoopbackAddress()) {
            return InetAddress.getLoopbackAddress();
        }
        try {
            Enumeration<NetworkInterface> en = NetworkInterface.getNetworkInterfaces();
            for (NetworkInterface nif : Collections.list(en)) {
                if (!nif.isUp() || nif.isLoopback()) {
                    continue;
                }
                for (InterfaceAddress ia : nif.getInterfaceAddresses()) {
                    InetAddress addr = ia.getAddress();
                    if (addr instanceof Inet4Address && !addr.isAnyLocalAddress()) {
                        return addr;
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return InetAddress.getLoopbackAddress();
    }

    private static DefaultSocks5CommandResponse relaySuccessResponse(DatagramChannel udp) {
        SocketAddress la = udp.localAddress();
        if (!(la instanceof InetSocketAddress isa)) {
            return new DefaultSocks5CommandResponse(
                    Socks5CommandStatus.SUCCESS,
                    Socks5AddressType.IPv4,
                    "0.0.0.0",
                    0);
        }
        InetAddress addr = isa.getAddress();
        if (addr instanceof Inet6Address inet6) {
            return new DefaultSocks5CommandResponse(
                    Socks5CommandStatus.SUCCESS,
                    Socks5AddressType.IPv6,
                    inet6.getHostAddress(),
                    isa.getPort());
        }
        return new DefaultSocks5CommandResponse(
                Socks5CommandStatus.SUCCESS,
                Socks5AddressType.IPv4,
                addr.getHostAddress(),
                isa.getPort());
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        ProxyUtils.closeOnFlush(ctx.channel());
    }
}
