package top.nkbe.niagram.helpers;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.RouteInfo;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.text.TextUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.Components.PermissionRequest;
import org.telegram.ui.LaunchActivity;
import org.telegram.utils.proxy.ProxySettings;

import java.net.InetAddress;
import java.util.List;
import java.util.Locale;

/**
 * Handles Android 17 (API 37+) ACCESS_LOCAL_NETWORK runtime permission detection and prompting
 * for local network proxy configurations (IPv4 private/link-local/CGNAT, IPv6 ULA/link-local/mapped,
 * on-link active interface subnets, and LAN/split-DNS hostnames).
 */
public final class LocalNetworkPermissionHelper {

    public static final int ANDROID_17_API = 37;
    public static final String PERMISSION_ACCESS_LOCAL_NETWORK = Manifest.permission.ACCESS_LOCAL_NETWORK;
    private static final String PREF_KEY_REQUESTED = "local_network_perm_requested";

    private static volatile boolean requestInFlight = false;
    private static volatile boolean passivePromptedThisSession = false;
    private static volatile Boolean lastKnownGranted = null;

    private LocalNetworkPermissionHelper() {
    }

    /**
     * Normalizes a proxy host string by trimming whitespace, unwrapping IPv6 brackets,
     * removing IPv6 zone IDs (%...), and stripping a trailing hostname dot.
     */
    public static String normalizeHost(String rawHost) {
        if (rawHost == null) {
            return "";
        }
        String host = rawHost.trim();
        if (host.isEmpty()) {
            return "";
        }
        if (host.length() >= 2 && host.charAt(0) == '[' && host.charAt(host.length() - 1) == ']') {
            host = host.substring(1, host.length() - 1).trim();
        }
        int zoneIndex = host.indexOf('%');
        if (zoneIndex >= 0) {
            host = host.substring(0, zoneIndex).trim();
        }
        if (host.endsWith(".") && host.length() > 1) {
            host = host.substring(0, host.length() - 1);
        }
        return host;
    }

    /**
     * Parses an IPv4 or IPv6 literal strictly into raw network-order bytes without DNS lookup.
     * Returns null if the input is not a valid IP literal.
     */
    public static byte[] parseIpLiteralBytes(String rawHost) {
        String host = normalizeHost(rawHost);
        if (host.isEmpty()) {
            return null;
        }
        if (host.indexOf(':') >= 0) {
            return parseIpv6Literal(host);
        }
        return parseIpv4Literal(host);
    }

    private static byte[] parseIpv4Literal(String host) {
        String[] parts = host.split("\\.", -1);
        if (parts.length != 4) {
            return null;
        }
        byte[] out = new byte[4];
        for (int i = 0; i < 4; i++) {
            String part = parts[i];
            if (part.isEmpty() || part.length() > 3) {
                return null;
            }
            int value = 0;
            for (int j = 0; j < part.length(); j++) {
                char c = part.charAt(j);
                if (c < '0' || c > '9') {
                    return null;
                }
                value = value * 10 + (c - '0');
            }
            if (value > 255) {
                return null;
            }
            out[i] = (byte) value;
        }
        return out;
    }

    private static byte[] parseIpv6Literal(String host) {
        int doubleColon = host.indexOf("::");
        if (doubleColon >= 0 && host.indexOf("::", doubleColon + 2) >= 0) {
            return null;
        }

        String leftPart;
        String rightPart;
        boolean hasCompression = doubleColon >= 0;
        if (hasCompression) {
            leftPart = host.substring(0, doubleColon);
            rightPart = host.substring(doubleColon + 2);
        } else {
            leftPart = host;
            rightPart = "";
        }

        int[] leftGroups = new int[8];
        int leftCount = 0;
        if (!leftPart.isEmpty()) {
            leftCount = parseIpv6Side(leftPart, leftGroups, 0, !hasCompression);
            if (leftCount < 0) {
                return null;
            }
        }

        int[] rightGroups = new int[8];
        int rightCount = 0;
        if (!rightPart.isEmpty()) {
            rightCount = parseIpv6Side(rightPart, rightGroups, 0, true);
            if (rightCount < 0) {
                return null;
            }
        }

        int totalGroups = leftCount + rightCount;
        if (hasCompression) {
            if (totalGroups >= 8) {
                return null;
            }
        } else if (totalGroups != 8) {
            return null;
        }

        byte[] out = new byte[16];
        int outIndex = 0;
        for (int i = 0; i < leftCount; i++) {
            out[outIndex++] = (byte) ((leftGroups[i] >>> 8) & 0xFF);
            out[outIndex++] = (byte) (leftGroups[i] & 0xFF);
        }
        int zeroGroups = 8 - totalGroups;
        outIndex += zeroGroups * 2;
        for (int i = 0; i < rightCount; i++) {
            out[outIndex++] = (byte) ((rightGroups[i] >>> 8) & 0xFF);
            out[outIndex++] = (byte) (rightGroups[i] & 0xFF);
        }
        return out;
    }

    private static int parseIpv6Side(String segment, int[] out, int startOffset, boolean allowTrailingIpv4) {
        String[] tokens = segment.split(":", -1);
        int count = startOffset;
        for (int i = 0; i < tokens.length; i++) {
            String token = tokens[i];
            if (token.isEmpty()) {
                return -1;
            }
            if (token.indexOf('.') >= 0) {
                if (!allowTrailingIpv4 || i != tokens.length - 1 || count + 2 > out.length) {
                    return -1;
                }
                byte[] ipv4 = parseIpv4Literal(token);
                if (ipv4 == null) {
                    return -1;
                }
                out[count++] = ((ipv4[0] & 0xFF) << 8) | (ipv4[1] & 0xFF);
                out[count++] = ((ipv4[2] & 0xFF) << 8) | (ipv4[3] & 0xFF);
            } else {
                if (token.length() > 4 || count >= out.length) {
                    return -1;
                }
                int value = 0;
                for (int j = 0; j < token.length(); j++) {
                    int digit = Character.digit(token.charAt(j), 16);
                    if (digit < 0) {
                        return -1;
                    }
                    value = (value << 4) | digit;
                }
                out[count++] = value;
            }
        }
        return count - startOffset;
    }

    /**
     * Returns true for loopback addresses (127.0.0.0/8, ::1, ::ffff:127.x.x.x, localhost).
     */
    public static boolean isLoopbackAddress(String rawHost) {
        String host = normalizeHost(rawHost);
        if (host.isEmpty()) {
            return false;
        }
        String lower = host.toLowerCase(Locale.ROOT);
        if ("localhost".equals(lower) || lower.endsWith(".localhost")) {
            return true;
        }
        byte[] bytes = parseIpLiteralBytes(host);
        if (bytes == null) {
            return false;
        }
        if (bytes.length == 4) {
            return (bytes[0] & 0xFF) == 127;
        }
        if (bytes.length == 16) {
            if (isIpv4MappedIpv6(bytes)) {
                return (bytes[12] & 0xFF) == 127;
            }
            for (int i = 0; i < 15; i++) {
                if (bytes[i] != 0) {
                    return false;
                }
            }
            return bytes[15] == 1;
        }
        return false;
    }

    /**
     * Returns true for statically known LAN/private/link-local/CGNAT/multicast IP literals
     * or local-domain/single-label hostnames, excluding loopback and unspecified addresses.
     */
    public static boolean isStaticLocalNetworkAddress(String rawHost) {
        String host = normalizeHost(rawHost);
        if (host.isEmpty() || isLoopbackAddress(host)) {
            return false;
        }
        byte[] bytes = parseIpLiteralBytes(host);
        if (bytes != null) {
            if (bytes.length == 4) {
                return isLocalIpv4(bytes, 0);
            }
            if (bytes.length == 16) {
                if (isAllZero(bytes)) {
                    return false;
                }
                if (isIpv4MappedIpv6(bytes)) {
                    return isLocalIpv4(bytes, 12);
                }
                int b0 = bytes[0] & 0xFF;
                int b1 = bytes[1] & 0xFF;
                // Unique local fc00::/7
                if ((b0 & 0xFE) == 0xFC) {
                    return true;
                }
                // Link-local fe80::/10
                if (b0 == 0xFE && (b1 & 0xC0) == 0x80) {
                    return true;
                }
                // Deprecated site-local fec0::/10
                if (b0 == 0xFE && (b1 & 0xC0) == 0xC0) {
                    return true;
                }
                // Multicast ff00::/8
                if (b0 == 0xFF) {
                    return true;
                }
                return false;
            }
            return false;
        }

        String lower = host.toLowerCase(Locale.ROOT);
        if (!lower.contains(".")) {
            return true;
        }
        return lower.endsWith(".local")
                || lower.endsWith(".lan")
                || lower.endsWith(".home")
                || lower.endsWith(".home.arpa")
                || lower.endsWith(".localdomain")
                || lower.endsWith(".internal");
    }

    private static boolean isLocalIpv4(byte[] bytes, int offset) {
        int b0 = bytes[offset] & 0xFF;
        int b1 = bytes[offset + 1] & 0xFF;
        // 10.0.0.0/8
        if (b0 == 10) {
            return true;
        }
        // 172.16.0.0/12
        if (b0 == 172 && (b1 & 0xF0) == 16) {
            return true;
        }
        // 192.168.0.0/16
        if (b0 == 192 && b1 == 168) {
            return true;
        }
        // 169.254.0.0/16 (link-local)
        if (b0 == 169 && b1 == 254) {
            return true;
        }
        // 100.64.0.0/10 (CGNAT / Tailscale)
        if (b0 == 100 && (b1 & 0xC0) == 64) {
            return true;
        }
        // 224.0.0.0/4 (multicast)
        if ((b0 & 0xF0) == 224) {
            return true;
        }
        return false;
    }

    private static boolean isIpv4MappedIpv6(byte[] bytes) {
        for (int i = 0; i < 10; i++) {
            if (bytes[i] != 0) {
                return false;
            }
        }
        return (bytes[10] & 0xFF) == 0xFF && (bytes[11] & 0xFF) == 0xFF;
    }

    private static boolean isAllZero(byte[] bytes) {
        for (byte b : bytes) {
            if (b != 0) {
                return false;
            }
        }
        return true;
    }

    /**
     * Checks whether addressBytes falls inside prefixBytes/prefixLength.
     * Rejects prefixLength <= 0 so default routes (0.0.0.0/0, ::/0) are never treated as on-link LAN.
     */
    public static boolean isAddressInPrefix(byte[] addressBytes, byte[] prefixBytes, int prefixLength) {
        if (addressBytes == null || prefixBytes == null || addressBytes.length != prefixBytes.length) {
            return false;
        }
        int maxBits = addressBytes.length * 8;
        if (prefixLength <= 0 || prefixLength > maxBits) {
            return false;
        }
        int fullBytes = prefixLength / 8;
        for (int i = 0; i < fullBytes; i++) {
            if (addressBytes[i] != prefixBytes[i]) {
                return false;
            }
        }
        int remainingBits = prefixLength % 8;
        if (remainingBits > 0) {
            int mask = (0xFF << (8 - remainingBits)) & 0xFF;
            if ((addressBytes[fullBytes] & mask) != (prefixBytes[fullBytes] & mask)) {
                return false;
            }
        }
        return true;
    }

    public static boolean isEnforced() {
        return Build.VERSION.SDK_INT >= ANDROID_17_API;
    }

    public static boolean hasLocalNetworkPermission(Context context) {
        if (!isEnforced()) {
            return true;
        }
        if (context == null) {
            return false;
        }
        return context.checkSelfPermission(PERMISSION_ACCESS_LOCAL_NETWORK) == PackageManager.PERMISSION_GRANTED;
    }

    public static boolean isAddressOnActiveLink(Context context, String rawHost) {
        byte[] addrBytes = parseIpLiteralBytes(rawHost);
        if (addrBytes == null || isLoopbackAddress(rawHost) || context == null) {
            return false;
        }
        try {
            ConnectivityManager cm = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) {
                return false;
            }
            Network activeNetwork = cm.getActiveNetwork();
            if (activeNetwork == null) {
                return false;
            }
            LinkProperties linkProperties = cm.getLinkProperties(activeNetwork);
            if (linkProperties == null) {
                return false;
            }
            for (LinkAddress la : linkProperties.getLinkAddresses()) {
                InetAddress linkAddr = la.getAddress();
                if (linkAddr != null && isAddressInPrefix(addrBytes, linkAddr.getAddress(), la.getPrefixLength())) {
                    return true;
                }
            }
            for (RouteInfo route : linkProperties.getRoutes()) {
                if (!route.hasGateway() && route.getDestination() != null && route.getDestination().getAddress() != null) {
                    if (isAddressInPrefix(addrBytes, route.getDestination().getAddress().getAddress(), route.getDestination().getPrefixLength())) {
                        return true;
                    }
                }
            }
        } catch (Throwable ignore) {
        }
        return false;
    }

    public static boolean requiresLocalNetworkPermissionSync(Context context, ProxySettings settings) {
        if (settings == null || !settings.isValid()) {
            return false;
        }
        String address = settings.getAddress();
        if (TextUtils.isEmpty(address) || WebSocketHelper.proxyServer.equals(address)) {
            return false;
        }
        if (isLoopbackAddress(address)) {
            return false;
        }
        return isStaticLocalNetworkAddress(address) || isAddressOnActiveLink(context, address);
    }

    public static void ensurePermissionIfNeeded(
            Activity activity,
            ProxySettings settings,
            boolean interactive,
            Utilities.Callback<Boolean> onResult
    ) {
        Context ctx = activity != null
                ? activity
                : (LaunchActivity.instance != null ? LaunchActivity.instance : ApplicationLoader.applicationContext);
        if (!isEnforced() || hasLocalNetworkPermission(ctx)) {
            lastKnownGranted = true;
            if (onResult != null) {
                onResult.run(true);
            }
            return;
        }
        if (settings == null
                || !settings.isValid()
                || WebSocketHelper.proxyServer.equals(settings.getAddress())
                || isLoopbackAddress(settings.getAddress())) {
            if (onResult != null) {
                onResult.run(true);
            }
            return;
        }
        if (requiresLocalNetworkPermissionSync(ctx, settings)) {
            requestOrExplainPermission(activity, interactive, onResult);
            return;
        }
        final String host = normalizeHost(settings.getAddress());
        if (parseIpLiteralBytes(host) == null && !host.isEmpty()) {
            Utilities.globalQueue.postRunnable(() -> {
                try {
                    InetAddress[] resolved = InetAddress.getAllByName(host);
                    if (resolved == null) {
                        return;
                    }
                    boolean needsLocal = false;
                    for (InetAddress inetAddress : resolved) {
                        if (inetAddress == null) {
                            continue;
                        }
                        String ip = inetAddress.getHostAddress();
                        if (ip == null || isLoopbackAddress(ip)) {
                            continue;
                        }
                        if (isStaticLocalNetworkAddress(ip) || isAddressOnActiveLink(ctx, ip)) {
                            needsLocal = true;
                            break;
                        }
                    }
                    if (needsLocal) {
                        AndroidUtilities.runOnUIThread(() -> requestOrExplainPermission(activity, interactive, onResult));
                    }
                } catch (Throwable ignore) {
                }
            });
        }
    }

    public static void ensurePermissionForProxyListIfNeeded(
            Activity activity,
            List<SharedConfig.ProxyInfo> proxyList,
            boolean interactive,
            Utilities.Callback<Boolean> onResult
    ) {
        if (!isEnforced() || proxyList == null || proxyList.isEmpty()) {
            return;
        }
        Context ctx = activity != null
                ? activity
                : (LaunchActivity.instance != null ? LaunchActivity.instance : ApplicationLoader.applicationContext);
        if (hasLocalNetworkPermission(ctx)) {
            lastKnownGranted = true;
            return;
        }
        for (SharedConfig.ProxyInfo info : proxyList) {
            if (info != null && requiresLocalNetworkPermissionSync(ctx, info.settings)) {
                requestOrExplainPermission(activity, interactive, onResult);
                return;
            }
        }
    }

    private static void requestOrExplainPermission(
            Activity activity,
            boolean interactive,
            Utilities.Callback<Boolean> onResult
    ) {
        AndroidUtilities.runOnUIThread(() -> {
            Activity target = activity != null ? activity : LaunchActivity.instance;
            if (target == null || target.isFinishing()) {
                if (onResult != null) {
                    onResult.run(false);
                }
                return;
            }
            if (hasLocalNetworkPermission(target)) {
                lastKnownGranted = true;
                if (onResult != null) {
                    onResult.run(true);
                }
                return;
            }
            if (requestInFlight) {
                return;
            }
            if (!interactive && passivePromptedThisSession) {
                return;
            }
            SharedPreferences prefs = MessagesController.getGlobalMainSettings();
            boolean hasRequestedBefore = prefs.getBoolean(PREF_KEY_REQUESTED, false);
            boolean shouldShowRationale = target.shouldShowRequestPermissionRationale(PERMISSION_ACCESS_LOCAL_NETWORK);
            if (!hasRequestedBefore || shouldShowRationale) {
                requestInFlight = true;
                if (!interactive) {
                    passivePromptedThisSession = true;
                }
                prefs.edit().putBoolean(PREF_KEY_REQUESTED, true).apply();
                PermissionRequest.requestPermission(PERMISSION_ACCESS_LOCAL_NETWORK, granted -> {
                    requestInFlight = false;
                    boolean ok = Boolean.TRUE.equals(granted) || hasLocalNetworkPermission(target);
                    lastKnownGranted = ok;
                    if (onResult != null) {
                        onResult.run(ok);
                    }
                });
            } else if (interactive) {
                new AlertDialog.Builder(target)
                        .setTitle(LocaleController.getString(R.string.AppName))
                        .setMessage(AndroidUtilities.replaceTags(LocaleController.getString(R.string.PermissionLocalNetworkProxy)))
                        .setPositiveButton(LocaleController.getString(R.string.PermissionOpenSettings), (dialog, which) -> {
                            try {
                                Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                                intent.setData(Uri.parse("package:" + ApplicationLoader.applicationContext.getPackageName()));
                                target.startActivity(intent);
                            } catch (Exception e) {
                                FileLog.e(e);
                            }
                        })
                        .setNegativeButton(LocaleController.getString(R.string.ContactsPermissionAlertNotNow), null)
                        .show();
                if (onResult != null) {
                    onResult.run(false);
                }
            } else {
                passivePromptedThisSession = true;
            }
        });
    }

    public static void checkActiveProxyOnResume(Activity activity) {
        if (!isEnforced() || activity == null) {
            return;
        }
        boolean grantedNow = hasLocalNetworkPermission(activity);
        SharedPreferences prefs = MessagesController.getGlobalMainSettings();
        boolean enabled = prefs.getBoolean("proxy_enabled", false);
        ProxySettings activeSettings = enabled ? ProxySettings.fromSharedPreferences(prefs) : null;
        if (grantedNow) {
            if (Boolean.FALSE.equals(lastKnownGranted)
                    && enabled
                    && activeSettings != null
                    && activeSettings.isValid()
                    && requiresLocalNetworkPermissionSync(activity, activeSettings)) {
                org.telegram.tgnet.ConnectionsManager.setProxySettings(true, activeSettings);
            }
            lastKnownGranted = true;
            return;
        }
        lastKnownGranted = false;
        if (enabled && activeSettings != null && activeSettings.isValid()) {
            ensurePermissionIfNeeded(activity, activeSettings, false, granted -> {
                if (Boolean.TRUE.equals(granted)) {
                    org.telegram.tgnet.ConnectionsManager.setProxySettings(true, activeSettings);
                }
            });
        }
    }
}
