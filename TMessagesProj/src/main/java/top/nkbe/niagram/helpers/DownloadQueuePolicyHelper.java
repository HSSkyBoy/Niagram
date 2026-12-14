package top.nkbe.niagram.helpers;

import java.util.Arrays;

/**
 * Pure JVM-testable scheduler for {@code FileLoaderPriorityQueue}.
 * Preserves active-download non-preemption (#125) within each priority tier while guaranteeing:
 * 1) higher priority tiers (stream, visible thumbnails/media, user-initiated) preempt lower tiers;
 * 2) tiny media covers/thumbnails/avatars in the small queue are never starved behind multi-MB files.
 */
public final class DownloadQueuePolicyHelper {

    public static final int PRIORITY_VALUE_NORMAL = (1 << 16);
    public static final int PRIORITY_VALUE_MAX = (1 << 20);

    public static final int TIER_LOW = 0;
    public static final int TIER_NORMAL = 1;
    public static final int TIER_HIGH = 2;
    public static final int TIER_STREAM = 3;

    public static final int SMALL_MEDIA_EXPRESS_SLOTS = 2;
    public static final long SMALL_MEDIA_EXPRESS_MAX_BYTES = 256L * 1024L;
    public static final long SMALL_BUDGET_LANE_MAX_BYTES = 256L * 1024L;
    public static final long SMALL_BUDGET_LANE_UNFORCED_MAX_BYTES = 64L * 1024L;

    public static final class QueueItem {
        public final int priority;
        public final boolean wasStarted;
        public final boolean preFinished;
        public final long totalBytesCount;

        public QueueItem(int priority, boolean wasStarted, boolean preFinished, long totalBytesCount) {
            this.priority = priority;
            this.wasStarted = wasStarted;
            this.preFinished = preFinished;
            this.totalBytesCount = totalBytesCount;
        }
    }

    private DownloadQueuePolicyHelper() {
    }

    public static int priorityTier(int priority) {
        if (priority == Integer.MAX_VALUE) {
            return TIER_STREAM;
        }
        if (priority >= PRIORITY_VALUE_MAX) {
            return TIER_HIGH;
        }
        if (priority >= PRIORITY_VALUE_NORMAL) {
            return TIER_NORMAL;
        }
        return TIER_LOW;
    }

    public static boolean isTinyHighPrioritySmallQueueItem(QueueItem item, boolean isSmallQueue) {
        return isSmallQueue
            && priorityTier(item.priority) >= TIER_HIGH
            && item.totalBytesCount >= 0
            && item.totalBytesCount <= SMALL_MEDIA_EXPRESS_MAX_BYTES;
    }

    /**
     * Selects which operations from {@code items} (assumed ordered from highest to lowest priority)
     * should run concurrently up to {@code maxActive}, plus optional express slots for tiny covers
     * and thumbnails in {@code TYPE_SMALL}.
     */
    public static boolean[] selectActiveOperations(QueueItem[] items, int maxActive, boolean isSmallQueue) {
        int n = items == null ? 0 : items.length;
        boolean[] selected = new boolean[n];
        if (n == 0) {
            return selected;
        }

        if (maxActive == Integer.MAX_VALUE) {
            for (int i = 0; i < n; i++) {
                if (!items[i].preFinished) {
                    selected[i] = true;
                }
            }
            return selected;
        }

        int effectiveMax = Math.max(1, maxActive);
        int selectedCount = 0;

        // First allocate slots strictly from highest tier to lowest tier.
        // Within a tier, keep already-started operations ahead of pending ones so #125 prevents
        // same-tier thrashing while still letting high-priority covers/GIFs preempt background traffic.
        for (int tier = TIER_STREAM; tier >= TIER_LOW && selectedCount < effectiveMax; tier--) {
            for (int i = 0; i < n && selectedCount < effectiveMax; i++) {
                QueueItem item = items[i];
                if (!selected[i] && !item.preFinished && item.wasStarted && priorityTier(item.priority) == tier) {
                    selected[i] = true;
                    selectedCount++;
                }
            }
            for (int i = 0; i < n && selectedCount < effectiveMax; i++) {
                QueueItem item = items[i];
                if (!selected[i] && !item.preFinished && !item.wasStarted && priorityTier(item.priority) == tier) {
                    selected[i] = true;
                    selectedCount++;
                }
            }
        }

        // Express lane for tiny thumbnails/covers/photos on the small queue so they never stall
        // behind 5 active multi-megabyte GIFs/files on the same datacenter.
        if (isSmallQueue) {
            int expressCount = 0;
            for (int i = 0; i < n && expressCount < SMALL_MEDIA_EXPRESS_SLOTS; i++) {
                QueueItem item = items[i];
                if (!selected[i] && !item.preFinished && isTinyHighPrioritySmallQueueItem(item, true)) {
                    selected[i] = true;
                    expressCount++;
                }
            }
        }

        return selected;
    }

    /**
     * Determines whether a download request qualifies for the dedicated small-download byte budget lane
     * so covers, thumbnails, and compressed photos are not blocked behind large video chunks.
     */
    public static boolean shouldUseSmallDownloadBudgetLane(long totalBytesCount, boolean isForceRequest) {
        if (totalBytesCount <= 0) {
            return false;
        }
        if (isForceRequest) {
            return totalBytesCount <= SMALL_BUDGET_LANE_MAX_BYTES;
        }
        return totalBytesCount <= SMALL_BUDGET_LANE_UNFORCED_MAX_BYTES;
    }

    /**
     * Convenience wrapper matching existing call sites that check byte limits cleanly.
     */
    public static String describeSelection(boolean[] selected) {
        return Arrays.toString(selected);
    }
}
