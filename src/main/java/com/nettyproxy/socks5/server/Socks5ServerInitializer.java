package com.nettyproxy.socks5.server;

import com.nettyproxy.socks5.config.ProxyConfig;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.socket.SocketChannel;
import io.netty.handler.codec.socksx.v5.Socks5InitialRequestDecoder;
import io.netty.handler.codec.socksx.v5.Socks5ServerEncoder;
import io.netty.handler.timeout.ReadTimeoutHandler;

public final class Socks5ServerInitializer extends ChannelInitializer<SocketChannel> {

    private final ProxyConfig config;

    public Socks5ServerInitializer(ProxyConfig config) {
        this.config = config;
    }

    @Override
    protected void initChannel(SocketChannel ch) {
        if (config.idleReadSeconds() > 0) {
            ch.pipeline().addLast(new ReadTimeoutHandler(config.idleReadSeconds()));
        }
        ch.pipeline()
                .addLast(Socks5ServerEncoder.DEFAULT)
                .addLast(new Socks5InitialRequestDecoder())
                .addLast(new Socks5ServerHandler(config));
    }
}
