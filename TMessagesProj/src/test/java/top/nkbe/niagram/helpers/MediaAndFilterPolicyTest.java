package top.nkbe.niagram.helpers;

import org.junit.Test;
import org.telegram.messenger.DownloadController;

import top.nkbe.niagram.filters.AyuFilter;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class MediaAndFilterPolicyTest {

    @Test
    public void isMessageHiddenByFlags_coversAllFilterSources() {
        assertFalse(AyuFilter.isMessageHiddenByFlags(false, false, false, false, false, false, false));
        assertTrue(AyuFilter.isMessageHiddenByFlags(true, false, false, false, false, false, false));
        assertTrue(AyuFilter.isMessageHiddenByFlags(false, true, false, false, false, false, false));
        assertTrue(AyuFilter.isMessageHiddenByFlags(false, false, true, false, false, false, false));
        assertFalse(AyuFilter.isMessageHiddenByFlags(false, false, false, false, true, false, false));
        assertTrue(AyuFilter.isMessageHiddenByFlags(false, false, false, true, true, false, false));
        assertTrue(AyuFilter.isMessageHiddenByFlags(false, false, false, true, false, true, false));
        assertTrue(AyuFilter.isMessageHiddenByFlags(false, false, false, false, false, false, true));
    }

    @Test
    public void shouldTrackOpenedMediaInDownloadsStore_allowsVideosAndExcludesStickersEncryptedShortTtl() {
        assertTrue(DownloadController.shouldTrackOpenedMediaInDownloadsStore(false, false, 0));
        assertTrue(DownloadController.shouldTrackOpenedMediaInDownloadsStore(false, false, 3600));
        assertTrue(DownloadController.shouldTrackOpenedMediaInDownloadsStore(false, false, 0x7fffffff));

        assertFalse(DownloadController.shouldTrackOpenedMediaInDownloadsStore(true, false, 0));
        assertFalse(DownloadController.shouldTrackOpenedMediaInDownloadsStore(false, true, 0));
        assertFalse(DownloadController.shouldTrackOpenedMediaInDownloadsStore(false, false, 30));
        assertFalse(DownloadController.shouldTrackOpenedMediaInDownloadsStore(false, false, 3599));
    }
}
