package org.telegram.messenger;

/** Shared decisions for advancing the dialog list from cache and server. */
public final class DialogLoadingPolicy {
    private DialogLoadingPolicy() {}

    public static boolean shouldPrefetch(boolean fromCache, boolean migrate, boolean cachePage,
                                         int cacheOffset, int totalLoaded, long cursorId) {
        if (migrate || totalLoaded >= 400 || cursorId == -1 || cursorId == Integer.MAX_VALUE) {
            return false;
        }
        // An initial cache page can be nonempty even after the server cursor was reset.
        return !fromCache || cachePage && cacheOffset == 0 && totalLoaded == 0 && cursorId == 0;
    }

    public static int visibleCount(int first, int last) {
        return first < 0 || last < 0 ? 0 : Math.abs(last - first) + 1;
    }

    public static boolean needsNextPage(int visibleCount, int lastVisible, int dialogCount,
                                        boolean cacheEnd, boolean serverEnd) {
        if (cacheEnd && serverEnd) {
            return false;
        }
        return visibleCount > 0 && lastVisible >= dialogCount - 10
                || visibleCount == 0 && dialogCount == 0;
    }

    public static boolean sameCursor(long id, long date, long user, long chat, long channel,
                                     long oldId, long oldDate, long oldUser, long oldChat, long oldChannel) {
        return id == oldId && date == oldDate && user == oldUser && chat == oldChat && channel == oldChannel;
    }
}
