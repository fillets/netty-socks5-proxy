package com.nettyproxy.socks5;

import com.nettyproxy.socks5.config.HelpRequestedException;
import com.nettyproxy.socks5.config.ProxyConfig;
import com.nettyproxy.socks5.server.Socks5ServerInitializer;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelOption;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.nio.NioServerSocketChannel;

import java.net.InetSocketAddress;
import java.net.UnknownHostException;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class Socks5Proxy {

    private static final Logger logger = Logger.getLogger(Socks5Proxy.class.getName());

    public static void main(String[] args) {
        ProxyConfig config;
        try {
            config = ProxyConfig.parse(args);
        } catch (HelpRequestedException e) {
            ProxyConfig.printHelp();
            return;
        } catch (IllegalArgumentException | UnknownHostException e) {
            System.err.println(e.getMessage());
            System.exit(1);
            return;
        }

        EventLoopGroup bossGroup = new NioEventLoopGroup(1);
        EventLoopGroup workerGroup = new NioEventLoopGroup();
        try {
            ServerBootstrap bootstrap = new ServerBootstrap();
            bootstrap.group(bossGroup, workerGroup)
                    .channel(NioServerSocketChannel.class)
                    .childHandler(new Socks5ServerInitializer(config))
                    .childOption(ChannelOption.SO_KEEPALIVE, true)
                    .childOption(ChannelOption.TCP_NODELAY, true)
                    .option(ChannelOption.SO_BACKLOG, 128);

            InetSocketAddress bind = new InetSocketAddress(config.bindAddress(), config.port());
            ChannelFuture future = bootstrap.bind(bind).sync();
            logger.info("SOCKS5 listening on " + bind
                    + (config.authEnabled() ? " (auth enabled)" : " (no auth)"));

            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                bossGroup.shutdownGracefully();
                workerGroup.shutdownGracefully();
            }, "socks5-shutdown"));

            future.channel().closeFuture().sync();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            logger.log(Level.WARNING, "interrupted", e);
        } finally {
            bossGroup.shutdownGracefully();
            workerGroup.shutdownGracefully();
        }
    }
}
