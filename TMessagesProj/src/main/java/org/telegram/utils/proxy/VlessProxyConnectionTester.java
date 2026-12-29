package org.telegram.utils.proxy;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.RequestTimeDelegate;

import java.util.ArrayDeque;

/**
 * Serialized latency tester for VLESS proxies using isolated temporary bridge servers.
 */
public final class VlessProxyConnectionTester {

    private static final long NATIVE_CHECK_TIMEOUT = 20_000;

    private static volatile VlessProxyConnectionTester instance;

    public static VlessProxyConnectionTester getInstance() {
        VlessProxyConnectionTester local = instance;
        if (local == null) {
            synchronized (VlessProxyConnectionTester.class) {
                local = instance;
                if (local == null) {
                    instance = local = new VlessProxyConnectionTester();
                }
            }
        }
        return local;
    }

    private static final class Request {
        final TestImplementation testImplementation;
        final ProxySettings settings;
        final RequestTimeDelegate delegate;
        volatile VlessProxyServer tempServer;

        Request(TestImplementation testImplementation, ProxySettings settings, RequestTimeDelegate delegate) {
            this.testImplementation = testImplementation;
            this.settings = settings;
            this.delegate = delegate;
        }
    }

    private final ArrayDeque<Request> queue = new ArrayDeque<>();
    private Request currentRequest;
    private Runnable nativeCheckTimeoutRunnable;

    private VlessProxyConnectionTester() {
    }

    public void checkProxy(
            ProxySettings settings,
            RequestTimeDelegate delegate,
            TestImplementation testImplementation
    ) {
        if (testImplementation == null
                || settings == null
                || settings.getType() != ProxySettings.Type.VLESS
                || !settings.isValid()
                || delegate == null) {
            if (delegate != null) {
                delegate.run(-1);
            }
            return;
        }

        AndroidUtilities.runOnUIThread(() -> {
            queue.addLast(new Request(testImplementation, settings, delegate));
            processNext();
        });
    }

    private void processNext() {
        if (currentRequest != null) {
            return;
        }
        currentRequest = queue.pollFirst();
        if (currentRequest == null) {
            return;
        }
        final Request request = currentRequest;
        Utilities.globalQueue.postRunnable(() -> {
            final VlessProxyServer server = VlessProxyTransport.startConnectionCheck(request.settings);
            AndroidUtilities.runOnUIThread(() -> {
                if (currentRequest != request) {
                    if (server != null) {
                        server.stop();
                    }
                    return;
                }
                if (server == null || !server.isRunning()) {
                    failCurrent(request);
                    return;
                }
                request.tempServer = server;
                nativeCheckTimeoutRunnable = () -> {
                    if (currentRequest != request) {
                        return;
                    }
                    nativeCheckTimeoutRunnable = null;
                    failCurrent(request);
                };
                AndroidUtilities.runOnUIThread(nativeCheckTimeoutRunnable, NATIVE_CHECK_TIMEOUT);
                request.testImplementation.doCheck(
                        request.settings,
                        server.getLocalPort(),
                        time -> AndroidUtilities.runOnUIThread(() -> onNativeCheckFinished(request, time))
                );
            });
        });
    }

    private void onNativeCheckFinished(Request request, long time) {
        if (currentRequest != request) {
            return;
        }
        cancelNativeCheckTimeout();
        stopServerQuietly(request);
        currentRequest = null;
        request.delegate.run(time);
        processNext();
    }

    private void failCurrent(Request request) {
        if (currentRequest != request) {
            return;
        }
        cancelNativeCheckTimeout();
        stopServerQuietly(request);
        currentRequest = null;
        request.delegate.run(-1);
        processNext();
    }

    private void stopServerQuietly(Request request) {
        VlessProxyServer server = request.tempServer;
        request.tempServer = null;
        if (server != null) {
            try {
                server.stop();
            } catch (Throwable ignore) {
            }
        }
    }

    private void cancelNativeCheckTimeout() {
        if (nativeCheckTimeoutRunnable != null) {
            AndroidUtilities.cancelRunOnUIThread(nativeCheckTimeoutRunnable);
            nativeCheckTimeoutRunnable = null;
        }
    }

    public interface TestImplementation {
        void doCheck(ProxySettings settings, int port, RequestTimeDelegate delegate);
    }
}
