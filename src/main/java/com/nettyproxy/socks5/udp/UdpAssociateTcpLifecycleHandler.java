package com.nettyproxy.socks5.udp;

import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.util.ReferenceCountUtil;

/**
 * Keeps the SOCKS5 UDP relay alive while the TCP control connection stays open (RFC 1928).
 * Discards any stray TCP application data.
 */
final class UdpAssociateTcpLifecycleHandler extends ChannelInboundHandlerAdapter {

    private final Channel udpChannel;

    UdpAssociateTcpLifecycleHandler(Channel udpChannel) {
        this.udpChannel = udpChannel;
    }

    @Override
    public void channelInactive(ChannelHandlerContext ctx) {
        if (udpChannel.isActive()) {
            udpChannel.close();
        }
    }

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) {
        ReferenceCountUtil.release(msg);
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        ctx.close();
    }
}
