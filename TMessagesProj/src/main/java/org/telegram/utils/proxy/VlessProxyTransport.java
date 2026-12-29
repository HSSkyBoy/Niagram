package org.telegram.utils.proxy;

import org.telegram.messenger.FileLog;

/**
 * Process-wide lifecycle manager for the active local loopback VLESS bridge server.
 */
public final class VlessProxyTransport {

    private static VlessProxyServer activeServer;

    private VlessProxyTransport() {
    }

    public static synchronized int start(ProxySettings settings) {
        if (settings == null || settings.getType() != ProxySettings.Type.VLESS) {
            stop();
            return 0;
        }
        VlessConfig config = VlessConfig.fromParams(
                settings.getAddress(),
                settings.getPort(),
                settings.getUser(),
                settings.getSecret(),
                settings.getPassword()
        );
        if (config == null) {
            stop();
            return 0;
        }
        if (activeServer != null && activeServer.isRunning() && config.equals(activeServer.getConfig())) {
            return activeServer.getLocalPort();
        }
        stop();
        try {
            activeServer = new VlessProxyServer(config);
            int port = activeServer.getLocalPort();
            FileLog.d("VlessProxyTransport started on 127.0.0.1:" + port + " (" + config.transport.wireName + "/" + config.security.wireName + ")");
            return port;
        } catch (Throwable t) {
            FileLog.e("VlessProxyTransport failed to start", t);
            activeServer = null;
            return 0;
        }
    }

    public static synchronized void stop() {
        if (activeServer != null) {
            try {
                activeServer.stop();
            } catch (Throwable t) {
                FileLog.e("VlessProxyTransport failed to stop", t);
            }
            activeServer = null;
        }
    }

    public static synchronized int getActiveLocalPort() {
        if (activeServer != null && activeServer.isRunning()) {
            return activeServer.getLocalPort();
        }
        return 0;
    }

    public static VlessProxyServer startConnectionCheck(ProxySettings settings) {
        if (settings == null || settings.getType() != ProxySettings.Type.VLESS) {
            return null;
        }
        VlessConfig config = VlessConfig.fromParams(
                settings.getAddress(),
                settings.getPort(),
                settings.getUser(),
                settings.getSecret(),
                settings.getPassword()
        );
        if (config == null) {
            return null;
        }
        try {
            return new VlessProxyServer(config);
        } catch (Throwable t) {
            FileLog.e("VlessProxyTransport connection check start failed", t);
            return null;
        }
    }
}
