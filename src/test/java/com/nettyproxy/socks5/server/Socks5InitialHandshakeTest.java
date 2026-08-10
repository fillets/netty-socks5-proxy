package com.nettyproxy.socks5.server;

import com.nettyproxy.socks5.config.ProxyConfig;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.handler.codec.socksx.v5.Socks5InitialRequestDecoder;
import io.netty.handler.codec.socksx.v5.Socks5ServerEncoder;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * Verifies SOCKS5 method negotiation (NO_AUTH) produces a valid initial response on the wire.
 */
class Socks5InitialHandshakeTest {

    @Test
    void noAuthMethodSelected() {
        ProxyConfig config = new ProxyConfig("0.0.0.0", 1080, 10_000, 0, null, null);
        EmbeddedChannel ch = new EmbeddedChannel(
                Socks5ServerEncoder.DEFAULT,
                new Socks5InitialRequestDecoder(),
                new Socks5ServerHandler(config));

        ByteBuf in = Unpooled.buffer();
        in.writeByte(0x05);
        in.writeByte(0x01);
        in.writeByte(0x00);

        ch.writeInbound(in);
        ch.pipeline().fireChannelReadComplete();

        ByteBuf out = ch.readOutbound();
        assertNotNull(out);
        try {
            assertEquals(5, out.readUnsignedByte(), "SOCKS version");
            assertEquals(0x00, out.readUnsignedByte(), "NO_AUTH selected");
        } finally {
            out.release();
        }

        ch.finish();
    }
}
