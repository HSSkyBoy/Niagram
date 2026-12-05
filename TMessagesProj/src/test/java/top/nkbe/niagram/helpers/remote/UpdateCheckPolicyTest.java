package top.nkbe.niagram.helpers.remote;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class UpdateCheckPolicyTest {

    @Test
    public void normalizeChannel_mapsValidAndLegacyOrInvalidValues() {
        assertEquals(UpdateCheckPolicy.UPDATE_CHANNEL_BETA, UpdateCheckPolicy.normalizeChannel(UpdateCheckPolicy.UPDATE_CHANNEL_BETA));
        assertEquals(UpdateCheckPolicy.UPDATE_CHANNEL_RELEASE, UpdateCheckPolicy.normalizeChannel(UpdateCheckPolicy.UPDATE_CHANNEL_RELEASE));
        assertEquals(UpdateCheckPolicy.UPDATE_CHANNEL_RELEASE, UpdateCheckPolicy.normalizeChannel(UpdateCheckPolicy.UPDATE_OFF));
        assertEquals(UpdateCheckPolicy.UPDATE_CHANNEL_RELEASE, UpdateCheckPolicy.normalizeChannel(-1));
        assertEquals(UpdateCheckPolicy.UPDATE_CHANNEL_RELEASE, UpdateCheckPolicy.normalizeChannel(99));
    }

    @Test
    public void isAutoCheckEnabled_requiresBothToggleAndNonOffChannel() {
        assertTrue(UpdateCheckPolicy.isAutoCheckEnabled(true, UpdateCheckPolicy.UPDATE_CHANNEL_RELEASE));
        assertTrue(UpdateCheckPolicy.isAutoCheckEnabled(true, UpdateCheckPolicy.UPDATE_CHANNEL_BETA));
        assertFalse(UpdateCheckPolicy.isAutoCheckEnabled(false, UpdateCheckPolicy.UPDATE_CHANNEL_RELEASE));
        assertFalse(UpdateCheckPolicy.isAutoCheckEnabled(false, UpdateCheckPolicy.UPDATE_CHANNEL_BETA));
        assertFalse(UpdateCheckPolicy.isAutoCheckEnabled(true, UpdateCheckPolicy.UPDATE_OFF));
        assertFalse(UpdateCheckPolicy.isAutoCheckEnabled(false, UpdateCheckPolicy.UPDATE_OFF));
    }

    @Test
    public void resolveMigratedCheckOnLaunch_disablesWhenLegacyChannelWasOff() {
        assertFalse(UpdateCheckPolicy.resolveMigratedCheckOnLaunch(false, true, true, UpdateCheckPolicy.UPDATE_OFF));
        assertTrue(UpdateCheckPolicy.resolveMigratedCheckOnLaunch(false, true, true, UpdateCheckPolicy.UPDATE_CHANNEL_RELEASE));
        assertTrue(UpdateCheckPolicy.resolveMigratedCheckOnLaunch(false, true, true, UpdateCheckPolicy.UPDATE_CHANNEL_BETA));
        assertTrue(UpdateCheckPolicy.resolveMigratedCheckOnLaunch(false, true, false, UpdateCheckPolicy.UPDATE_OFF));
        assertTrue(UpdateCheckPolicy.resolveMigratedCheckOnLaunch(true, true, true, UpdateCheckPolicy.UPDATE_OFF));
        assertFalse(UpdateCheckPolicy.resolveMigratedCheckOnLaunch(true, false, true, UpdateCheckPolicy.UPDATE_CHANNEL_RELEASE));
    }

    @Test
    public void shouldRunUpdateCheck_runsOncePerLaunchAndRespectsManualForce() {
        // Cold launch with Release channel runs once even before clientActivated
        assertTrue(UpdateCheckPolicy.shouldRunUpdateCheck(false, false, true, UpdateCheckPolicy.UPDATE_CHANNEL_RELEASE, false, false));
        // Second resume in same launch is skipped
        assertFalse(UpdateCheckPolicy.shouldRunUpdateCheck(false, false, true, UpdateCheckPolicy.UPDATE_CHANNEL_RELEASE, true, true));

        // Disabled toggle or legacy OFF channel blocks automatic check
        assertFalse(UpdateCheckPolicy.shouldRunUpdateCheck(false, false, false, UpdateCheckPolicy.UPDATE_CHANNEL_RELEASE, false, true));
        assertFalse(UpdateCheckPolicy.shouldRunUpdateCheck(false, false, true, UpdateCheckPolicy.UPDATE_OFF, false, true));

        // Beta channel waits until clientActivated is true, so it does not burn the per-launch check early
        assertFalse(UpdateCheckPolicy.shouldRunUpdateCheck(false, false, true, UpdateCheckPolicy.UPDATE_CHANNEL_BETA, false, false));
        assertTrue(UpdateCheckPolicy.shouldRunUpdateCheck(false, false, true, UpdateCheckPolicy.UPDATE_CHANNEL_BETA, false, true));
        assertFalse(UpdateCheckPolicy.shouldRunUpdateCheck(false, false, true, UpdateCheckPolicy.UPDATE_CHANNEL_BETA, true, true));

        // Manual check / updateAlways bypasses toggle, per-launch flag, and activation
        assertTrue(UpdateCheckPolicy.shouldRunUpdateCheck(true, false, false, UpdateCheckPolicy.UPDATE_OFF, true, false));
        assertTrue(UpdateCheckPolicy.shouldRunUpdateCheck(false, true, false, UpdateCheckPolicy.UPDATE_OFF, true, false));
    }
}
