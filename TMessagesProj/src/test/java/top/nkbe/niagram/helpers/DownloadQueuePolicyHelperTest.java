package top.nkbe.niagram.helpers;

import org.junit.Test;
import top.nkbe.niagram.helpers.DownloadQueuePolicyHelper.QueueItem;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class DownloadQueuePolicyHelperTest {

    private static final int PRIO_STREAM = Integer.MAX_VALUE;
    private static final int PRIO_HIGH = DownloadQueuePolicyHelper.PRIORITY_VALUE_MAX + 10;
    private static final int PRIO_HIGH_LOW = DownloadQueuePolicyHelper.PRIORITY_VALUE_MAX;
    private static final int PRIO_NORMAL_UP = DownloadQueuePolicyHelper.PRIORITY_VALUE_NORMAL + 5;
    private static final int PRIO_NORMAL = DownloadQueuePolicyHelper.PRIORITY_VALUE_NORMAL;
    private static final int PRIO_LOW = 0;

    @Test
    public void highPriorityThumbnailAndGifPreemptStartedLowPriorityDownloads() {
        // Queue sorted descending by priority: visible thumbnail/cover + GIF at top, 3 old LOW background
        // downloads that were already started below.
        QueueItem[] items = new QueueItem[] {
            new QueueItem(PRIO_HIGH, false, false, 90_000L),        // new visible cover
            new QueueItem(PRIO_HIGH_LOW, false, false, 4_000_000L), // new visible GIF
            new QueueItem(PRIO_LOW, true, false, 15_000_000L),      // old background download
            new QueueItem(PRIO_LOW, true, false, 12_000_000L),      // old background download
            new QueueItem(PRIO_LOW, true, false, 18_000_000L),      // old background download
        };

        boolean[] selected = DownloadQueuePolicyHelper.selectActiveOperations(items, 3, true);
        assertArrayEquals(new boolean[] { true, true, true, false, false }, selected);
    }

    @Test
    public void sameTierActiveDownloadsArePreservedWithoutThrashing() {
        // Within the same HIGH tier (or NORMAL tier), already-started downloads retain their slots (#125)
        // ahead of newer non-tiny downloads of the same tier so they don't pause/resume thrash.
        QueueItem[] items = new QueueItem[] {
            new QueueItem(PRIO_HIGH + 5, false, false, 5_000_000L),
            new QueueItem(PRIO_HIGH + 4, false, false, 5_000_000L),
            new QueueItem(PRIO_HIGH + 2, true, false, 5_000_000L),
            new QueueItem(PRIO_HIGH + 1, true, false, 5_000_000L),
        };

        boolean[] selected = DownloadQueuePolicyHelper.selectActiveOperations(items, 2, false);
        assertArrayEquals(new boolean[] { false, false, true, true }, selected);
    }

    @Test
    public void smallQueueGrantsExpressSlotsForTinyCoversEvenWhenSaturatedByLargeGifs() {
        // Even if 5 active 10MB GIFs (same HIGH tier, already started) occupy all 5 regular slots,
        // up to 2 tiny thumbnails/covers (<= 256KB) in TYPE_SMALL still run immediately via express lane.
        QueueItem[] items = new QueueItem[] {
            new QueueItem(PRIO_HIGH + 20, false, false, 60_000L),      // pending cover 1 (60KB)
            new QueueItem(PRIO_HIGH + 19, false, false, 120_000L),     // pending cover 2 (120KB)
            new QueueItem(PRIO_HIGH + 18, false, false, 0L),           // pending avatar/cover 3 (unknown size)
            new QueueItem(PRIO_HIGH + 5, true, false, 10_000_000L),    // started large GIF 1
            new QueueItem(PRIO_HIGH + 4, true, false, 10_000_000L),    // started large GIF 2
            new QueueItem(PRIO_HIGH + 3, true, false, 10_000_000L),    // started large GIF 3
            new QueueItem(PRIO_HIGH + 2, true, false, 10_000_000L),    // started large GIF 4
            new QueueItem(PRIO_HIGH + 1, true, false, 10_000_000L),    // started large GIF 5
        };

        boolean[] selected = DownloadQueuePolicyHelper.selectActiveOperations(items, 5, true);
        assertArrayEquals(new boolean[] { true, true, false, true, true, true, true, true }, selected);
    }

    @Test
    public void streamAndPreFinishedAndUnlimitedBehaviorWorkCorrectly() {
        QueueItem[] items = new QueueItem[] {
            new QueueItem(PRIO_STREAM, false, false, 50_000_000L),
            new QueueItem(PRIO_HIGH, true, true, 5_000_000L),   // preFinished -> skipped
            new QueueItem(PRIO_NORMAL_UP, true, false, 2_000_000L),
            new QueueItem(PRIO_NORMAL, true, false, 2_000_000L),
        };

        boolean[] capped = DownloadQueuePolicyHelper.selectActiveOperations(items, 2, false);
        assertArrayEquals(new boolean[] { true, false, true, false }, capped);

        boolean[] unlimited = DownloadQueuePolicyHelper.selectActiveOperations(items, Integer.MAX_VALUE, true);
        assertArrayEquals(new boolean[] { true, false, true, true }, unlimited);
    }

    @Test
    public void smallDownloadBudgetLaneCoversMediaThumbnailsAndPhotos() {
        assertFalse(DownloadQueuePolicyHelper.shouldUseSmallDownloadBudgetLane(0L, true));
        assertTrue(DownloadQueuePolicyHelper.shouldUseSmallDownloadBudgetLane(48_000L, false));
        assertFalse(DownloadQueuePolicyHelper.shouldUseSmallDownloadBudgetLane(150_000L, false));
        assertTrue(DownloadQueuePolicyHelper.shouldUseSmallDownloadBudgetLane(150_000L, true));
        assertFalse(DownloadQueuePolicyHelper.shouldUseSmallDownloadBudgetLane(1_024_000L, true));
    }
}
