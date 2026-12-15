package top.nkbe.niagram.helpers;

import org.junit.Test;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class MainTabsHelperTest {

    @Test
    public void defaultNewsTab_isShownAndOrderedFirst() {
        MainTabsHelper.resetToDefaults();

        assertTrue(MainTabsHelper.isNewsTabShown());
        assertEquals(0, MainTabsHelper.getNewsPosition());
        assertArrayEquals(
                new int[]{
                        MainTabsHelper.INDEX_NEWS,
                        MainTabsHelper.INDEX_CHATS,
                        MainTabsHelper.INDEX_CONTACTS,
                        MainTabsHelper.INDEX_SETTINGS,
                        MainTabsHelper.INDEX_PROFILE
                },
                MainTabsHelper.buildPagerTabIndices()
        );
    }
}
