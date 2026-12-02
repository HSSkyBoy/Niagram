package top.nkbe.niagram.settings;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.BuildConfig;
import org.telegram.messenger.BuildVars;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.browser.Browser;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeDescription;
import org.telegram.ui.Cells.TextCell;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;

import java.util.ArrayList;

import top.nkbe.niagram.DatacenterActivity;
import top.nkbe.niagram.ui.cells.HeaderCell;
import top.nkbe.niagram.utils.AndroidUtil;

public class NekoAboutActivity extends BaseNekoSettingsActivity {

    private static final int TYPE_HERO = 100;

    private int heroRow;
    private int heroDividerRow;

    private int communityHeaderRow;
    private int xChannelRow;
    private int channelRow;
    private int channelTipsRow;
    private int communityDividerRow;

    private int developmentHeaderRow;
    private int sourceCodeRow;
    private int translationRow;
    private int developmentDividerRow;

    private int diagnosticsHeaderRow;
    private int datacenterStatusRow;

    private AppInfoHeroCell heroCell;

    @Override
    protected void updateRows() {
        super.updateRows();

        heroRow = addRow();
        heroDividerRow = addRow();

        communityHeaderRow = addRow();
        xChannelRow = addRow();
        channelRow = addRow();
        channelTipsRow = addRow();
        communityDividerRow = addRow();

        developmentHeaderRow = addRow();
        sourceCodeRow = addRow();
        translationRow = addRow();
        developmentDividerRow = addRow();

        diagnosticsHeaderRow = addRow();
        datacenterStatusRow = addRow();
    }

    @Override
    protected String getActionBarTitle() {
        return getString(R.string.About);
    }

    @Override
    public ArrayList<ThemeDescription> getThemeDescriptions() {
        ArrayList<ThemeDescription> themeDescriptions = super.getThemeDescriptions();
        themeDescriptions.add(new ThemeDescription(null, 0, null, null, null, () -> {
            if (heroCell != null) {
                heroCell.updateColors();
            }
            if (listAdapter != null) {
                listAdapter.notifyDataSetChanged();
            }
        }, Theme.key_windowBackgroundWhite));
        return themeDescriptions;
    }

    @Override
    protected void onItemClick(View view, int position, float x, float y) {
        if (position == xChannelRow) {
            MessagesController.getInstance(currentAccount).openByUserName("niagramx_channel", NekoAboutActivity.this, 1);
        } else if (position == channelRow) {
            MessagesController.getInstance(currentAccount).openByUserName("NiagramX", NekoAboutActivity.this, 1);
        } else if (position == channelTipsRow) {
            MessagesController.getInstance(currentAccount).openByUserName("NagramTips", NekoAboutActivity.this, 1);
        } else if (position == translationRow) {
            Browser.openUrl(getParentActivity(), "https://crowdin.com/project/NagramX");
        } else if (position == sourceCodeRow) {
            Browser.openUrl(getParentActivity(), "https://github.com/HSSkyBoy/Niagram");
        } else if (position == datacenterStatusRow) {
            presentFragment(new DatacenterActivity(0));
        }
    }

    @Override
    protected BaseListAdapter createAdapter(Context context) {
        return new ListAdapter(context);
    }

    private class ListAdapter extends BaseListAdapter {

        public ListAdapter(Context context) {
            super(context);
        }

        @Override
        public boolean isEnabled(RecyclerView.ViewHolder holder) {
            if (holder.getItemViewType() == TYPE_HERO) {
                return false;
            }
            return super.isEnabled(holder);
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            if (viewType == TYPE_HERO) {
                AppInfoHeroCell cell = new AppInfoHeroCell(mContext);
                heroCell = cell;
                cell.setLayoutParams(new RecyclerView.LayoutParams(RecyclerView.LayoutParams.MATCH_PARENT, RecyclerView.LayoutParams.WRAP_CONTENT));
                return new RecyclerListView.Holder(cell);
            }
            return super.onCreateViewHolder(parent, viewType);
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position, boolean partial) {
            switch (holder.getItemViewType()) {
                case TYPE_HERO: {
                    AppInfoHeroCell cell = (AppInfoHeroCell) holder.itemView;
                    heroCell = cell;
                    cell.updateColors();
                    break;
                }
                case TYPE_SHADOW: {
                    holder.itemView.setBackground(null);
                    break;
                }
                case TYPE_HEADER: {
                    HeaderCell headerCell = (HeaderCell) holder.itemView;
                    if (position == communityHeaderRow) {
                        headerCell.setText(getString(R.string.NekoAboutSectionCommunity));
                    } else if (position == developmentHeaderRow) {
                        headerCell.setText(getString(R.string.NekoAboutSectionDevelopment));
                    } else if (position == diagnosticsHeaderRow) {
                        headerCell.setText(getString(R.string.NekoAboutSectionDiagnostics));
                    }
                    break;
                }
                case TYPE_TEXT: {
                    TextCell textCell = (TextCell) holder.itemView;
                    if (position == xChannelRow) {
                        textCell.setTextAndValueAndColorfulIcon(getString(R.string.XChannel), "@NiagramX_Channel", false, R.drawable.msg_channel, 0xFF3CCFFF, 0xFF007AFF, true);
                    } else if (position == channelRow) {
                        textCell.setTextAndValueAndColorfulIcon(getString(R.string.OfficialChannel), "@NiagramX", false, R.drawable.msg_channel, 0xFF4B8DF8, 0xFF2D5FE0, true);
                    } else if (position == channelTipsRow) {
                        textCell.setTextAndValueAndColorfulIcon(getString(R.string.TipsChannel), "@NagramTips", false, R.drawable.msg_help, 0xFFF5B223, 0xFFE68411, false);
                    } else if (position == sourceCodeRow) {
                        textCell.setTextAndValueAndColorfulIcon(getString(R.string.SourceCode), "GitHub", false, R.drawable.msg_pin_code, 0xFF9C6BFF, 0xFF6552FF, translationRow != -1);
                    } else if (position == translationRow) {
                        textCell.setTextAndValueAndColorfulIcon(getString(R.string.TransSite), "Crowdin", false, R.drawable.msg_translate, 0xFF55CA47, 0xFF27B434, false);
                    } else if (position == datacenterStatusRow) {
                        textCell.setTextAndValueAndColorfulIcon(getString(R.string.DatacenterStatus), null, false, R.drawable.msg_stats, 0xFFF38B31, 0xFFE26314, false);
                    }
                    break;
                }
            }
        }

        @Override
        public int getItemViewType(int position) {
            if (position == heroRow) {
                return TYPE_HERO;
            } else if (position == heroDividerRow || position == communityDividerRow || position == developmentDividerRow) {
                return TYPE_SHADOW;
            } else if (position == communityHeaderRow || position == developmentHeaderRow || position == diagnosticsHeaderRow) {
                return TYPE_HEADER;
            }
            return TYPE_TEXT;
        }
    }

    private class AppInfoHeroCell extends LinearLayout {

        private final View iconBorderView;
        private final GradientDrawable iconBorderDrawable;
        private final TextView titleView;
        private final TextView versionBadgeView;
        private final GradientDrawable versionBadgeBackground;
        private final TextView taglineView;

        public AppInfoHeroCell(Context context) {
            super(context);
            setOrientation(LinearLayout.VERTICAL);
            setGravity(Gravity.CENTER_HORIZONTAL);
            setPadding(dp(24), dp(26), dp(24), dp(24));

            FrameLayout iconWrapper = new FrameLayout(context);
            addView(iconWrapper, LayoutHelper.createLinear(68, 68, Gravity.CENTER_HORIZONTAL));

            ImageView iconView = new ImageView(context);
            iconView.setScaleType(ImageView.ScaleType.FIT_XY);
            Drawable bg = ContextCompat.getDrawable(context, R.drawable.icon_launcher_background);
            Drawable fg = ContextCompat.getDrawable(context, R.drawable.icon_launcher_foreground);
            if (bg != null && fg != null) {
                LayerDrawable layered = new LayerDrawable(new Drawable[]{bg.mutate(), fg.mutate()});
                layered.setLayerInset(1, -dp(11), -dp(11), -dp(11), -dp(11));
                iconView.setImageDrawable(layered);
            } else {
                iconView.setImageResource(R.mipmap.icon_launcher);
            }
            iconView.setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(18));
                }
            });
            iconView.setClipToOutline(true);
            iconWrapper.addView(iconView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

            iconBorderDrawable = new GradientDrawable();
            iconBorderDrawable.setColor(Color.TRANSPARENT);
            iconBorderDrawable.setCornerRadius(dp(18));
            iconBorderView = new View(context);
            iconBorderView.setBackground(iconBorderDrawable);
            iconWrapper.addView(iconBorderView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

            iconWrapper.setOnClickListener(v -> {
                v.animate().cancel();
                v.setScaleX(0.92f);
                v.setScaleY(0.92f);
                v.animate().scaleX(1f).scaleY(1f).setDuration(240).start();
            });

            titleView = new TextView(context);
            titleView.setText(getString(R.string.AppName));
            titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 21);
            titleView.setTypeface(AndroidUtilities.bold());
            titleView.setGravity(Gravity.CENTER);
            addView(titleView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 0, 14, 0, 0));

            versionBadgeBackground = new GradientDrawable();
            versionBadgeBackground.setCornerRadius(dp(100));

            versionBadgeView = new TextView(context);
            String cleanVersion = "release".equals(BuildConfig.BUILD_TYPE) && !BuildVars.LOGS_ENABLED
                    ? BuildConfig.VERSION_NAME.split("-")[0]
                    : BuildConfig.VERSION_NAME;
            versionBadgeView.setText("v" + cleanVersion + " (" + BuildConfig.VERSION_CODE + ")");
            versionBadgeView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
            versionBadgeView.setTypeface(AndroidUtilities.bold());
            versionBadgeView.setPadding(dp(12), dp(5), dp(12), dp(5));
            versionBadgeView.setBackground(versionBadgeBackground);
            versionBadgeView.setGravity(Gravity.CENTER);
            versionBadgeView.setOnClickListener(v -> {
                AndroidUtilities.addToClipboard(AndroidUtil.getVersionText());
                BulletinFactory.of(NekoAboutActivity.this).createCopyBulletin(getString(R.string.TextCopied), resourcesProvider).show();
            });
            addView(versionBadgeView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 0, 8, 0, 0));

            taglineView = new TextView(context);
            taglineView.setText(getString(R.string.NekoAboutTagline));
            taglineView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            taglineView.setGravity(Gravity.CENTER);
            addView(taglineView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 0, 10, 0, 0));

            updateColors();
        }

        void updateColors() {
            boolean isDark = Theme.isCurrentThemeDark();
            iconBorderDrawable.setStroke(dp(1), ColorUtils.setAlphaComponent(isDark ? Color.WHITE : Color.BLACK, isDark ? 26 : 16));
            titleView.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
            int accentColor = getThemedColor(Theme.key_windowBackgroundWhiteValueText);
            versionBadgeView.setTextColor(accentColor);
            versionBadgeBackground.setColor(ColorUtils.setAlphaComponent(accentColor, isDark ? 38 : 24));
            versionBadgeView.setForeground(Theme.createRadSelectorDrawable(0, getThemedColor(Theme.key_listSelector), 20, 20));
            taglineView.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText));
        }
    }
}
