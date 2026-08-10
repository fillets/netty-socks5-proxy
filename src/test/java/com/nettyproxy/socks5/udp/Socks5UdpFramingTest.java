package com.nettyproxy.socks5.udp;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufAllocator;
import io.netty.buffer.Unpooled;
import io.netty.buffer.UnpooledByteBufAllocator;
import io.netty.handler.codec.DecoderException;
import io.netty.util.CharsetUtil;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Unit tests for SOCKS5 UDP relay framing (RFC 1928).
 */
class Socks5UdpFramingTest {

    private static final ByteBufAllocator ALLOC = UnpooledByteBufAllocator.DEFAULT;

    @Test
    void tryParseIpv4AndPayload() {
        ByteBuf buf = Unpooled.buffer();
        buf.writeShort(0);
        buf.writeByte(0);
        buf.writeByte(0x01);
        buf.writeBytes(new byte[] {127, 0, 0, 1});
        buf.writeShort(5353);
        buf.writeBytes("hello".getBytes(StandardCharsets.UTF_8));

        Socks5UdpFraming.Parsed p = Socks5UdpFraming.tryParse(buf);
        assertNotNull(p);
        try {
            assertEquals("127.0.0.1", p.dstHost);
            assertEquals(5353, p.dstPort);
            assertEquals("hello", p.payload.toString(CharsetUtil.UTF_8));
        } finally {
            p.payload.release();
        }
        assertEquals(0, buf.readableBytes());
    }

    @Test
    void tryParseDomainAndPayload() {
        ByteBuf buf = Unpooled.buffer();
        buf.writeShort(0);
        buf.writeByte(0);
        buf.writeByte(0x03);
        buf.writeByte(9);
        buf.writeCharSequence("localhost", CharsetUtil.US_ASCII);
        buf.writeShort(12345);
        buf.writeByte(0xab);

        Socks5UdpFraming.Parsed p = Socks5UdpFraming.tryParse(buf);
        assertNotNull(p);
        try {
            assertEquals("localhost", p.dstHost);
            assertEquals(12345, p.dstPort);
            assertEquals(1, p.payload.readableBytes());
            assertEquals(0xab, p.payload.readUnsignedByte());
        } finally {
            p.payload.release();
        }
    }

    @Test
    void tryParseRejectsNonZeroRsv() {
        ByteBuf buf = Unpooled.buffer();
        buf.writeShort(1);
        buf.writeByte(0);
        buf.writeByte(0x01);
        assertNull(Socks5UdpFraming.tryParse(buf));
    }

    @Test
    void tryParseRejectsNonZeroFrag() {
        ByteBuf buf = Unpooled.buffer();
        buf.writeShort(0);
        buf.writeByte(1);
        buf.writeByte(0x01);
        assertNull(Socks5UdpFraming.tryParse(buf));
    }

    @Test
    void tryParseReturnsNullWhenTooShort() {
        ByteBuf buf = Unpooled.buffer();
        buf.writeShort(0);
        buf.writeByte(0);
        assertNull(Socks5UdpFraming.tryParse(buf));
    }

    @Test
    void encodeThenTryParseRoundTripIpv4() {
        ByteBuf payload = Unpooled.copiedBuffer("data", StandardCharsets.UTF_8);
        InetSocketAddress sender = new InetSocketAddress("192.0.2.1", 9999);
        ByteBuf frame = Socks5UdpFraming.encodeFrame(ALLOC, sender, payload);
        try {
            Socks5UdpFraming.Parsed p = Socks5UdpFraming.tryParse(frame);
            assertNotNull(p);
            try {
                assertEquals("192.0.2.1", p.dstHost);
                assertEquals(9999, p.dstPort);
                assertEquals("data", p.payload.toString(CharsetUtil.UTF_8));
            } finally {
                p.payload.release();
            }
            assertEquals(0, frame.readableBytes());
        } finally {
            frame.release();
        }
    }

    @Test
    void encodeReleasesPayloadOnUnsupportedAddress() {
        ByteBuf payload = Unpooled.buffer(1).writeByte(1);
        assertThrows(DecoderException.class, () ->
                Socks5UdpFraming.encodeFrame(ALLOC, InetSocketAddress.createUnresolved("x", 1), payload));
    }
}
