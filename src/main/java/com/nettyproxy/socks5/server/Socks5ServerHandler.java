package com.nettyproxy.socks5.server;

import com.nettyproxy.socks5.config.ProxyConfig;
import com.nettyproxy.socks5.tcp.Socks5ConnectHandler;
import com.nettyproxy.socks5.udp.Socks5UdpAssociateHandler;
import com.nettyproxy.socks5.util.ProxyUtils;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.handler.codec.socksx.SocksMessage;
import io.netty.handler.codec.socksx.v5.*;

import java.util.logging.Level;
import java.util.logging.Logger;

final class Socks5ServerHandler extends SimpleChannelInboundHandler<SocksMessage> {

    private static final Logger logger = Logger.getLogger(Socks5ServerHandler.class.getName());

    private final ProxyConfig config;

    Socks5ServerHandler(ProxyConfig config) {
        this.config = config;
    }

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, SocksMessage msg) throws Exception {
        if (msg instanceof Socks5InitialRequest initial) {
            handleInitial(ctx, initial);
            return;
        }
        if (msg instanceof Socks5PasswordAuthRequest auth) {
            handlePasswordAuth(ctx, auth);
            return;
        }
        if (msg instanceof Socks5CommandRequest command) {
            handleCommand(ctx, command);
            return;
        }
        ctx.close();
    }

    private void handleInitial(ChannelHandlerContext ctx, Socks5InitialRequest request) {
        if (config.authEnabled()) {
            if (supportsMethod(request, Socks5AuthMethod.PASSWORD)) {
                ctx.pipeline().addFirst(new Socks5PasswordAuthRequestDecoder());
                ctx.write(new DefaultSocks5InitialResponse(Socks5AuthMethod.PASSWORD));
            } else {
                ctx.write(new DefaultSocks5InitialResponse(Socks5AuthMethod.UNACCEPTED));
                ctx.flush();
                ProxyUtils.closeOnFlush(ctx.channel());
            }
            return;
        }
        ctx.pipeline().addFirst(new Socks5CommandRequestDecoder());
        ctx.write(new DefaultSocks5InitialResponse(Socks5AuthMethod.NO_AUTH));
    }

    private void handlePasswordAuth(ChannelHandlerContext ctx, Socks5PasswordAuthRequest request) {
        if (!config.authEnabled()) {
            ctx.close();
            return;
        }
        boolean ok = config.username().equals(request.username()) && config.password().equals(request.password());
        if (ok) {
            ctx.pipeline().addFirst(new Socks5CommandRequestDecoder());
            ctx.write(new DefaultSocks5PasswordAuthResponse(Socks5PasswordAuthStatus.SUCCESS));
        } else {
            ctx.write(new DefaultSocks5PasswordAuthResponse(Socks5PasswordAuthStatus.FAILURE));
            ctx.flush();
            ProxyUtils.closeOnFlush(ctx.channel());
        }
    }

    private void handleCommand(ChannelHandlerContext ctx, Socks5CommandRequest request) {
        if (request.type() == Socks5CommandType.CONNECT) {
            ctx.pipeline().addLast(new Socks5ConnectHandler(config));
            ctx.pipeline().remove(this);
            ctx.fireChannelRead(request);
            return;
        }
        if (request.type() == Socks5CommandType.UDP_ASSOCIATE) {
            ctx.pipeline().addLast(new Socks5UdpAssociateHandler(config));
            ctx.pipeline().remove(this);
            ctx.fireChannelRead(request);
            return;
        }
        ctx.writeAndFlush(new DefaultSocks5CommandResponse(
                Socks5CommandStatus.COMMAND_UNSUPPORTED,
                request.dstAddrType()));
        ProxyUtils.closeOnFlush(ctx.channel());
    }

    private static boolean supportsMethod(Socks5InitialRequest request, Socks5AuthMethod method) {
        for (Object o : request.authMethods()) {
            if (method.equals(o)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void channelReadComplete(ChannelHandlerContext ctx) {
        ctx.flush();
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        logger.log(Level.FINE, "client error", cause);
        ProxyUtils.closeOnFlush(ctx.channel());
    }
}
