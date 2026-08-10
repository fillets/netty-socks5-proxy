package com.nettyproxy.socks5.udp;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufAllocator;
import io.netty.handler.codec.DecoderException;
import io.netty.handler.codec.socksx.v5.Socks5AddressEncoder;
import io.netty.handler.codec.socksx.v5.Socks5AddressType;
import io.netty.util.CharsetUtil;

import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;

/**
 * SOCKS5 UDP relay header (RFC 1928): RSV(2) + FRAG(1) + ATYP + DST.ADDR + DST.PORT + DATA.
 */
final class Socks5UdpFraming {

    private Socks5UdpFraming() {}

    static final class Parsed {
        final String dstHost;
        final int dstPort;
        final ByteBuf payload;

        Parsed(String dstHost, int dstPort, ByteBuf payload) {
            this.dstHost = dstHost;
            this.dstPort = dstPort;
            this.payload = payload;
        }
    }

    /**
     * Parses from {@code buf}, advancing its reader index. On failure returns null (buf may be partially read).
     */
    static Parsed tryParse(ByteBuf buf) {
        if (buf.readableBytes() < 4) {
            return null;
        }
        int rsv = buf.readUnsignedShort();
        if (rsv != 0) {
            return null;
        }
        byte frag = buf.readByte();
        if (frag != 0) {
            return null;
        }
        byte atypVal = buf.readByte();
        Socks5AddressType atyp = Socks5AddressType.valueOf(atypVal);
        String host;
        if (atyp == Socks5AddressType.IPv4) {
            if (buf.readableBytes() < 4 + 2) {
                return null;
            }
            byte[] b = new byte[4];
            buf.readBytes(b);
            host = String.format("%d.%d.%d.%d", b[0] & 0xff, b[1] & 0xff, b[2] & 0xff, b[3] & 0xff);
        } else if (atyp == Socks5AddressType.IPv6) {
            if (buf.readableBytes() < 16 + 2) {
                return null;
            }
            byte[] b = new byte[16];
            buf.readBytes(b);
            try {
                host = InetAddress.getByAddress(b).getHostAddress();
            } catch (Exception e) {
                return null;
            }
        } else if (atyp == Socks5AddressType.DOMAIN) {
            if (buf.readableBytes() < 1) {
                return null;
            }
            int len = buf.readUnsignedByte();
            if (buf.readableBytes() < len + 2) {
                return null;
            }
            host = buf.readCharSequence(len, CharsetUtil.US_ASCII).toString();
        } else {
            return null;
        }
        if (buf.readableBytes() < 2) {
            return null;
        }
        int port = buf.readUnsignedShort();
        ByteBuf payload = buf.readRetainedSlice(buf.readableBytes());
        return new Parsed(host, port, payload);
    }

    /**
     * Builds a full SOCKS5 UDP frame (header + payload). Caller must release returned buffer.
     */
    static ByteBuf encodeFrame(ByteBufAllocator alloc, InetSocketAddress replySender, ByteBuf payload) {
        InetAddress addr = replySender.getAddress();
        int port = replySender.getPort();
        Socks5AddressType atyp;
        String hostStr;
        if (addr instanceof Inet4Address) {
            atyp = Socks5AddressType.IPv4;
            hostStr = addr.getHostAddress();
        } else if (addr instanceof Inet6Address) {
            atyp = Socks5AddressType.IPv6;
            hostStr = addr.getHostAddress();
        } else {
            payload.release();
            throw new DecoderException("unsupported reply address type");
        }
        int addrFieldLen = atyp == Socks5AddressType.IPv4 ? 4 : 16;
        ByteBuf header = alloc.buffer(4 + 1 + addrFieldLen + 2);
        header.writeShort(0);
        header.writeByte(0);
        header.writeByte(atyp.byteValue());
        try {
            Socks5AddressEncoder.DEFAULT.encodeAddress(atyp, hostStr, header);
        } catch (Exception e) {
            header.release();
            payload.release();
            throw new DecoderException(e);
        }
        header.writeShort(port);
        int n = payload.readableBytes();
        ByteBuf out = alloc.buffer(header.readableBytes() + n);
        out.writeBytes(header);
        header.release();
        out.writeBytes(payload, payload.readerIndex(), n);
        payload.release();
        return out;
    }
}
