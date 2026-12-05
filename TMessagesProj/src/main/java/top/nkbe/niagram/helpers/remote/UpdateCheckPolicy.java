package top.nkbe.niagram.helpers.remote;

public final class UpdateCheckPolicy {

    public static final int UPDATE_OFF = 0;
    public static final int UPDATE_CHANNEL_RELEASE = 1;
    public static final int UPDATE_CHANNEL_BETA = 2;

    private UpdateCheckPolicy() {
    }

    public static int normalizeChannel(int rawChannel) {
        return rawChannel == UPDATE_CHANNEL_BETA ? UPDATE_CHANNEL_BETA : UPDATE_CHANNEL_RELEASE;
    }

    public static boolean isAutoCheckEnabled(boolean checkOnLaunchEnabled, int rawChannel) {
        return checkOnLaunchEnabled && rawChannel != UPDATE_OFF;
    }

    public static boolean resolveMigratedCheckOnLaunch(
            boolean hasSavedCheckOnLaunch,
            boolean currentCheckOnLaunch,
            boolean hasSavedChannel,
            int rawChannel
    ) {
        if (!hasSavedCheckOnLaunch && hasSavedChannel && rawChannel == UPDATE_OFF) {
            return false;
        }
        return currentCheckOnLaunch;
    }

    public static boolean shouldRunUpdateCheck(
            boolean force,
            boolean updateAlways,
            boolean checkOnLaunchEnabled,
            int rawChannel,
            boolean alreadyCheckedThisLaunch,
            boolean clientActivated
    ) {
        if (force || updateAlways) {
            return true;
        }
        if (!isAutoCheckEnabled(checkOnLaunchEnabled, rawChannel)) {
            return false;
        }
        if (alreadyCheckedThisLaunch) {
            return false;
        }
        if (normalizeChannel(rawChannel) == UPDATE_CHANNEL_BETA && !clientActivated) {
            return false;
        }
        return true;
    }
}
