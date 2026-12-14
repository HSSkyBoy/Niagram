package top.nkbe.niagram.helpers;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class PushKeepAliveHelperTest {

    @Test
    public void resolveBooleanSetting_followsAccountThenGlobalThenServerFallback() {
        assertTrue(PushKeepAliveHelper.resolveBooleanSetting(true, false, false));
        assertFalse(PushKeepAliveHelper.resolveBooleanSetting(false, true, true));
        assertTrue(PushKeepAliveHelper.resolveBooleanSetting(null, true, false));
        assertFalse(PushKeepAliveHelper.resolveBooleanSetting(null, false, true));
        assertTrue(PushKeepAliveHelper.resolveBooleanSetting(null, null, true));
        assertFalse(PushKeepAliveHelper.resolveBooleanSetting(null, null, false));
    }

    @Test
    public void shouldRunKeepAliveService_honorsExplicitKeepAliveEvenWithFcmOrUnifiedPush() {
        // User uses FCM / UnifiedPush / MicroG and explicitly turned ON "Keep-Alive Service"
        assertTrue(PushKeepAliveHelper.shouldRunKeepAliveService(PushKeepAliveHelper.PUSH_TYPE_FCM, true, true));
        assertTrue(PushKeepAliveHelper.shouldRunKeepAliveService(PushKeepAliveHelper.PUSH_TYPE_UNIFIED, true, true));
        assertTrue(PushKeepAliveHelper.shouldRunKeepAliveService(PushKeepAliveHelper.PUSH_TYPE_MICROG, true, true));

        // User uses FCM without enabling Keep-Alive Service -> does not start unwanted service
        assertFalse(PushKeepAliveHelper.shouldRunKeepAliveService(PushKeepAliveHelper.PUSH_TYPE_FCM, false, false));

        // User explicitly disabled Keep-Alive Service even in In-App mode -> honors opt-out
        assertFalse(PushKeepAliveHelper.shouldRunKeepAliveService(PushKeepAliveHelper.PUSH_TYPE_IN_APP, false, true));

        // In-App mode with no explicit toggle yet -> defaults to running keep-alive
        assertTrue(PushKeepAliveHelper.shouldRunKeepAliveService(PushKeepAliveHelper.PUSH_TYPE_IN_APP, false, false));
    }

    @Test
    public void shouldScheduleKeepAliveAlarm_tracksKeepAliveOrBackgroundConnection() {
        assertFalse(PushKeepAliveHelper.shouldScheduleKeepAliveAlarm(false, false));
        assertTrue(PushKeepAliveHelper.shouldScheduleKeepAliveAlarm(true, false));
        assertTrue(PushKeepAliveHelper.shouldScheduleKeepAliveAlarm(false, true));
        assertTrue(PushKeepAliveHelper.shouldScheduleKeepAliveAlarm(true, true));
    }

    @Test
    public void foregroundAndStartGuards_preventBackgroundStartCrashOnAndroid8Plus() {
        // Explicit foreground extra always promotes
        assertTrue(PushKeepAliveHelper.shouldUseForegroundService(34, PushKeepAliveHelper.PUSH_TYPE_IN_APP, false, true));

        // FCM / Unified / MicroG keep-alive requires foreground promotion on API 26+
        assertTrue(PushKeepAliveHelper.shouldUseForegroundService(26, PushKeepAliveHelper.PUSH_TYPE_FCM, false, false));
        assertFalse(PushKeepAliveHelper.shouldUseForegroundService(24, PushKeepAliveHelper.PUSH_TYPE_FCM, false, false));

        // In-App honors pushServiceTypeInAppDialog pref
        assertTrue(PushKeepAliveHelper.shouldUseForegroundService(35, PushKeepAliveHelper.PUSH_TYPE_IN_APP, true, false));
        assertFalse(PushKeepAliveHelper.shouldUseForegroundService(35, PushKeepAliveHelper.PUSH_TYPE_IN_APP, false, false));

        // Background non-foreground start must be blocked on API 26+, permitted in foreground or <26
        assertFalse(PushKeepAliveHelper.canStartKeepAliveServiceNow(26, false, false));
        assertTrue(PushKeepAliveHelper.canStartKeepAliveServiceNow(26, false, true));
        assertTrue(PushKeepAliveHelper.canStartKeepAliveServiceNow(26, true, false));
        assertTrue(PushKeepAliveHelper.canStartKeepAliveServiceNow(24, false, false));
    }

    @Test
    public void networkChangeAndRestartBackoff_workDeterministically() {
        assertTrue(PushKeepAliveHelper.shouldNotifyNetworkChange(1000L, -1L, false, true, 0, 1));
        // Rapid duplicate RSSI callback with same online/type is debounced
        assertFalse(PushKeepAliveHelper.shouldNotifyNetworkChange(2000L, 1000L, true, true, 1, 1));
        // Transition of network type or online state fires immediately
        assertTrue(PushKeepAliveHelper.shouldNotifyNetworkChange(1500L, 1000L, true, true, 1, 0));
        assertTrue(PushKeepAliveHelper.shouldNotifyNetworkChange(1500L, 1000L, true, false, 1, 1));
        // Cooldown expiry allows refresh
        assertTrue(PushKeepAliveHelper.shouldNotifyNetworkChange(4500L, 1000L, true, true, 1, 1));

        // Service restart backoff
        assertTrue(PushKeepAliveHelper.shouldRestartServiceImmediately(1000L, 0L));
        assertFalse(PushKeepAliveHelper.shouldRestartServiceImmediately(4000L, 1000L));
        assertTrue(PushKeepAliveHelper.shouldRestartServiceImmediately(6000L, 1000L));
    }
}
