package top.nkbe.niagram.helpers;

/**
 * Pure JVM-testable policy helper for Android network online detection,
 * transport classification, network change significance, and DNS fallback rules.
 */
public final class NetworkConnectivityHelper {

    // Mirrors StatsController constants without pulling Android runtime dependencies into JVM tests.
    public static final int NETWORK_TYPE_MOBILE = 0;
    public static final int NETWORK_TYPE_WIFI = 1;
    public static final int NETWORK_TYPE_ROAMING = 2;

    // Mirrors NyaConfig.dnsType default constant.
    public static final int DNS_TYPE_DEFAULT = 0;

    private NetworkConnectivityHelper() {
    }

    /**
     * Evaluates whether active Android NetworkCapabilities represent an online connection.
     * Does not require NET_CAPABILITY_VALIDATED because captive-portal validation often fails
     * behind restrictive firewalls even when direct traffic or proxies work.
     */
    public static boolean isCapabilitiesOnline(
        boolean hasCapabilities,
        boolean hasInternetCapability,
        boolean notSuspended,
        boolean hasUsableTransport
    ) {
        if (!hasCapabilities || !notSuspended) {
            return false;
        }
        return hasInternetCapability || hasUsableTransport;
    }

    /**
     * Combines modern NetworkCapabilities with legacy NetworkInfo state for online checks.
     */
    public static boolean isNetworkOnlineWithFallback(
        boolean hasCapabilities,
        boolean capabilitiesOnline,
        boolean legacyConnectedOrAvailable
    ) {
        if (hasCapabilities) {
            return capabilitiesOnline || legacyConnectedOrAvailable;
        }
        return legacyConnectedOrAvailable;
    }

    /**
     * Determines Wi-Fi/Ethernet connectivity using NetworkCapabilities first, falling back to legacy flags.
     */
    public static boolean isWifiOrEthernet(
        boolean hasCapabilities,
        boolean hasWifiOrEthernetTransport,
        boolean notSuspended,
        boolean legacyWifiOrEthernetActive
    ) {
        if (hasCapabilities) {
            return hasWifiOrEthernetTransport && notSuspended;
        }
        return legacyWifiOrEthernetActive;
    }

    /**
     * Determines autodownload network type accounting for metered Wi-Fi and roaming.
     */
    public static int resolveAutodownloadNetworkType(
        boolean isWifiOrEthernet,
        boolean isMetered,
        boolean isRoaming
    ) {
        if (isWifiOrEthernet) {
            return isMetered ? NETWORK_TYPE_MOBILE : NETWORK_TYPE_WIFI;
        }
        if (isRoaming) {
            return NETWORK_TYPE_ROAMING;
        }
        return NETWORK_TYPE_MOBILE;
    }

    /**
     * Returns true when a ConnectivityManager callback reflects an actual network/transport/handle change
     * or connectivity recovery that native sockets must react to, rather than redundant capability chatter.
     */
    public static boolean isSignificantNetworkTransition(
        long lastNotifiedElapsedMs,
        boolean wasOnline,
        boolean isOnline,
        int prevNetworkType,
        int currentNetworkType,
        long prevNetworkHandle,
        long currentNetworkHandle
    ) {
        if (lastNotifiedElapsedMs < 0) {
            return true;
        }
        if (wasOnline != isOnline || prevNetworkType != currentNetworkType) {
            return true;
        }
        if (prevNetworkHandle != 0L && currentNetworkHandle != 0L && prevNetworkHandle != currentNetworkHandle) {
            return true;
        }
        return false;
    }

    /**
     * Returns true if host lookup should fall through to system DNS when DoH yields no addresses.
     */
    public static boolean shouldFallbackToSystemDns(int answerCount) {
        return answerCount <= 0;
    }
}
