package org.telegram.utils.proxy;

import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import javax.net.ssl.SNIHostName;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;

import okhttp3.Dns;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;
import okio.ByteString;

/**
 * Pure-Java local loopback SOCKS5-to-VLESS v0 bridge supporting TCP, WebSocket (OkHttp),
 * and HTTPUpgrade transports over plain TCP or TLS.
 */
public final class VlessProxyServer {

    private static final int CONNECT_TIMEOUT_MS = 10_000;
    private static final int HANDSHAKE_TIMEOUT_MS = 10_000;
    private static final int WS_FIRST_PAYLOAD_WAIT_MS = 50;
    private static final int MAX_HTTP_HEADER_BYTES = 16 * 1024;
    private static final int RELAY_BUFFER_SIZE = 32 * 1024;
    private static final long WS_BACKPRESSURE_LIMIT_BYTES = 2L * 1024 * 1024;

    private static final AtomicInteger THREAD_COUNTER = new AtomicInteger(1);

    private final VlessConfig config;
    private final ServerSocket serverSocket;
    private final ExecutorService executor;
    private final Set<Closeable> activeResources = Collections.newSetFromMap(new ConcurrentHashMap<>());
    private final Set<WebSocket> activeWebSockets = Collections.newSetFromMap(new ConcurrentHashMap<>());
    private final OkHttpClient wsClient;
    private volatile boolean running;

    public VlessProxyServer(VlessConfig config) throws IOException {
        if (config == null) {
            throw new IllegalArgumentException("VlessConfig is null");
        }
        this.config = config;
        this.serverSocket = new ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"));
        this.executor = Executors.newCachedThreadPool(r -> {
            Thread t = new Thread(r, "vless-bridge-" + THREAD_COUNTER.getAndIncrement());
            t.setDaemon(true);
            return t;
        });
        this.wsClient = config.transport == VlessConfig.Transport.WS ? buildWsClient(config) : null;
        this.running = true;
        this.executor.execute(this::acceptLoop);
    }

    public int getLocalPort() {
        return serverSocket.getLocalPort();
    }

    public boolean isRunning() {
        return running && !serverSocket.isClosed();
    }

    public VlessConfig getConfig() {
        return config;
    }

    public void stop() {
        running = false;
        closeQuietly(serverSocket);
        for (WebSocket ws : activeWebSockets) {
            try {
                ws.cancel();
            } catch (Throwable ignore) {
            }
        }
        activeWebSockets.clear();
        for (Closeable resource : activeResources) {
            closeQuietly(resource);
        }
        activeResources.clear();
        executor.shutdownNow();
        if (wsClient != null) {
            try {
                wsClient.dispatcher().executorService().shutdownNow();
                wsClient.connectionPool().evictAll();
            } catch (Throwable ignore) {
            }
        }
    }

    private void acceptLoop() {
        while (running) {
            Socket client;
            try {
                client = serverSocket.accept();
            } catch (IOException e) {
                if (!running || serverSocket.isClosed()) {
                    break;
                }
                continue;
            }
            activeResources.add(client);
            try {
                executor.execute(() -> handleClient(client));
            } catch (Throwable t) {
                activeResources.remove(client);
                closeQuietly(client);
            }
        }
    }

    private void handleClient(Socket clientSocket) {
        final AtomicBoolean replied = new AtomicBoolean(false);
        try {
            clientSocket.setTcpNoDelay(true);
            clientSocket.setSoTimeout(HANDSHAKE_TIMEOUT_MS);
            InputStream clientIn = clientSocket.getInputStream();
            OutputStream clientOut = clientSocket.getOutputStream();
            OutputStream handshakeOut = new OutputStream() {
                private int written;

                @Override
                public void write(int b) throws IOException {
                    if (written < 3) {
                        written++;
                        if (written > 2) {
                            replied.set(true);
                        }
                    }
                    clientOut.write(b);
                }

                @Override
                public void write(byte[] b, int off, int len) throws IOException {
                    if (written < 3 && len > 0) {
                        if (len > 2 - written) {
                            replied.set(true);
                            written = 3;
                        } else {
                            written += len;
                        }
                    }
                    clientOut.write(b, off, len);
                }

                @Override
                public void flush() throws IOException {
                    clientOut.flush();
                }
            };

            VlessProtocol.TargetAddress target = VlessProtocol.readSocks5Connect(clientIn, handshakeOut);
            clientSocket.setSoTimeout(0);
            byte[] vlessHeader = VlessProtocol.encodeRequestHeader(config.uuidBytes, target);

            if (config.transport == VlessConfig.Transport.WS) {
                handleWebSocket(clientSocket, clientIn, clientOut, vlessHeader, replied);
            } else {
                handleStream(clientSocket, clientIn, clientOut, vlessHeader, config.transport == VlessConfig.Transport.HTTPUPGRADE, replied);
            }
        } catch (Throwable t) {
            try {
                if (!replied.get() && !clientSocket.isClosed()) {
                    VlessProtocol.sendSocks5Reply(clientSocket.getOutputStream(), (byte) 0x01);
                }
            } catch (Throwable ignore) {
            }
        } finally {
            activeResources.remove(clientSocket);
            closeQuietly(clientSocket);
        }
    }

    private void handleStream(
            Socket clientSocket,
            InputStream clientIn,
            OutputStream clientOut,
            byte[] vlessHeader,
            boolean httpUpgrade,
            AtomicBoolean replied
    ) throws IOException {
        Socket upstream = null;
        try {
            upstream = openUpstreamStreamSocket(httpUpgrade);
            activeResources.add(upstream);

            InputStream upIn = upstream.getInputStream();
            OutputStream upOut = upstream.getOutputStream();

            if (httpUpgrade) {
                upstream.setSoTimeout(HANDSHAKE_TIMEOUT_MS);
                performHttpUpgradeHandshake(upIn, upOut);
                upstream.setSoTimeout(0);
            }

            upOut.write(vlessHeader);
            upOut.flush();

            replied.set(true);
            VlessProtocol.sendSocks5Reply(clientOut, (byte) 0x00);

            final Socket finalUpstream = upstream;
            final AtomicBoolean closed = new AtomicBoolean(false);
            final CountDownLatch done = new CountDownLatch(2);

            executor.execute(() -> {
                try {
                    byte[] buffer = new byte[RELAY_BUFFER_SIZE];
                    int read;
                    while ((read = clientIn.read(buffer)) != -1) {
                        upOut.write(buffer, 0, read);
                        upOut.flush();
                    }
                    if (!(finalUpstream instanceof SSLSocket)) {
                        try {
                            finalUpstream.shutdownOutput();
                        } catch (Throwable ignore) {
                        }
                    }
                } catch (Throwable ignore) {
                    if (closed.compareAndSet(false, true)) {
                        closeQuietly(finalUpstream);
                        closeQuietly(clientSocket);
                    }
                } finally {
                    done.countDown();
                }
            });

            try {
                VlessProtocol.readResponseHeader(upIn);
                byte[] buffer = new byte[RELAY_BUFFER_SIZE];
                int read;
                while ((read = upIn.read(buffer)) != -1) {
                    clientOut.write(buffer, 0, read);
                    clientOut.flush();
                }
            } catch (Throwable ignore) {
            } finally {
                if (closed.compareAndSet(false, true)) {
                    closeQuietly(finalUpstream);
                    closeQuietly(clientSocket);
                }
                done.countDown();
            }

            try {
                done.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        } finally {
            if (upstream != null) {
                activeResources.remove(upstream);
                closeQuietly(upstream);
            }
        }
    }

    private void performHttpUpgradeHandshake(InputStream upIn, OutputStream upOut) throws IOException {
        String hostHeader = buildHostHeaderValue(config);
        String request = "GET " + config.path + " HTTP/1.1\r\n"
                + "Host: " + hostHeader + "\r\n"
                + "Connection: Upgrade\r\n"
                + "Upgrade: websocket\r\n"
                + "User-Agent: Mozilla/5.0\r\n"
                + "\r\n";
        upOut.write(request.getBytes(StandardCharsets.US_ASCII));
        upOut.flush();

        ByteArrayOutputStream headerBuf = new ByteArrayOutputStream(512);
        int matched = 0;
        while (headerBuf.size() < MAX_HTTP_HEADER_BYTES) {
            int b = upIn.read();
            if (b < 0) {
                throw new IOException("EOF during HTTPUpgrade handshake");
            }
            headerBuf.write(b);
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
        if (matched != 4) {
            throw new IOException("HTTPUpgrade response headers too large");
        }
        String headers = new String(headerBuf.toByteArray(), StandardCharsets.ISO_8859_1);
        int lineEnd = headers.indexOf("\r\n");
        String statusLine = lineEnd >= 0 ? headers.substring(0, lineEnd) : headers;
        if (!isHttp101StatusLine(statusLine)) {
            throw new IOException("HTTPUpgrade rejected: " + statusLine);
        }
    }

    private static boolean isHttp101StatusLine(String statusLine) {
        if (statusLine.length() < 12 || !statusLine.startsWith("HTTP/1.")) {
            return false;
        }
        char minor = statusLine.charAt(7);
        if (minor != '0' && minor != '1') {
            return false;
        }
        if (!statusLine.startsWith(" 101", 8)) {
            return false;
        }
        return statusLine.length() == 12 || statusLine.charAt(12) == ' ';
    }

    private void handleWebSocket(
            Socket clientSocket,
            InputStream clientIn,
            OutputStream clientOut,
            byte[] vlessHeader,
            AtomicBoolean replied
    ) throws IOException {
        String scheme = config.security == VlessConfig.Security.TLS ? "wss" : "ws";
        String urlHost = config.security == VlessConfig.Security.TLS
                ? VlessConfig.formatHostForAuthority(config.getEffectiveSni())
                : VlessConfig.formatHostForAuthority(config.host);
        String url = scheme + "://" + urlHost + ":" + config.port + config.path;

        Request request = new Request.Builder()
                .url(url)
                .header("Host", buildHostHeaderValue(config))
                .header("User-Agent", "Mozilla/5.0")
                .build();

        final CountDownLatch openLatch = new CountDownLatch(1);
        final AtomicReference<Throwable> openError = new AtomicReference<>();
        final AtomicBoolean closed = new AtomicBoolean(false);
        final Object clientOutLock = new Object();
        final VlessProtocol.ResponseHeaderStripper stripper = new VlessProtocol.ResponseHeaderStripper();

        final WebSocket webSocket = wsClient.newWebSocket(request, new WebSocketListener() {
            @Override
            public void onOpen(WebSocket ws, Response response) {
                openLatch.countDown();
            }

            @Override
            public void onMessage(WebSocket ws, ByteString bytes) {
                try {
                    byte[] payload = stripper.feed(bytes.toByteArray());
                    if (payload.length > 0) {
                        synchronized (clientOutLock) {
                            clientOut.write(payload);
                            clientOut.flush();
                        }
                    }
                } catch (Throwable t) {
                    if (closed.compareAndSet(false, true)) {
                        ws.cancel();
                        closeQuietly(clientSocket);
                    }
                }
            }

            @Override
            public void onClosing(WebSocket ws, int code, String reason) {
                ws.close(code, reason);
            }

            @Override
            public void onClosed(WebSocket ws, int code, String reason) {
                if (closed.compareAndSet(false, true)) {
                    closeQuietly(clientSocket);
                }
            }

            @Override
            public void onFailure(WebSocket ws, Throwable t, Response response) {
                openError.compareAndSet(null, t);
                openLatch.countDown();
                if (closed.compareAndSet(false, true)) {
                    closeQuietly(clientSocket);
                }
            }
        });

        activeWebSockets.add(webSocket);
        try {
            boolean opened;
            try {
                opened = openLatch.await(CONNECT_TIMEOUT_MS, TimeUnit.MILLISECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException("Interrupted waiting for WebSocket open", e);
            }
            if (!opened || openError.get() != null) {
                Throwable err = openError.get();
                throw new IOException("WebSocket connect failed", err);
            }

            synchronized (clientOutLock) {
                replied.set(true);
                VlessProtocol.sendSocks5Reply(clientOut, (byte) 0x00);
            }

            // Coalesce VLESS request header with the initial client payload when available promptly.
            byte[] buffer = new byte[RELAY_BUFFER_SIZE];
            int firstRead = -1;
            try {
                clientSocket.setSoTimeout(WS_FIRST_PAYLOAD_WAIT_MS);
                firstRead = clientIn.read(buffer);
            } catch (SocketTimeoutException ignore) {
                firstRead = -2;
            } finally {
                clientSocket.setSoTimeout(0);
            }

            if (firstRead > 0) {
                byte[] combined = new byte[vlessHeader.length + firstRead];
                System.arraycopy(vlessHeader, 0, combined, 0, vlessHeader.length);
                System.arraycopy(buffer, 0, combined, vlessHeader.length, firstRead);
                if (!webSocket.send(ByteString.of(combined))) {
                    return;
                }
            } else if (firstRead == -2) {
                if (!webSocket.send(ByteString.of(vlessHeader))) {
                    return;
                }
            } else {
                // Client closed immediately after CONNECT.
                return;
            }

            int read;
            while (!closed.get() && (read = clientIn.read(buffer)) != -1) {
                while (!closed.get() && webSocket.queueSize() > WS_BACKPRESSURE_LIMIT_BYTES) {
                    try {
                        Thread.sleep(10);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        return;
                    }
                }
                if (!webSocket.send(ByteString.of(buffer, 0, read))) {
                    break;
                }
            }
        } finally {
            activeWebSockets.remove(webSocket);
            try {
                webSocket.close(1000, null);
            } catch (Throwable ignore) {
            }
            if (closed.compareAndSet(false, true)) {
                closeQuietly(clientSocket);
            }
        }
    }

    private Socket openUpstreamStreamSocket(boolean forceHttp11) throws IOException {
        Socket raw = new Socket(Proxy.NO_PROXY);
        raw.connect(new InetSocketAddress(config.host, config.port), CONNECT_TIMEOUT_MS);
        raw.setTcpNoDelay(true);
        if (config.security == VlessConfig.Security.NONE) {
            return raw;
        }
        try {
            SSLSocketFactory factory = createSslSocketFactory(config.allowInsecure);
            String effectiveSni = config.getEffectiveSni();
            SSLSocket ssl = (SSLSocket) factory.createSocket(raw, effectiveSni, config.port, true);
            ssl.setTcpNoDelay(true);
            ssl.setSoTimeout(HANDSHAKE_TIMEOUT_MS);

            SSLParameters params = ssl.getSSLParameters();
            if (!effectiveSni.isEmpty() && !isIpLiteral(effectiveSni)) {
                params.setServerNames(Collections.singletonList(new SNIHostName(effectiveSni)));
            }
            if (!config.allowInsecure) {
                params.setEndpointIdentificationAlgorithm("HTTPS");
            }
            try {
                if (forceHttp11) {
                    params.setApplicationProtocols(new String[]{"http/1.1"});
                } else if (!config.alpn.isEmpty()) {
                    params.setApplicationProtocols(config.alpn.toArray(new String[0]));
                }
            } catch (NoSuchMethodError | UnsupportedOperationException ignore) {
            }
            ssl.setSSLParameters(params);
            ssl.startHandshake();
            ssl.setSoTimeout(0);
            return ssl;
        } catch (IOException e) {
            closeQuietly(raw);
            throw e;
        }
    }

    private static OkHttpClient buildWsClient(final VlessConfig config) {
        OkHttpClient.Builder builder = new OkHttpClient.Builder()
                .proxy(Proxy.NO_PROXY)
                .connectTimeout(CONNECT_TIMEOUT_MS, TimeUnit.MILLISECONDS)
                .readTimeout(0, TimeUnit.MILLISECONDS)
                .writeTimeout(CONNECT_TIMEOUT_MS, TimeUnit.MILLISECONDS)
                .pingInterval(30, TimeUnit.SECONDS);

        if (config.security == VlessConfig.Security.TLS) {
            final String sniHost = config.getEffectiveSni().toLowerCase(Locale.ROOT);
            final String connectHost = config.host;
            if (!sniHost.equals(connectHost.toLowerCase(Locale.ROOT))) {
                // Resolve the URL/SNI hostname to the configured connect host (e.g. CDN IP + custom SNI).
                builder.dns(hostname -> {
                    if (hostname.equalsIgnoreCase(sniHost)) {
                        return Arrays.asList(InetAddress.getAllByName(connectHost));
                    }
                    return Dns.SYSTEM.lookup(hostname);
                });
            }
            if (config.allowInsecure) {
                try {
                    X509TrustManager trustAll = createTrustAllManager();
                    SSLContext ctx = SSLContext.getInstance("TLS");
                    ctx.init(null, new TrustManager[]{trustAll}, new SecureRandom());
                    builder.sslSocketFactory(ctx.getSocketFactory(), trustAll);
                    builder.hostnameVerifier((hostname, session) -> true);
                } catch (Exception ignore) {
                }
            }
        }
        return builder.build();
    }

    private static String buildHostHeaderValue(VlessConfig config) {
        if (!config.httpHost.isEmpty()) {
            return config.httpHost;
        }
        String base = config.getEffectiveHttpHost();
        boolean isDefaultPort = (config.security == VlessConfig.Security.TLS && config.port == 443)
                || (config.security == VlessConfig.Security.NONE && config.port == 80);
        if (!isDefaultPort && !hasExplicitPort(base)) {
            return base + ":" + config.port;
        }
        return base;
    }

    private static boolean hasExplicitPort(String authority) {
        if (authority.startsWith("[")) {
            int close = authority.indexOf(']');
            return close >= 0 && close + 1 < authority.length() && authority.charAt(close + 1) == ':';
        }
        int colon = authority.lastIndexOf(':');
        return colon > 0 && authority.indexOf(':') == colon;
    }

    private static SSLSocketFactory createSslSocketFactory(boolean allowInsecure) throws IOException {
        if (!allowInsecure) {
            return (SSLSocketFactory) SSLSocketFactory.getDefault();
        }
        try {
            SSLContext ctx = SSLContext.getInstance("TLS");
            ctx.init(null, new TrustManager[]{createTrustAllManager()}, new SecureRandom());
            return ctx.getSocketFactory();
        } catch (Exception e) {
            throw new IOException("Failed to initialize SSLContext", e);
        }
    }

    private static X509TrustManager createTrustAllManager() {
        return new X509TrustManager() {
            @Override
            public void checkClientTrusted(X509Certificate[] chain, String authType) {
            }

            @Override
            public void checkServerTrusted(X509Certificate[] chain, String authType) {
            }

            @Override
            public X509Certificate[] getAcceptedIssuers() {
                return new X509Certificate[0];
            }
        };
    }

    private static boolean isIpLiteral(String host) {
        if (host.indexOf(':') >= 0) {
            return true;
        }
        String[] parts = host.split("\\.", -1);
        if (parts.length != 4) {
            return false;
        }
        for (String part : parts) {
            if (part.isEmpty() || part.length() > 3) {
                return false;
            }
            int val = 0;
            for (int i = 0; i < part.length(); i++) {
                char c = part.charAt(i);
                if (c < '0' || c > '9') {
                    return false;
                }
                val = val * 10 + (c - '0');
            }
            if (val > 255) {
                return false;
            }
        }
        return true;
    }

    private static void closeQuietly(Closeable closeable) {
        if (closeable != null) {
            try {
                closeable.close();
            } catch (Throwable ignore) {
            }
        }
    }
}
