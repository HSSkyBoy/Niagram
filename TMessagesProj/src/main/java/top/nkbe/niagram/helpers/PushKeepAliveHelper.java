package top.nkbe.niagram.helpers;

/**
 * Pure JVM-testable policy helper for background push keep-alive service lifecycle,
 * wake-up alarm scheduling, foreground promotion rules, and network change debouncing.
 */
public final class PushKeepAliveHelper {

    public static final int PUSH_TYPE_IN_APP = 0;
    public static final int PUSH_TYPE_FCM = 1;
    public static final int PUSH_TYPE_UNIFIED = 2;
    public static final int PUSH_TYPE_MICROG = 3;

    public static final String ACTION_KEEPALIVE = "org.telegram.start";
    public static final String PUSH_SERVICE_CHANNEL_ID = "push_service_channel";
    public static final int PUSH_SERVICE_NOTIFICATION_ID = 9999;

    public static final long KEEP_ALIVE_INTERVAL_MS = 5 * 60 * 1000L;
    public static final long RESTART_BACKOFF_MS = 5_000L;
    public static final long NETWORK_CHANGE_DEBOUNCE_MS = 3_000L;

    private PushKeepAliveHelper() {
    }

    /**
     * Resolves a per-account boolean preference with optional global and server-config fallbacks.
     */
    public static boolean resolveBooleanSetting(Boolean accountValue, Boolean globalValue, boolean fallbackValue) {
        if (accountValue != null) {
            return accountValue;
        }
        if (globalValue != null) {
            return globalValue;
        }
        return fallbackValue;
    }

    /**
     * Determines whether {@code NotificationsService} should remain active.
     * Enabling keep-alive on any account is honored regardless of Google Play / MicroG / UnifiedPush
     * availability so users on delayed or blocked push networks retain a live keep-alive process.
     */
    public static boolean shouldRunKeepAliveService(
        int pushServiceType,
        boolean anyAccountKeepAliveEnabled,
        boolean anyAccountExplicitlySet
    ) {
        if (anyAccountKeepAliveEnabled) {
            return true;
        }
        if (anyAccountExplicitlySet) {
            return false;
        }
        return pushServiceType == PUSH_TYPE_IN_APP;
    }

    /**
     * Determines whether the periodic background keep-alive wake alarm should be armed.
     */
    public static boolean shouldScheduleKeepAliveAlarm(boolean keepAliveServiceEnabled, boolean anyPushConnectionEnabled) {
        return keepAliveServiceEnabled || anyPushConnectionEnabled;
    }

    /**
     * Determines whether {@code NotificationsService} should promote itself to a foreground service.
     */
    public static boolean shouldUseForegroundService(
        int apiLevel,
        int pushServiceType,
        boolean inAppDialogPref,
        boolean forceForegroundExtra
    ) {
        if (forceForegroundExtra) {
            return true;
        }
        if (pushServiceType == PUSH_TYPE_IN_APP) {
            return inAppDialogPref;
        }
        return apiLevel >= 26;
    }

    /**
     * On Android 8+ (API 26+), starting a non-foreground service from the background throws
     * {@code IllegalStateException}. Only invoke {@code startService} when permitted.
     */
    public static boolean canStartKeepAliveServiceNow(int apiLevel, boolean useForeground, boolean isAppInForeground) {
        return apiLevel < 26 || useForeground || isAppInForeground;
    }

    /**
     * Debounces noisy {@code ConnectivityManager.NetworkCallback} callbacks while reacting
     * immediately to actual online state or active transport transitions.
     */
    public static boolean shouldNotifyNetworkChange(
        long nowElapsedMs,
        long lastNotifiedElapsedMs,
        boolean wasOnline,
        boolean isOnline,
        int lastNetworkType,
        int currentNetworkType
    ) {
        if (lastNotifiedElapsedMs < 0) {
            return true;
        }
        if (wasOnline != isOnline || lastNetworkType != currentNetworkType) {
            return true;
        }
        return nowElapsedMs - lastNotifiedElapsedMs >= NETWORK_CHANGE_DEBOUNCE_MS;
    }

    /**
     * Guards service self-restart broadcasts against rapid crash/kill restart loops.
     */
    public static boolean shouldRestartServiceImmediately(long nowElapsedMs, long lastStartElapsedMs) {
        return lastStartElapsedMs <= 0 || nowElapsedMs - lastStartElapsedMs >= RESTART_BACKOFF_MS;
    }
}
