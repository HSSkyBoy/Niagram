package org.telegram.utils.proxy;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

public class VlessProxyTest {

    private static final String TEST_UUID = "123e4567-e89b-12d3-a456-426614174000";
    private static final String TEST_UUID_COMPACT = "123E4567E89B12D3A456426614174000";

    @Test
    public void parseUriSupportsBasicVariantsAndRoundTrips() {
        VlessConfig tcpNone = VlessConfig.parseUri("vless://" + TEST_UUID + "@example.com:8080#My%20Node");
        assertNotNull(tcpNone);
        assertEquals("example.com", tcpNone.host);
        assertEquals(8080, tcpNone.port);
        assertEquals(TEST_UUID, tcpNone.uuid);
        assertEquals(VlessConfig.Transport.TCP, tcpNone.transport);
        assertEquals(VlessConfig.Security.NONE, tcpNone.security);
        assertEquals("My Node", tcpNone.remark);

        VlessConfig tcpTls = VlessConfig.parseUri(
                "vless://" + TEST_UUID_COMPACT + "@[fd00::1]:443?type=raw&security=tls&sni=tls.example.com&alpn=h2,http/1.1&allowInsecure=1#IPv6"
        );
        assertNotNull(tcpTls);
        assertEquals("fd00::1", tcpTls.host);
        assertEquals(TEST_UUID, tcpTls.uuid);
        assertEquals(VlessConfig.Transport.TCP, tcpTls.transport);
        assertEquals(VlessConfig.Security.TLS, tcpTls.security);
        assertEquals("tls.example.com", tcpTls.sni);
        assertEquals(2, tcpTls.alpn.size());
        assertTrue(tcpTls.allowInsecure);
        assertEquals("IPv6", tcpTls.remark);

        String rebuilt = VlessConfig.buildLink(tcpTls.host, tcpTls.port, tcpTls.uuid, tcpTls.toCanonicalQuery(), tcpTls.remark);
        VlessConfig reparsed = VlessConfig.parseUri(rebuilt);
        assertNotNull(reparsed);
        assertEquals(tcpTls, reparsed);

        VlessConfig wsTls = VlessConfig.parseUri(
                "vless://" + TEST_UUID + "@1.2.3.4:443?type=ws&security=tls&host=cdn.example.com&path=%2Fws%3Fed%3D2048#WS%20CDN"
        );
        assertNotNull(wsTls);
        assertEquals(VlessConfig.Transport.WS, wsTls.transport);
        assertEquals(VlessConfig.Security.TLS, wsTls.security);
        assertEquals("cdn.example.com", wsTls.getEffectiveSni());
        assertEquals("cdn.example.com", wsTls.getEffectiveHttpHost());
        assertEquals("/ws?ed=2048", wsTls.path);

        VlessConfig upg = VlessConfig.parseUri(
                "vless://" + TEST_UUID + "@host.example.com:443?type=httpupgrade&security=tls&path=/upg"
        );
        assertNotNull(upg);
        assertEquals(VlessConfig.Transport.HTTPUPGRADE, upg.transport);
        assertEquals("/upg", upg.path);
    }

    @Test
    public void parseUriRejectsInvalidOrUnsupportedModes() {
        assertNull(VlessConfig.parseUri("vmess://something"));
        assertNull(VlessConfig.parseUri("vless://not-a-uuid@example.com:443"));
        assertNull(VlessConfig.parseUri("vless://" + TEST_UUID + "@example.com:0"));
        assertNull(VlessConfig.parseUri("vless://" + TEST_UUID + "@example.com:70000"));
        assertNull(VlessConfig.parseUri("vless://" + TEST_UUID + "@example.com:443?security=reality&pbk=abc"));
        assertNull(VlessConfig.parseUri("vless://" + TEST_UUID + "@example.com:443?flow=xtls-rprx-vision"));
        assertNull(VlessConfig.parseUri("vless://" + TEST_UUID + "@example.com:443?type=grpc&serviceName=foo"));
        assertNull(VlessConfig.parseUri("vless://" + TEST_UUID + "@example.com:443?type=xhttp&path=/x"));
        assertNull(VlessConfig.parseUri("vless://" + TEST_UUID + "@example.com:443?encryption=aes-128-gcm"));
        assertFalse(VlessConfig.isValidBasic("example.com", 443, TEST_UUID, "security=reality"));
    }

    @Test
    public void requestHeaderEncodingMatchesVlessWireFormat() {
        byte[] uuidBytes = VlessConfig.parseUuidBytes(TEST_UUID);
        assertNotNull(uuidBytes);

        byte[] ipv4 = VlessProtocol.encodeRequestHeader(uuidBytes, new VlessProtocol.TargetAddress(
                VlessProtocol.ADDR_IPV4, new byte[]{1, 2, 3, 4}, 443));
        assertEquals(0x00, ipv4[0]);
        assertEquals(0x00, ipv4[17]); // addons len
        assertEquals(0x01, ipv4[18]); // cmd TCP
        assertEquals((byte) 0x01, ipv4[19]);
        assertEquals((byte) 0xBB, ipv4[20]); // 443
        assertEquals(VlessProtocol.ADDR_IPV4, ipv4[21]);
        assertArrayEquals(new byte[]{1, 2, 3, 4}, new byte[]{ipv4[22], ipv4[23], ipv4[24], ipv4[25]});

        byte[] domainBytes = "telegram.org".getBytes(StandardCharsets.UTF_8);
        byte[] domain = VlessProtocol.encodeRequestHeader(uuidBytes, new VlessProtocol.TargetAddress(
                VlessProtocol.ADDR_DOMAIN, domainBytes, 80));
        assertEquals(VlessProtocol.ADDR_DOMAIN, domain[21]);
        assertEquals(domainBytes.length, domain[22]);
        assertEquals(23 + domainBytes.length, domain.length);

        byte[] ipv6Bytes = new byte[16];
        ipv6Bytes[15] = 1;
        byte[] ipv6 = VlessProtocol.encodeRequestHeader(uuidBytes, new VlessProtocol.TargetAddress(
                VlessProtocol.ADDR_IPV6, ipv6Bytes, 5222));
        assertEquals(VlessProtocol.ADDR_IPV6, ipv6[21]);
        assertEquals(22 + 16, ipv6.length);
    }

    @Test
    public void responseHeaderStripperHandlesSplitFramesAndAddons() throws Exception {
        VlessProtocol.ResponseHeaderStripper s1 = new VlessProtocol.ResponseHeaderStripper();
        byte[] out1 = s1.feed(new byte[]{0x00, 0x00, 'h', 'i'});
        assertArrayEquals(new byte[]{'h', 'i'}, out1);
        assertArrayEquals(new byte[]{'!'}, s1.feed(new byte[]{'!'}));

        VlessProtocol.ResponseHeaderStripper s2 = new VlessProtocol.ResponseHeaderStripper();
        assertEquals(0, s2.feed(new byte[]{0x00}).length);
        assertEquals(0, s2.feed(new byte[]{0x03, 0x0A, 0x0B}).length);
        assertArrayEquals(new byte[]{0x7F, 0x7E}, s2.feed(new byte[]{0x0C, 0x7F, 0x7E}));
    }

    @Test(expected = IOException.class)
    public void responseHeaderStripperRejectsBadVersion() throws Exception {
        new VlessProtocol.ResponseHeaderStripper().feed(new byte[]{0x01, 0x00});
    }

    @Test
    public void endToEndTcpEchoThroughVlessBridge() throws Exception {
        byte[] expectedUuid = VlessConfig.parseUuidBytes(TEST_UUID);
        AtomicReference<Throwable> serverError = new AtomicReference<>();
        CountDownLatch serverDone = new CountDownLatch(1);

        try (ServerSocket upstream = new ServerSocket(0, 10, InetAddress.getByName("127.0.0.1"))) {
            Thread serverThread = new Thread(() -> {
                try (Socket s = upstream.accept()) {
                    InputStream in = s.getInputStream();
                    OutputStream out = s.getOutputStream();
                    verifyVlessRequest(in, expectedUuid, "echo.test", 9001);
                    out.write(new byte[]{0x00, 0x00});
                    out.flush();
                    byte[] buf = new byte[128];
                    int n = in.read(buf);
                    if (n > 0) {
                        out.write(buf, 0, n);
                        out.flush();
                    }
                } catch (Throwable t) {
                    serverError.set(t);
                } finally {
                    serverDone.countDown();
                }
            });
            serverThread.setDaemon(true);
            serverThread.start();

            VlessConfig config = VlessConfig.fromParams("127.0.0.1", upstream.getLocalPort(), TEST_UUID, "type=tcp&security=none", "tcp-test");
            assertNotNull(config);
            VlessProxyServer bridge = new VlessProxyServer(config);
            try {
                byte[] echoed = sendThroughSocks5(bridge.getLocalPort(), "echo.test", 9001, "hello-vless-tcp".getBytes(StandardCharsets.UTF_8));
                assertArrayEquals("hello-vless-tcp".getBytes(StandardCharsets.UTF_8), echoed);
                assertTrue(serverDone.await(5, TimeUnit.SECONDS));
                assertNull(serverError.get());
            } finally {
                bridge.stop();
            }
        }
    }

    @Test
    public void endToEndHttpUpgradeEchoThroughVlessBridge() throws Exception {
        byte[] expectedUuid = VlessConfig.parseUuidBytes(TEST_UUID);
        AtomicReference<Throwable> serverError = new AtomicReference<>();
        CountDownLatch serverDone = new CountDownLatch(1);

        try (ServerSocket upstream = new ServerSocket(0, 10, InetAddress.getByName("127.0.0.1"))) {
            Thread serverThread = new Thread(() -> {
                try (Socket s = upstream.accept()) {
                    InputStream in = s.getInputStream();
                    OutputStream out = s.getOutputStream();
                    String headers = readHttpHeaders(in);
                    assertTrue("Missing GET /upg: " + headers, headers.startsWith("GET /upg HTTP/1.1\r\n"));
                    assertTrue("Missing Host: " + headers, headers.toLowerCase().contains("host: cdn.test"));
                    assertTrue("Missing Upgrade: " + headers, headers.toLowerCase().contains("upgrade: websocket"));
                    out.write("HTTP/1.1 101 Switching Protocols\r\nConnection: Upgrade\r\nUpgrade: websocket\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
                    out.flush();

                    verifyVlessRequest(in, expectedUuid, "echo.test", 9002);
                    out.write(new byte[]{0x00, 0x00});
                    out.flush();
                    byte[] buf = new byte[128];
                    int n = in.read(buf);
                    if (n > 0) {
                        out.write(buf, 0, n);
                        out.flush();
                    }
                } catch (Throwable t) {
                    serverError.set(t);
                } finally {
                    serverDone.countDown();
                }
            });
            serverThread.setDaemon(true);
            serverThread.start();

            VlessConfig config = VlessConfig.fromParams("127.0.0.1", upstream.getLocalPort(), TEST_UUID, "type=httpupgrade&security=none&host=cdn.test&path=/upg", "upg-test");
            assertNotNull(config);
            VlessProxyServer bridge = new VlessProxyServer(config);
            try {
                byte[] echoed = sendThroughSocks5(bridge.getLocalPort(), "echo.test", 9002, "hello-httpupgrade".getBytes(StandardCharsets.UTF_8));
                assertArrayEquals("hello-httpupgrade".getBytes(StandardCharsets.UTF_8), echoed);
                assertTrue(serverDone.await(5, TimeUnit.SECONDS));
                assertNull(serverError.get());
            } finally {
                bridge.stop();
            }
        }
    }

    @Test
    public void endToEndWebSocketEchoThroughVlessBridge() throws Exception {
        byte[] expectedUuid = VlessConfig.parseUuidBytes(TEST_UUID);
        AtomicReference<Throwable> serverError = new AtomicReference<>();
        CountDownLatch serverDone = new CountDownLatch(1);

        try (ServerSocket upstream = new ServerSocket(0, 10, InetAddress.getByName("127.0.0.1"))) {
            Thread serverThread = new Thread(() -> {
                try (Socket s = upstream.accept()) {
                    InputStream in = s.getInputStream();
                    OutputStream out = s.getOutputStream();
                    String headers = readHttpHeaders(in);
                    assertTrue("Missing WS path: " + headers, headers.startsWith("GET /ws?ed=2048 HTTP/1.1\r\n"));
                    String wsKey = extractHeader(headers, "Sec-WebSocket-Key");
                    assertNotNull("Missing Sec-WebSocket-Key", wsKey);
                    String accept = Base64.getEncoder().encodeToString(
                            MessageDigest.getInstance("SHA-1")
                                    .digest((wsKey + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").getBytes(StandardCharsets.US_ASCII))
                    );
                    String resp = "HTTP/1.1 101 Switching Protocols\r\n"
                            + "Upgrade: websocket\r\n"
                            + "Connection: Upgrade\r\n"
                            + "Sec-WebSocket-Accept: " + accept + "\r\n\r\n";
                    out.write(resp.getBytes(StandardCharsets.US_ASCII));
                    out.flush();

                    byte[] firstFrame = readMaskedWsBinaryFrame(in);
                    java.io.ByteArrayInputStream bais = new java.io.ByteArrayInputStream(firstFrame);
                    verifyVlessRequest(bais, expectedUuid, "echo.test", 9003);
                    byte[] payload = new byte[bais.available()];
                    if (payload.length > 0) {
                        VlessProtocol.readFully(bais, payload, 0, payload.length);
                    }
                    if (payload.length == 0) {
                        payload = readMaskedWsBinaryFrame(in);
                    }
                    byte[] responseFrame = new byte[2 + payload.length];
                    responseFrame[0] = 0x00;
                    responseFrame[1] = 0x00;
                    System.arraycopy(payload, 0, responseFrame, 2, payload.length);
                    writeUnmaskedWsBinaryFrame(out, responseFrame);
                    out.flush();
                } catch (Throwable t) {
                    serverError.set(t);
                } finally {
                    serverDone.countDown();
                }
            });
            serverThread.setDaemon(true);
            serverThread.start();

            VlessConfig config = VlessConfig.fromParams(
                    "127.0.0.1",
                    upstream.getLocalPort(),
                    TEST_UUID,
                    "type=ws&security=none&host=ws.test&path=%2Fws%3Fed%3D2048",
                    "ws-test"
            );
            assertNotNull(config);
            VlessProxyServer bridge = new VlessProxyServer(config);
            try {
                byte[] echoed = sendThroughSocks5(bridge.getLocalPort(), "echo.test", 9003, "hello-vless-ws".getBytes(StandardCharsets.UTF_8));
                assertArrayEquals("hello-vless-ws".getBytes(StandardCharsets.UTF_8), echoed);
                assertTrue(serverDone.await(5, TimeUnit.SECONDS));
                assertNull(serverError.get());
            } finally {
                bridge.stop();
            }
        }
    }

    private static byte[] sendThroughSocks5(int socksPort, String targetHost, int targetPort, byte[] payload) throws Exception {
        try (Socket socket = new Socket("127.0.0.1", socksPort)) {
            socket.setSoTimeout(5000);
            InputStream in = socket.getInputStream();
            OutputStream out = socket.getOutputStream();

            out.write(new byte[]{0x05, 0x01, 0x00});
            out.flush();
            byte[] methodReply = new byte[2];
            VlessProtocol.readFully(in, methodReply, 0, 2);
            assertEquals(0x05, methodReply[0]);
            assertEquals(0x00, methodReply[1]);

            byte[] hostBytes = targetHost.getBytes(StandardCharsets.UTF_8);
            ByteArrayOutputStream req = new ByteArrayOutputStream();
            req.write(0x05);
            req.write(0x01); // CONNECT
            req.write(0x00);
            req.write(0x03); // Domain
            req.write(hostBytes.length);
            req.write(hostBytes);
            req.write((targetPort >>> 8) & 0xFF);
            req.write(targetPort & 0xFF);
            out.write(req.toByteArray());
            out.flush();

            byte[] reply = new byte[10];
            VlessProtocol.readFully(in, reply, 0, 10);
            assertEquals(0x05, reply[0]);
            assertEquals(0x00, reply[1]);

            out.write(payload);
            out.flush();

            byte[] echoed = new byte[payload.length];
            VlessProtocol.readFully(in, echoed, 0, payload.length);
            return echoed;
        }
    }

    private static void verifyVlessRequest(InputStream in, byte[] expectedUuid, String expectedHost, int expectedPort) throws IOException {
        byte[] head = new byte[1 + 16 + 1 + 1 + 2 + 1];
        VlessProtocol.readFully(in, head, 0, head.length);
        assertEquals(0x00, head[0]);
        byte[] uuid = new byte[16];
        System.arraycopy(head, 1, uuid, 0, 16);
        assertArrayEquals(expectedUuid, uuid);
        assertEquals(0x00, head[17]); // addons len
        assertEquals(0x01, head[18]); // cmd TCP
        int port = ((head[19] & 0xFF) << 8) | (head[20] & 0xFF);
        assertEquals(expectedPort, port);
        assertEquals(VlessProtocol.ADDR_DOMAIN, head[21]);
        int len = in.read();
        byte[] hostBytes = new byte[len];
        VlessProtocol.readFully(in, hostBytes, 0, len);
        assertEquals(expectedHost, new String(hostBytes, StandardCharsets.UTF_8));
    }

    private static String readHttpHeaders(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int matched = 0;
        while (out.size() < 16 * 1024) {
            int b = in.read();
            if (b < 0) {
                throw new EOFException("EOF reading HTTP headers");
            }
            out.write(b);
            if ((matched == 0 || matched == 2) && b == '\r') {
                matched++;
            } else if ((matched == 1 || matched == 3) && b == '\n') {
                matched++;
                if (matched == 4) {
                    break;
                }
            } else {
                matched = b == '\r' ? 1 : 0;
            }
        }
        return new String(out.toByteArray(), StandardCharsets.ISO_8859_1);
    }

    private static String extractHeader(String headers, String name) {
        String lowerName = name.toLowerCase() + ":";
        for (String line : headers.split("\r\n")) {
            if (line.toLowerCase().startsWith(lowerName)) {
                return line.substring(lowerName.length()).trim();
            }
        }
        return null;
    }

    private static byte[] readMaskedWsBinaryFrame(InputStream in) throws IOException {
        int b0 = in.read();
        int b1 = in.read();
        if (b0 < 0 || b1 < 0) {
            throw new EOFException("EOF reading WS frame header");
        }
        assertEquals(0x02, b0 & 0x0F); // binary opcode
        boolean masked = (b1 & 0x80) != 0;
        int len = b1 & 0x7F;
        if (len == 126) {
            byte[] ext = new byte[2];
            VlessProtocol.readFully(in, ext, 0, 2);
            len = ((ext[0] & 0xFF) << 8) | (ext[1] & 0xFF);
        }
        byte[] mask = new byte[4];
        if (masked) {
            VlessProtocol.readFully(in, mask, 0, 4);
        }
        byte[] data = new byte[len];
        VlessProtocol.readFully(in, data, 0, len);
        if (masked) {
            for (int i = 0; i < data.length; i++) {
                data[i] ^= mask[i % 4];
            }
        }
        return data;
    }

    private static void writeUnmaskedWsBinaryFrame(OutputStream out, byte[] payload) throws IOException {
        out.write(0x82); // FIN + binary
        if (payload.length < 126) {
            out.write(payload.length);
        } else {
            out.write(126);
            out.write((payload.length >>> 8) & 0xFF);
            out.write(payload.length & 0xFF);
        }
        out.write(payload);
    }
}
