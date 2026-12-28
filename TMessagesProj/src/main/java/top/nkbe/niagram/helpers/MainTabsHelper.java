package top.nkbe.niagram.helpers;

import android.annotation.SuppressLint;
import android.content.SharedPreferences;
import android.view.Gravity;

import java.util.ArrayList;

import top.nkbe.niagram.config.NyaConfig;

public final class MainTabsHelper {
    public static final int MAIN_TABS_HEIGHT = 56;
    public static final int MAIN_TABS_MARGIN = 8;
    public static final int MAIN_TABS_MARGIN_COMPACT = 4;
    public static final int FILTER_TABS_HEIGHT = 36;
    public static final int TAB_WIDTH = 80;
    public static final int TAB_PADDING = 4;

    public static final int ALIGN_CENTER = 0;
    public static final int ALIGN_LEFT = 1;
    public static final int ALIGN_RIGHT = 2;

    public static final int INDEX_CHATS = 0;
    public static final int INDEX_NEWS = 1;
    public static final int INDEX_CONTACTS = 2;
    public static final int INDEX_SETTINGS = 3;
    public static final int INDEX_CALLS = 4;
    public static final int INDEX_PROFILE = 5;

    private MainTabsHelper() {
    }

    public static boolean isMainTabsShowTitles() {
        final SharedPreferences prefs = NyaConfig.getPreferences();
        if (!prefs.contains("MainTabsShowTitles") && NyaConfig.INSTANCE.getMainTabsHideTitles().Bool()) {
            return false;
        }
        return NyaConfig.INSTANCE.getMainTabsShowTitles().Bool();
    }

    public static void setMainTabsShowTitles(boolean show) {
        NyaConfig.INSTANCE.getMainTabsShowTitles().setConfigBool(show);
        NyaConfig.INSTANCE.getMainTabsHideTitles().setConfigBool(!show);
    }

    public static boolean isMainTabsHideTitleStyle() {
        return !isMainTabsShowTitles();
    }

    public static int getMainTabsHeight() {
        return isMainTabsHideTitleStyle() ? FILTER_TABS_HEIGHT : MAIN_TABS_HEIGHT;
    }

    public static int getMainTabsMargin() {
        return isMainTabsHideTitleStyle() ? MAIN_TABS_MARGIN_COMPACT : MAIN_TABS_MARGIN;
    }

    public static int getMainTabsHeightWithMargins() {
        return getMainTabsHeight() + getMainTabsMargin() * 2;
    }

    public static boolean isNewsTabShown() {
        return NyaConfig.INSTANCE.getMainTabsShowNews().Bool();
    }

    public static boolean isContactsTabShown() {
        final SharedPreferences prefs = NyaConfig.getPreferences();
        if (!prefs.contains("MainTabsShowContacts") && NyaConfig.INSTANCE.getMainTabsHideContacts().Bool()) {
            return false;
        }
        return NyaConfig.INSTANCE.getMainTabsShowContacts().Bool();
    }

    public static void setContactsTabShown(boolean show) {
        NyaConfig.INSTANCE.getMainTabsShowContacts().setConfigBool(show);
        NyaConfig.INSTANCE.getMainTabsHideContacts().setConfigBool(!show);
    }

    public static boolean isContactsTabHidden() {
        return !isContactsTabShown();
    }

    public static boolean isCallsTabShown() {
        return NyaConfig.INSTANCE.getMainTabsShowCalls().Bool();
    }

    public static boolean isSettingsTabShown() {
        return NyaConfig.INSTANCE.getMainTabsShowSettings().Bool();
    }

    public static boolean isProfileTabShown() {
        return NyaConfig.INSTANCE.getMainTabsShowProfile().Bool();
    }

    public static boolean isSearchButtonShown() {
        return NyaConfig.INSTANCE.getMainTabsShowSearch().Bool();
    }

    public static boolean isSettingsOnNegativeOne() {
        return NyaConfig.INSTANCE.getMainTabsSettingsOnNegativeOne().Bool();
    }

    public static boolean isHidePermissionWarning() {
        return NyaConfig.INSTANCE.getMainTabsHidePermissionWarning().Bool();
    }

    public static boolean isLongPressChatsRecent() {
        return NyaConfig.INSTANCE.getMainTabsLongPressChatsRecent().Bool();
    }

    public static int getButtonWidthPercent() {
        int val = NyaConfig.INSTANCE.getMainTabsButtonWidth().Int();
        if (val < 0) return 0;
        if (val > 100) return 100;
        return val;
    }

    @SuppressLint("RtlHardcoded")
    public static int getAlignmentGravity() {
        return switch (NyaConfig.INSTANCE.getMainTabsAlignment().Int()) {
            case ALIGN_LEFT -> Gravity.LEFT;
            case ALIGN_RIGHT -> Gravity.RIGHT;
            default -> Gravity.CENTER_HORIZONTAL;
        };
    }

    public static int[] buildPagerTabIndices() {
        if (NyaConfig.INSTANCE.getHideBottomNavigationBar().Bool()) {
            return isSettingsOnNegativeOne()
                    ? new int[]{INDEX_SETTINGS, INDEX_CHATS}
                    : new int[]{INDEX_CHATS};
        }
        final ArrayList<Integer> list = new ArrayList<>(6);
        if (isNewsTabShown()) {
            list.add(INDEX_NEWS);
        }
        if (isSettingsOnNegativeOne()) {
            list.add(INDEX_SETTINGS);
        }
        list.add(INDEX_CHATS);
        if (isContactsTabShown()) {
            list.add(INDEX_CONTACTS);
        }
        if (isCallsTabShown()) {
            list.add(INDEX_CALLS);
        }
        if (isSettingsTabShown() && !isSettingsOnNegativeOne()) {
            list.add(INDEX_SETTINGS);
        }
        if (isProfileTabShown()) {
            list.add(INDEX_PROFILE);
        }
        final int[] result = new int[list.size()];
        for (int i = 0; i < list.size(); i++) {
            result[i] = list.get(i);
        }
        return result;
    }

    private static int findPosition(int tabIndex) {
        final int[] indices = buildPagerTabIndices();
        for (int i = 0; i < indices.length; i++) {
            if (indices[i] == tabIndex) {
                return i;
            }
        }
        return -1;
    }

    public static String getLayoutSignature() {
        return NyaConfig.INSTANCE.getHideBottomNavigationBar().Bool() + "|"
                + isNewsTabShown() + "|"
                + isContactsTabShown() + "|"
                + isCallsTabShown() + "|"
                + isSettingsTabShown() + "|"
                + isProfileTabShown() + "|"
                + isSearchButtonShown() + "|"
                + isSettingsOnNegativeOne() + "|"
                + isMainTabsShowTitles() + "|"
                + getButtonWidthPercent() + "|"
                + NyaConfig.INSTANCE.getMainTabsAlignment().Int() + "|"
                + NyaConfig.INSTANCE.getMainTabsLiquidGlass().Bool();
    }

    public static void resetToDefaults() {
        NyaConfig.INSTANCE.getMainTabsShowNews().setConfigBool(true);
        setContactsTabShown(true);
        NyaConfig.INSTANCE.getMainTabsShowCalls().setConfigBool(false);
        NyaConfig.INSTANCE.getMainTabsShowSettings().setConfigBool(true);
        NyaConfig.INSTANCE.getMainTabsShowProfile().setConfigBool(true);
        NyaConfig.INSTANCE.getMainTabsShowSearch().setConfigBool(false);
        setMainTabsShowTitles(true);
        NyaConfig.INSTANCE.getMainTabsButtonWidth().setConfigInt(0);
        NyaConfig.INSTANCE.getMainTabsAlignment().setConfigInt(ALIGN_CENTER);
        NyaConfig.INSTANCE.getMainTabsHidePermissionWarning().setConfigBool(false);
        NyaConfig.INSTANCE.getMainTabsLongPressChatsRecent().setConfigBool(true);
        NyaConfig.INSTANCE.getMainTabsSettingsOnNegativeOne().setConfigBool(false);
        NyaConfig.INSTANCE.getMainTabsLiquidGlass().setConfigBool(true);
        NyaConfig.INSTANCE.getHideBottomNavigationBar().setConfigBool(false);
    }

    public static int getNewsPosition() {
        return findPosition(INDEX_NEWS);
    }

    public static int getChatsPosition() {
        int pos = findPosition(INDEX_CHATS);
        return Math.max(0, pos);
    }

    public static int getContactsPosition() {
        return findPosition(INDEX_CONTACTS);
    }

    public static int getCallsOrSettingsPosition() {
        int calls = findPosition(INDEX_CALLS);
        if (calls >= 0) return calls;
        return findPosition(INDEX_SETTINGS);
    }

    public static int getProfilePosition() {
        return findPosition(INDEX_PROFILE);
    }

    public static int getFragmentsCount() {
        return buildPagerTabIndices().length;
    }

    public static int getTabsViewWidth() {
        return TAB_WIDTH * getFragmentsCount() + (getMainTabsMargin() + TAB_PADDING) * 2;
    }
}
