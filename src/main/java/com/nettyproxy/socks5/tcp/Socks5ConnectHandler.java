package com.nettyproxy.socks5.tcp;

import com.nettyproxy.socks5.config.ProxyConfig;
import com.nettyproxy.socks5.util.ProxyUtils;
import io.netty.bootstrap.Bootstrap;
import io.netty.channel.*;
import io.netty.channel.socket.nio.NioSocketChannel;
import io.netty.handler.codec.socksx.v5.*;
import io.netty.util.concurrent.FutureListener;
import io.netty.util.concurrent.Promise;

import java.net.*;

public final class Socks5ConnectHandler extends SimpleChannelInboundHandler<Socks5CommandRequest> {

    private final ProxyConfig config;
    private final Bootstrap bootstrap = new Bootstrap();

    public Socks5ConnectHandler(ProxyConfig config) {
        this.config = config;
    }

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, Socks5CommandRequest request) throws Exception {
        if (request.type() != Socks5CommandType.CONNECT) {
            ctx.writeAndFlush(new DefaultSocks5CommandResponse(
                    Socks5CommandStatus.COMMAND_UNSUPPORTED,
                    request.dstAddrType()));
            ProxyUtils.closeOnFlush(ctx.channel());
            return;
        }

        final Channel inboundChannel = ctx.channel();
        Promise<Channel> promise = ctx.executor().newPromise();
        promise.addListener((FutureListener<Channel>) future -> {
            if (future.isSuccess()) {
                Channel outboundChannel = future.getNow();
                DefaultSocks5CommandResponse response = successResponse(outboundChannel);
                ChannelFuture responseFuture = inboundChannel.writeAndFlush(response);
                responseFuture.addListener((ChannelFutureListener) channelFuture -> {
                    if (!channelFuture.isSuccess()) {
                        ProxyUtils.closeOnFlush(inboundChannel);
                        ProxyUtils.closeOnFlush(outboundChannel);
                        return;
                    }
                    ctx.pipeline().remove(Socks5ConnectHandler.this);
                    outboundChannel.pipeline().addLast(new RelayHandler(inboundChannel));
                    ctx.pipeline().addLast(new RelayHandler(outboundChannel));
                });
            } else {
                Throwable cause = future.cause();
                inboundChannel.writeAndFlush(new DefaultSocks5CommandResponse(
                        statusFor(cause),
                        request.dstAddrType()));
                ProxyUtils.closeOnFlush(inboundChannel);
            }
        });

        bootstrap.group(inboundChannel.eventLoop())
                .channel(NioSocketChannel.class)
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, config.connectTimeoutMs())
                .option(ChannelOption.SO_KEEPALIVE, true)
                .option(ChannelOption.TCP_NODELAY, true)
                .handler(new DirectClientHandler(promise));

        bootstrap.connect(request.dstAddr(), request.dstPort()).addListener((ChannelFutureListener) future -> {
            if (!future.isSuccess()) {
                Throwable cause = future.cause();
                inboundChannel.writeAndFlush(new DefaultSocks5CommandResponse(
                        statusFor(cause),
                        request.dstAddrType()));
                ProxyUtils.closeOnFlush(inboundChannel);
            }
        });
    }

    private static DefaultSocks5CommandResponse successResponse(Channel outboundChannel) {
        SocketAddress la = outboundChannel.localAddress();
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

    private static Socks5CommandStatus statusFor(Throwable cause) {
        if (cause instanceof ConnectException) {
            return Socks5CommandStatus.CONNECTION_REFUSED;
        }
        if (cause instanceof UnknownHostException) {
            return Socks5CommandStatus.HOST_UNREACHABLE;
        }
        if (cause instanceof SocketTimeoutException) {
            return Socks5CommandStatus.TTL_EXPIRED;
        }
        return Socks5CommandStatus.FAILURE;
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        ProxyUtils.closeOnFlush(ctx.channel());
    }
}
