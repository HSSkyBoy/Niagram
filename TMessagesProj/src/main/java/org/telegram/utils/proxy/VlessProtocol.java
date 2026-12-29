package org.telegram.utils.proxy;

import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Arrays;

/**
 * Pure-Java wire codec for SOCKS5 (RFC 1928 CONNECT) and VLESS v0 TCP framing.
 */
public final class VlessProtocol {

    public static final byte VERSION = 0x00;
    public static final byte CMD_TCP = 0x01;

    public static final byte ADDR_IPV4 = 0x01;
    public static final byte ADDR_DOMAIN = 0x02;
    public static final byte ADDR_IPV6 = 0x03;

    private static final byte SOCKS5_VERSION = 0x05;
    private static final byte SOCKS5_CMD_CONNECT = 0x01;
    private static final byte SOCKS5_ATYP_IPV4 = 0x01;
    private static final byte SOCKS5_ATYP_DOMAIN = 0x03;
    private static final byte SOCKS5_ATYP_IPV6 = 0x04;

    private static final byte[] EMPTY_BYTES = new byte[0];

    private VlessProtocol() {
    }

    public static final class TargetAddress {
        public final byte vlessAddressType;
        public final byte[] addressBytes;
        public final int port;

        public TargetAddress(byte vlessAddressType, byte[] addressBytes, int port) {
            this.vlessAddressType = vlessAddressType;
            this.addressBytes = Arrays.copyOf(addressBytes, addressBytes.length);
            this.port = port;
        }
    }

    public static TargetAddress readSocks5Connect(InputStream in, OutputStream out) throws IOException {
        int ver = in.read();
        if (ver != SOCKS5_VERSION) {
            throw new IOException("Unsupported SOCKS version: " + ver);
        }
        int nMethods = in.read();
        if (nMethods < 0) {
            throw new EOFException("Unexpected EOF reading SOCKS5 methods");
        }
        byte[] methods = new byte[nMethods];
        readFully(in, methods, 0, nMethods);
        // Reply: no authentication required.
        out.write(new byte[]{SOCKS5_VERSION, 0x00});
        out.flush();

        byte[] header = new byte[4];
        readFully(in, header, 0, 4);
        if ((header[0] & 0xFF) != SOCKS5_VERSION) {
            throw new IOException("Invalid SOCKS5 request version: " + (header[0] & 0xFF));
        }
        int cmd = header[1] & 0xFF;
        if (cmd != SOCKS5_CMD_CONNECT) {
            sendSocks5Reply(out, (byte) 0x07);
            throw new IOException("Unsupported SOCKS5 command: " + cmd);
        }
        int atyp = header[3] & 0xFF;
        byte vlessType;
        byte[] addrBytes;
        if (atyp == SOCKS5_ATYP_IPV4) {
            vlessType = ADDR_IPV4;
            addrBytes = new byte[4];
            readFully(in, addrBytes, 0, 4);
        } else if (atyp == SOCKS5_ATYP_DOMAIN) {
            int len = in.read();
            if (len < 0) {
                throw new EOFException("Unexpected EOF reading SOCKS5 domain length");
            }
            vlessType = ADDR_DOMAIN;
            addrBytes = new byte[len];
            readFully(in, addrBytes, 0, len);
        } else if (atyp == SOCKS5_ATYP_IPV6) {
            vlessType = ADDR_IPV6;
            addrBytes = new byte[16];
            readFully(in, addrBytes, 0, 16);
        } else {
            sendSocks5Reply(out, (byte) 0x08);
            throw new IOException("Unsupported SOCKS5 address type: " + atyp);
        }
        byte[] portBytes = new byte[2];
        readFully(in, portBytes, 0, 2);
        int port = ((portBytes[0] & 0xFF) << 8) | (portBytes[1] & 0xFF);
        return new TargetAddress(vlessType, addrBytes, port);
    }

    public static void sendSocks5Reply(OutputStream out, byte replyCode) throws IOException {
        out.write(new byte[]{SOCKS5_VERSION, replyCode, 0x00, SOCKS5_ATYP_IPV4, 0, 0, 0, 0, 0, 0});
        out.flush();
    }

    public static byte[] encodeRequestHeader(byte[] uuidBytes, TargetAddress target) {
        if (uuidBytes == null || uuidBytes.length != 16) {
            throw new IllegalArgumentException("UUID must be 16 bytes");
        }
        int addrFieldSize = target.vlessAddressType == ADDR_DOMAIN
                ? 1 + target.addressBytes.length
                : target.addressBytes.length;
        byte[] out = new byte[1 + 16 + 1 + 1 + 2 + 1 + addrFieldSize];
        int p = 0;
        out[p++] = VERSION;
        System.arraycopy(uuidBytes, 0, out, p, 16);
        p += 16;
        out[p++] = 0x00; // addons length = 0
        out[p++] = CMD_TCP;
        out[p++] = (byte) ((target.port >>> 8) & 0xFF);
        out[p++] = (byte) (target.port & 0xFF);
        out[p++] = target.vlessAddressType;
        if (target.vlessAddressType == ADDR_DOMAIN) {
            out[p++] = (byte) (target.addressBytes.length & 0xFF);
        }
        System.arraycopy(target.addressBytes, 0, out, p, target.addressBytes.length);
        return out;
    }

    public static void readResponseHeader(InputStream in) throws IOException {
        byte[] hdr = new byte[2];
        readFully(in, hdr, 0, 2);
        if (hdr[0] != VERSION) {
            throw new IOException("Invalid VLESS response version: " + (hdr[0] & 0xFF));
        }
        int addonsLen = hdr[1] & 0xFF;
        if (addonsLen > 0) {
            byte[] addons = new byte[addonsLen];
            readFully(in, addons, 0, addonsLen);
        }
    }

    public static void readFully(InputStream in, byte[] buffer, int offset, int length) throws IOException {
        int remaining = length;
        int pos = offset;
        while (remaining > 0) {
            int read = in.read(buffer, pos, remaining);
            if (read < 0) {
                throw new EOFException("Unexpected EOF while reading " + length + " bytes");
            }
            pos += read;
            remaining -= read;
        }
    }

    /**
     * Stateful stripper for VLESS v0 response headers delivered across framed transports (e.g. WebSocket).
     */
    public static final class ResponseHeaderStripper {
        private static final int STATE_VERSION = 0;
        private static final int STATE_ADDONS_LEN = 1;
        private static final int STATE_ADDONS_BODY = 2;
        private static final int STATE_DONE = 3;

        private int state = STATE_VERSION;
        private int remainingAddons = 0;

        public byte[] feed(byte[] chunk) throws IOException {
            if (chunk == null || chunk.length == 0) {
                return EMPTY_BYTES;
            }
            if (state == STATE_DONE) {
                return chunk;
            }
            int idx = 0;
            while (idx < chunk.length && state != STATE_DONE) {
                if (state == STATE_VERSION) {
                    byte version = chunk[idx++];
                    if (version != VERSION) {
                        throw new IOException("Invalid VLESS response version: " + (version & 0xFF));
                    }
                    state = STATE_ADDONS_LEN;
                } else if (state == STATE_ADDONS_LEN) {
                    remainingAddons = chunk[idx++] & 0xFF;
                    state = remainingAddons == 0 ? STATE_DONE : STATE_ADDONS_BODY;
                } else if (state == STATE_ADDONS_BODY) {
                    int skip = Math.min(remainingAddons, chunk.length - idx);
                    idx += skip;
                    remainingAddons -= skip;
                    if (remainingAddons == 0) {
                        state = STATE_DONE;
                    }
                }
            }
            if (idx >= chunk.length) {
                return EMPTY_BYTES;
            }
            if (idx == 0) {
                return chunk;
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream(chunk.length - idx);
            out.write(chunk, idx, chunk.length - idx);
            return out.toByteArray();
        }
    }
}
