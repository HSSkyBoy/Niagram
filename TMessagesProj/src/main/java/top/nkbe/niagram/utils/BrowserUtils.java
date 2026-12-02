/*
 * This is the source code of OctoGram for Android
 * It is licensed under GNU GPL v2 or later.
 * You should have received a copy of the license in this archive (see LICENSE).
 *
 * Copyright OctoGram, 2023-2025.
 */

package top.nkbe.niagram.utils;

import static org.telegram.messenger.LocaleController.getString;

import android.app.Activity;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.browser.Browser;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.LaunchActivity;

public class BrowserUtils {
    public static void openBrowserHome(int currentAccount, OnHomePageOpened callback, boolean forceInAppBrowser) {
        Activity activity = LaunchActivity.instance;
        if (activity == null) {
            BaseFragment lastFragment = LaunchActivity.getLastFragment();
            if (lastFragment != null) {
                activity = lastFragment.getParentActivity();
            }
        }
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            return;
        }

        final String url = getDefaultBrowserHome();
        if (MessagesController.getInstance(currentAccount).isWebBrowserInAppEnabled()) {
            if (callback != null) {
                callback.onHomePageOpened();
            }

            Browser.openUrl(activity, url);
            return;
        }

        if (forceInAppBrowser) {
            if (callback != null) {
                callback.onHomePageOpened();
            }

            if (!Browser.openInTelegramBrowser(activity, url, null)) {
                Browser.openUrl(activity, url);
            }
            return;
        }

        AlertDialog.Builder alertBuilder = new AlertDialog.Builder(activity);
        alertBuilder.setTitle(getString(R.string.TgBrowserOpenFail));
        alertBuilder.setMessage(getString(R.string.TgBrowserOpenFail_Desc));
        alertBuilder.setPositiveButton(getString(R.string.Enable), (__, ___) -> MessagesController.getInstance(currentAccount).toggleWebBrowserInAppEnabled());
        alertBuilder.setNegativeButton(getString(R.string.Cancel), null);
        alertBuilder.show();
    }

    public static String getDefaultBrowserHome() {
        int engineType = SharedConfig.searchEngineType + 1;
        String searchUrl = getString("SearchEngine" + engineType + "SearchURL");
        String host = AndroidUtilities.getHostAuthority(searchUrl);
        return "https://" + host;
    }

    public interface OnHomePageOpened {
        void onHomePageOpened();
    }
}
