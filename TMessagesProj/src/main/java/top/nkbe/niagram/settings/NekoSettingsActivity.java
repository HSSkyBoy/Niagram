package top.nkbe.niagram.settings;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.text.Editable;
import android.text.InputType;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.graphics.ColorUtils;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.SendMessagesHelper;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.ActionBarMenu;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeDescription;
import org.telegram.ui.BasePermissionsActivity;
import org.telegram.ui.Cells.SettingsSearchCell;
import org.telegram.ui.Cells.TextCell;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.DocumentSelectActivity;
import org.telegram.ui.LaunchActivity;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Locale;
import java.util.UUID;

import top.nkbe.niagram.config.NyaConfig;
import top.nkbe.niagram.helpers.AppRestartHelper;
import top.nkbe.niagram.helpers.CloudSettingsHelper;
import top.nkbe.niagram.helpers.PasscodeHelper;
import top.nkbe.niagram.helpers.SettingsBackupHelper;
import top.nkbe.niagram.helpers.SettingsHelper;
import top.nkbe.niagram.helpers.SettingsSearchResult;
import top.nkbe.niagram.ui.cells.HeaderCell;
import top.nkbe.niagram.utils.AlertUtil;

public class NekoSettingsActivity extends BaseNekoSettingsActivity {

    private static final int MENU_SYNC = 2;

    private static final int TYPE_SEARCH = 100;
    private static final int TYPE_SEARCH_RESULT = 101;
    private static final int TYPE_SEARCH_EMPTY = 102;

    private int searchRow;
    private int searchResultsHeaderRow;
    private int searchEmptyRow;
    private int searchResultsStartRow;
    private int searchResultsEndRow;

    private int categoriesHeaderRow;
    private int generalRow;
    private int appearanceRow;
    private int translatorRow;
    private int chatRow;
    private int ghostRow;
    private int spyRow;
    private int passcodeRow;
    private int experimentRow;
    private int categoriesEndRow;

    private int managementHeaderRow;
    private int vaultRow;
    private int importSettingsRow;
    private int exportSettingsRow;
    private int resetSettingsRow;
    private int appRestartRow;
    private int nSettingsEndRow;

    private int aboutRow;

    private ArrayList<SettingsSearchResult> allSearchResults;
    private final ArrayList<SettingsSearchResult> filteredResults = new ArrayList<>();
    private String searchQuery = "";
    private SearchCapsuleCell searchBarCell;

    @Override
    protected void updateRows() {
        super.updateRows();

        searchRow = addRow();

        if (!TextUtils.isEmpty(searchQuery)) {
            categoriesHeaderRow = -1;
            generalRow = -1;
            appearanceRow = -1;
            chatRow = -1;
            ghostRow = -1;
            spyRow = -1;
            translatorRow = -1;
            passcodeRow = -1;
            experimentRow = -1;
            categoriesEndRow = -1;

            managementHeaderRow = -1;
            vaultRow = -1;
            exportSettingsRow = -1;
            importSettingsRow = -1;
            resetSettingsRow = -1;
            appRestartRow = -1;
            nSettingsEndRow = -1;

            aboutRow = -1;

            searchResultsHeaderRow = addRow();
            if (filteredResults.isEmpty()) {
                searchEmptyRow = addRow();
                searchResultsStartRow = -1;
                searchResultsEndRow = -1;
            } else {
                searchEmptyRow = -1;
                searchResultsStartRow = addRow();
                for (int i = 1; i < filteredResults.size(); i++) {
                    addRow();
                }
                searchResultsEndRow = searchResultsStartRow + filteredResults.size();
            }
            return;
        }

        searchResultsHeaderRow = -1;
        searchEmptyRow = -1;
        searchResultsStartRow = -1;
        searchResultsEndRow = -1;

        categoriesHeaderRow = addRow();
        generalRow = addRow();
        appearanceRow = addRow();
        chatRow = addRow();
        ghostRow = addRow();
        spyRow = addRow();
        translatorRow = addRow();
        if (!PasscodeHelper.isSettingsHidden()) {
            passcodeRow = addRow();
        } else {
            passcodeRow = -1;
        }
        experimentRow = addRow();
        categoriesEndRow = addRow();

        managementHeaderRow = addRow();
        vaultRow = addRow();
        exportSettingsRow = addRow();
        importSettingsRow = addRow();
        resetSettingsRow = addRow();
        appRestartRow = addRow();
        nSettingsEndRow = addRow();

        aboutRow = addRow();
    }

    @Override
    public View createView(Context context) {
        View view = super.createView(context);

        ActionBarMenu menu = actionBar.createMenu();
        menu.addItem(MENU_SYNC, R.drawable.cloud_sync, resourcesProvider);

        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    if (!searchQuery.isEmpty() && searchBarCell != null) {
                        searchBarCell.clearSearch(true);
                    } else {
                        finishFragment();
                    }
                } else if (id == MENU_SYNC) {
                    CloudSettingsHelper.getInstance().showDialog(NekoSettingsActivity.this);
                }
            }
        });

        return view;
    }

    private void ensureSearchIndex() {
        if (allSearchResults != null) {
            return;
        }
        String nTitle = getString(R.string.NekoSettings);
        String categoriesTitle = getString(R.string.Categories);
        ArrayList<SettingsSearchResult> indexed = new ArrayList<>();
        indexed.add(new SettingsSearchResult(-1001, getString(R.string.General), nTitle, categoriesTitle, R.drawable.msg_theme, () -> presentFragment(new NekoGeneralSettingsActivity())));
        indexed.add(new SettingsSearchResult(-1009, getString(R.string.Appearance), nTitle, categoriesTitle, R.drawable.msg_palette, () -> presentFragment(new NekoAppearanceSettingsActivity())));
        indexed.add(new SettingsSearchResult(-1002, getString(R.string.Chat), nTitle, categoriesTitle, R.drawable.msg_discussion, () -> presentFragment(new NekoChatSettingsActivity())));
        indexed.add(new SettingsSearchResult(-1003, getString(R.string.GhostMode), nTitle, categoriesTitle, R.drawable.ayu_ghost_solar, () -> presentFragment(new GhostModeActivity())));
        indexed.add(new SettingsSearchResult(-1004, getString(R.string.SpyMode), nTitle, categoriesTitle, R.drawable.spy_mode_solar, () -> presentFragment(new SpyModeActivity())));
        indexed.add(new SettingsSearchResult(-1005, getString(R.string.TranslatorSettings), nTitle, categoriesTitle, R.drawable.ic_translate, () -> presentFragment(new NekoTranslatorSettingsActivity())));
        if (!PasscodeHelper.isSettingsHidden()) {
            indexed.add(new SettingsSearchResult(-1006, getString(R.string.PasscodeNeko), nTitle, categoriesTitle, R.drawable.msg_permissions, () -> presentFragment(new NekoPasscodeSettingsActivity())));
        }
        indexed.add(new SettingsSearchResult(-1007, getString(R.string.Experimental), nTitle, categoriesTitle, R.drawable.msg_fave, () -> presentFragment(new NekoExperimentalSettingsActivity())));
        indexed.add(new SettingsSearchResult(-1008, getString(R.string.About), nTitle, null, R.drawable.msg_info, () -> presentFragment(new NekoAboutActivity())));
        indexed.add(new SettingsSearchResult(-1010, getString(R.string.VaultTitle), nTitle, getString(R.string.SettingsManagement), R.drawable.msg_secret_solar, () -> presentFragment(new top.nkbe.niagram.vault.ui.VaultHomeActivity())));

        indexed.addAll(SettingsHelper.onCreateSearchArray(fragment -> AndroidUtilities.runOnUIThread(() -> {
            try {
                presentFragment(fragment);
            } catch (Exception ignore) {
            }
        })));
        allSearchResults = indexed;
    }

    private void applySearchFilter(String rawQuery) {
        String q = rawQuery == null ? "" : rawQuery.toLowerCase(Locale.ROOT).trim();
        if (q.equals(searchQuery)) {
            return;
        }
        int oldCount = listAdapter != null ? listAdapter.getItemCount() : rowCount;
        searchQuery = q;

        filteredResults.clear();
        if (!searchQuery.isEmpty()) {
            ensureSearchIndex();
            String[] parts = searchQuery.split("\\s+");
            for (SettingsSearchResult item : allSearchResults) {
                String title = item.searchTitle == null ? "" : item.searchTitle.toLowerCase(Locale.ROOT);
                String section = item.path2 == null ? "" : item.path2.toLowerCase(Locale.ROOT);
                boolean ok = true;
                for (String p : parts) {
                    if (p.isEmpty()) {
                        continue;
                    }
                    if (!title.contains(p) && !section.contains(p)) {
                        ok = false;
                        break;
                    }
                }
                if (ok) {
                    filteredResults.add(item);
                }
            }
        }

        updateRows();
        if (listAdapter != null) {
            int oldBodyCount = Math.max(0, oldCount - 1);
            int newBodyCount = Math.max(0, rowCount - 1);
            int common = Math.min(oldBodyCount, newBodyCount);
            if (common > 0) {
                listAdapter.notifyItemRangeChanged(1, common);
            }
            if (newBodyCount > oldBodyCount) {
                listAdapter.notifyItemRangeInserted(1 + common, newBodyCount - oldBodyCount);
            } else if (oldBodyCount > newBodyCount) {
                listAdapter.notifyItemRangeRemoved(1 + common, oldBodyCount - newBodyCount);
            }
            if (listView != null) {
                listView.invalidateItemDecorations();
            }
        }
    }

    @Override
    protected String getActionBarTitle() {
        return getString(R.string.NekoSettings);
    }

    @Override
    public void onPause() {
        super.onPause();
        if (searchBarCell != null) {
            searchBarCell.unfocus(true);
        }
    }

    @Override
    public boolean onBackPressed(boolean invoked) {
        if (!searchQuery.isEmpty()) {
            if (invoked && searchBarCell != null) {
                searchBarCell.clearSearch(true);
            }
            return false;
        }
        return super.onBackPressed(invoked);
    }

    @Override
    public ArrayList<ThemeDescription> getThemeDescriptions() {
        ArrayList<ThemeDescription> themeDescriptions = super.getThemeDescriptions();
        themeDescriptions.add(new ThemeDescription(null, 0, null, null, null, () -> {
            if (searchBarCell != null) {
                searchBarCell.updateColors();
            }
            if (listAdapter != null) {
                listAdapter.notifyDataSetChanged();
            }
        }, Theme.key_windowBackgroundWhite));
        return themeDescriptions;
    }

    @SuppressLint("ApplySharedPref")
    @Override
    protected void onItemClick(View view, int position, float x, float y) {
        if (searchResultsStartRow >= 0 && position >= searchResultsStartRow && position < searchResultsEndRow) {
            int idx = position - searchResultsStartRow;
            if (idx >= 0 && idx < filteredResults.size()) {
                SettingsSearchResult r = filteredResults.get(idx);
                if (searchBarCell != null) {
                    AndroidUtilities.hideKeyboard(searchBarCell.searchField);
                }
                if (r.openRunnable != null) {
                    r.openRunnable.run();
                }
            }
            return;
        }
        if (searchBarCell != null) {
            AndroidUtilities.hideKeyboard(searchBarCell.searchField);
        }
        if (position == chatRow) {
            presentFragment(new NekoChatSettingsActivity());
        } else if (position == generalRow) {
            presentFragment(new NekoGeneralSettingsActivity());
        } else if (position == appearanceRow) {
            presentFragment(new NekoAppearanceSettingsActivity());
        } else if (position == ghostRow) {
            presentFragment(new GhostModeActivity());
        } else if (position == spyRow) {
            presentFragment(new SpyModeActivity());
        } else if (position == passcodeRow) {
            presentFragment(new NekoPasscodeSettingsActivity());
        } else if (position == experimentRow) {
            presentFragment(new NekoExperimentalSettingsActivity());
        } else if (position == translatorRow) {
            presentFragment(new NekoTranslatorSettingsActivity());
        } else if (position == aboutRow) {
            presentFragment(new NekoAboutActivity());
        } else if (position == importSettingsRow) {
            if (Build.VERSION.SDK_INT >= 33) {
                openFilePicker();
            } else {
                DocumentSelectActivity activity = getDocumentSelectActivity(getParentActivity());
                if (activity != null) {
                    presentFragment(activity);
                }
            }
        } else if (position == resetSettingsRow) {
            AlertUtil.showConfirm(getParentActivity(),
                    getString(R.string.ResetSettingsAlert),
                    R.drawable.msg_reset,
                    getString(R.string.Reset),
                    true,
                    () -> {
                        ApplicationLoader.applicationContext.getSharedPreferences("nekocloud", Activity.MODE_PRIVATE).edit().clear().commit();
                        ApplicationLoader.applicationContext.getSharedPreferences("nekox_config", Activity.MODE_PRIVATE).edit().clear().commit();
                        NyaConfig.getPreferences().edit().clear().commit();
                        AppRestartHelper.triggerRebirth(getParentActivity(), new Intent(getParentActivity(), LaunchActivity.class));
                    });
        } else if (position == vaultRow) {
            presentFragment(new top.nkbe.niagram.vault.ui.VaultHomeActivity());
        } else if (position == exportSettingsRow) {
            SettingsBackupHelper.backupSettings(getParentActivity(), resourceProvider);
        } else if (position == appRestartRow) {
            AppRestartHelper.triggerRebirth(getParentActivity(), new Intent(getParentActivity(), LaunchActivity.class));
        }
    }

    @Override
    protected BaseListAdapter createAdapter(Context context) {
        return new ListAdapter(context);
    }

    private void bindColorfulRow(TextCell cell, CharSequence text, int resId, int colorTop, int colorBottom, boolean divider) {
        cell.setTextAndColorfulIcon(text, resId, colorTop, divider);
        cell.setColorfulIcon(colorTop, colorBottom, resId);
    }

    private class ListAdapter extends BaseListAdapter {

        public ListAdapter(Context context) {
            super(context);
        }

        @Override
        public boolean isEnabled(RecyclerView.ViewHolder holder) {
            int viewType = holder.getItemViewType();
            if (viewType == TYPE_SEARCH || viewType == TYPE_SEARCH_EMPTY) {
                return false;
            }
            if (viewType == TYPE_SEARCH_RESULT) {
                return true;
            }
            return super.isEnabled(holder);
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view;
            switch (viewType) {
                case TYPE_SEARCH: {
                    SearchCapsuleCell cell = new SearchCapsuleCell(mContext);
                    searchBarCell = cell;
                    view = cell;
                    break;
                }
                case TYPE_SEARCH_RESULT: {
                    view = new SettingsSearchCell(mContext);
                    break;
                }
                case TYPE_SEARCH_EMPTY: {
                    FrameLayout emptyContainer = new FrameLayout(mContext);
                    TextView emptyView = new TextView(mContext);
                    emptyView.setText(getString(R.string.NoResult));
                    emptyView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
                    emptyView.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText));
                    emptyView.setGravity(Gravity.CENTER);
                    emptyContainer.addView(emptyView, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER, 24, 36, 24, 36));
                    view = emptyContainer;
                    break;
                }
                default: {
                    return super.onCreateViewHolder(parent, viewType);
                }
            }
            view.setLayoutParams(new RecyclerView.LayoutParams(RecyclerView.LayoutParams.MATCH_PARENT, RecyclerView.LayoutParams.WRAP_CONTENT));
            return new RecyclerListView.Holder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position, boolean partial) {
            int viewType = holder.getItemViewType();
            switch (viewType) {
                case TYPE_SEARCH: {
                    SearchCapsuleCell cell = (SearchCapsuleCell) holder.itemView;
                    searchBarCell = cell;
                    cell.syncQuery(searchQuery);
                    cell.updateColors();
                    break;
                }
                case TYPE_SEARCH_RESULT: {
                    SettingsSearchCell cell = (SettingsSearchCell) holder.itemView;
                    int idx = position - searchResultsStartRow;
                    if (idx >= 0 && idx < filteredResults.size()) {
                        SettingsSearchResult r = filteredResults.get(idx);
                        String[] path = r.path2 != null ? new String[]{r.path1, r.path2} : new String[]{r.path1};
                        CharSequence titleToSet = r.searchTitle == null ? "" : r.searchTitle;
                        if (!searchQuery.isEmpty() && titleToSet.length() > 0) {
                            SpannableStringBuilder ss = new SpannableStringBuilder(titleToSet);
                            String lower = titleToSet.toString().toLowerCase(Locale.ROOT);
                            String[] parts = searchQuery.split("\\s+");
                            int highlightColor = getThemedColor(Theme.key_windowBackgroundWhiteBlueText4);
                            for (String p : parts) {
                                if (p.isEmpty()) {
                                    continue;
                                }
                                int foundFrom = 0;
                                while (true) {
                                    int found = lower.indexOf(p, foundFrom);
                                    if (found == -1) {
                                        break;
                                    }
                                    try {
                                        ss.setSpan(new ForegroundColorSpan(highlightColor), found, found + p.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                                    } catch (Exception ignore) {
                                    }
                                    foundFrom = found + p.length();
                                }
                            }
                            titleToSet = ss;
                        }
                        cell.setTextAndValueAndIcon(titleToSet, path, r.iconResId, idx < filteredResults.size() - 1);
                    }
                    break;
                }
                case TYPE_SEARCH_EMPTY: {
                    break;
                }
                case TYPE_HEADER: {
                    HeaderCell headerCell = (HeaderCell) holder.itemView;
                    if (position == categoriesHeaderRow) {
                        headerCell.setText(getString(R.string.Categories));
                    } else if (position == managementHeaderRow) {
                        headerCell.setText(getString(R.string.SettingsManagement));
                    } else if (position == searchResultsHeaderRow) {
                        headerCell.setText(getString(R.string.Search));
                    }
                    break;
                }
                case TYPE_SHADOW: {
                    holder.itemView.setBackground(null);
                    break;
                }
                case TYPE_TEXT: {
                    TextCell textCell = (TextCell) holder.itemView;
                    if (position == generalRow) {
                        bindColorfulRow(textCell, getString(R.string.General), R.drawable.msg_theme, 0xFF3CCFFF, 0xFF007AFF, true);
                    } else if (position == appearanceRow) {
                        bindColorfulRow(textCell, getString(R.string.Appearance), R.drawable.msg_palette, 0xFFFF6B9D, 0xFFE83B78, true);
                    } else if (position == chatRow) {
                        bindColorfulRow(textCell, getString(R.string.Chat), R.drawable.msg_discussion, 0xFF55CA47, 0xFF27B434, true);
                    } else if (position == ghostRow) {
                        bindColorfulRow(textCell, getString(R.string.GhostMode), R.drawable.ayu_ghost_solar, 0xFF9C6BFF, 0xFF6552FF, true);
                    } else if (position == spyRow) {
                        bindColorfulRow(textCell, getString(R.string.SpyMode), R.drawable.spy_mode_solar, 0xFF26B7F2, 0xFF1485DF, true);
                    } else if (position == translatorRow) {
                        bindColorfulRow(textCell, getString(R.string.TranslatorSettings), R.drawable.ic_translate, 0xFFF5B223, 0xFFE68411, true);
                    } else if (position == passcodeRow) {
                        bindColorfulRow(textCell, getString(R.string.PasscodeNeko), R.drawable.msg_permissions, 0xFFF5586C, 0xFFD9384D, true);
                    } else if (position == experimentRow) {
                        bindColorfulRow(textCell, getString(R.string.Experimental), R.drawable.msg_fave, 0xFFF58D32, 0xFFE36217, false);
                    } else if (position == vaultRow) {
                        bindColorfulRow(textCell, getString(R.string.VaultTitle), R.drawable.msg_secret_solar, 0xFF3FA7F5, 0xFF285CE8, true);
                    } else if (position == exportSettingsRow) {
                        bindColorfulRow(textCell, getString(R.string.BackupSettings), R.drawable.export_solar, 0xFF2ABFA4, 0xFF169E87, true);
                    } else if (position == importSettingsRow) {
                        bindColorfulRow(textCell, getString(R.string.ImportSettings), R.drawable.import_solar, 0xFF5B8DEF, 0xFF3F6BD8, true);
                    } else if (position == resetSettingsRow) {
                        bindColorfulRow(textCell, getString(R.string.ResetSettings), R.drawable.msg_reset_solar, 0xFFF45255, 0xFFDF3955, true);
                    } else if (position == appRestartRow) {
                        bindColorfulRow(textCell, getString(R.string.RestartApp), R.drawable.msg_retry_solar, 0xFFF38B31, 0xFFE26314, false);
                    } else if (position == aboutRow) {
                        bindColorfulRow(textCell, getString(R.string.About), R.drawable.msg_info, 0xFF3FA7F5, 0xFF1E7BE0, false);
                    }
                    break;
                }
            }
        }

        @Override
        public int getItemViewType(int position) {
            if (position == searchRow) {
                return TYPE_SEARCH;
            } else if (position == categoriesHeaderRow || position == managementHeaderRow || position == searchResultsHeaderRow) {
                return TYPE_HEADER;
            } else if (position == searchEmptyRow) {
                return TYPE_SEARCH_EMPTY;
            } else if (searchResultsStartRow >= 0 && position >= searchResultsStartRow && position < searchResultsEndRow) {
                return TYPE_SEARCH_RESULT;
            } else if (position == categoriesEndRow || position == nSettingsEndRow) {
                return TYPE_SHADOW;
            } else if (position == chatRow || position == generalRow || position == appearanceRow || position == ghostRow || position == spyRow || position == passcodeRow || position == experimentRow || position == translatorRow ||
                    position == vaultRow || position == importSettingsRow || position == exportSettingsRow || position == resetSettingsRow || position == appRestartRow ||
                    position == aboutRow) {
                return TYPE_TEXT;
            }
            return TYPE_SHADOW;
        }
    }

    private class SearchCapsuleCell extends FrameLayout {

        private final FrameLayout pillContainer;
        private final GradientDrawable pillBackground;
        private final ImageView searchIcon;
        final EditTextBoldCursor searchField;
        private final ImageView clearButton;
        private boolean ignoreTextChange;

        public SearchCapsuleCell(Context context) {
            super(context);
            setTag(RecyclerListView.TAG_NOT_SECTION);
            setPadding(dp(16), dp(6), dp(16), dp(10));

            pillBackground = new GradientDrawable();
            pillBackground.setCornerRadius(dp(21));

            pillContainer = new FrameLayout(context);
            pillContainer.setBackground(pillBackground);
            pillContainer.setOnClickListener(v -> focus());
            addView(pillContainer, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 42));

            boolean rtl = LocaleController.isRTL;
            searchIcon = new ImageView(context);
            searchIcon.setScaleType(ImageView.ScaleType.CENTER);
            searchIcon.setImageResource(R.drawable.ic_ab_search_solar);
            pillContainer.addView(searchIcon, LayoutHelper.createFrame(24, 24, (rtl ? Gravity.RIGHT : Gravity.LEFT) | Gravity.CENTER_VERTICAL, rtl ? 0 : 14, 0, rtl ? 14 : 0, 0));

            searchField = new EditTextBoldCursor(context);
            searchField.setHint(getString(R.string.Search));
            searchField.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
            searchField.setSingleLine(true);
            searchField.setBackground(null);
            searchField.setGravity((rtl ? Gravity.RIGHT : Gravity.LEFT) | Gravity.CENTER_VERTICAL);
            searchField.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
            searchField.setInputType(InputType.TYPE_CLASS_TEXT);
            searchField.setCursorSize(dp(18));
            searchField.setCursorWidth(1.5f);
            searchField.setFocusable(false);
            searchField.setFocusableInTouchMode(false);
            searchField.setCursorVisible(false);
            searchField.setOnClickListener(v -> focus());
            searchField.setOnFocusChangeListener((v, hasFocus) -> {
                if (!hasFocus) {
                    deactivateFieldIfEmpty();
                }
            });
            pillContainer.addView(searchField, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT, Gravity.CENTER_VERTICAL, rtl ? 42 : 46, 0, rtl ? 46 : 42, 0));

            clearButton = new ImageView(context);
            clearButton.setScaleType(ImageView.ScaleType.CENTER);
            clearButton.setImageResource(R.drawable.ic_close_white);
            clearButton.setVisibility(GONE);
            clearButton.setOnClickListener(v -> clearSearch(false));
            pillContainer.addView(clearButton, LayoutHelper.createFrame(32, 32, (rtl ? Gravity.LEFT : Gravity.RIGHT) | Gravity.CENTER_VERTICAL, 6, 0, 6, 0));

            searchField.setOnEditorActionListener((v, actionId, event) -> {
                if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                    unfocus(true);
                    return true;
                }
                return false;
            });

            searchField.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {
                }

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                }

                @Override
                public void afterTextChanged(Editable s) {
                    boolean empty = s == null || s.toString().trim().isEmpty();
                    clearButton.setVisibility(empty ? GONE : VISIBLE);
                    if (ignoreTextChange) {
                        return;
                    }
                    applySearchFilter(s != null ? s.toString() : "");
                }
            });

            updateColors();
        }

        void focus() {
            searchField.setFocusable(true);
            searchField.setFocusableInTouchMode(true);
            searchField.setCursorVisible(true);
            searchField.requestFocus();
            AndroidUtilities.showKeyboard(searchField);
        }

        private void deactivateFieldIfEmpty() {
            searchField.setCursorVisible(false);
            if (searchField.getText() == null || searchField.getText().length() == 0) {
                searchField.setFocusable(false);
                searchField.setFocusableInTouchMode(false);
            }
        }

        void unfocus(boolean hideKeyboard) {
            searchField.clearFocus();
            deactivateFieldIfEmpty();
            if (hideKeyboard) {
                AndroidUtilities.hideKeyboard(searchField);
            }
        }

        void clearSearch(boolean hideKeyboard) {
            searchField.setText("");
            if (hideKeyboard) {
                unfocus(true);
            } else {
                focus();
            }
        }

        void syncQuery(String query) {
            String target = query == null ? "" : query;
            String current = searchField.getText() != null ? searchField.getText().toString().trim() : "";
            if (!target.equalsIgnoreCase(current)) {
                ignoreTextChange = true;
                searchField.setText(target);
                searchField.setSelection(target.length());
                ignoreTextChange = false;
            }
            clearButton.setVisibility(target.isEmpty() ? GONE : VISIBLE);
        }

        void updateColors() {
            int pillFill = getThemedColor(Theme.key_windowBackgroundWhite);
            pillBackground.setColor(pillFill);
            boolean isDark = Theme.isCurrentThemeDark();
            if (isDark) {
                pillBackground.setStroke(dp(1), ColorUtils.setAlphaComponent(Color.WHITE, 22));
            } else {
                pillBackground.setStroke(dp(1), ColorUtils.setAlphaComponent(Color.BLACK, 12));
            }
            int iconColor = getThemedColor(Theme.key_windowBackgroundWhiteGrayIcon);
            searchIcon.setColorFilter(new PorterDuffColorFilter(iconColor, PorterDuff.Mode.SRC_IN));
            clearButton.setColorFilter(new PorterDuffColorFilter(iconColor, PorterDuff.Mode.SRC_IN));
            clearButton.setBackground(Theme.createSelectorDrawable(getThemedColor(Theme.key_listSelector), Theme.RIPPLE_MASK_CIRCLE_20DP));
            searchField.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
            searchField.setHintTextColor(getThemedColor(Theme.key_windowBackgroundWhiteHintText));
            searchField.setCursorColor(getThemedColor(Theme.key_windowBackgroundWhiteBlueText4));
        }
    }

    private DocumentSelectActivity getDocumentSelectActivity(Activity parent) {
        try {
            if (parent.checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
                parent.requestPermissions(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE}, BasePermissionsActivity.REQUEST_CODE_EXTERNAL_STORAGE);
                return null;
            }
        } catch (Throwable ignore) {
        }
        DocumentSelectActivity fragment = new DocumentSelectActivity(false);
        fragment.setMaxSelectedFiles(1);
        fragment.setAllowPhoto(false);
        fragment.setDelegate(new DocumentSelectActivity.DocumentSelectActivityDelegate() {
            @Override
            public void didSelectFiles(DocumentSelectActivity activity, ArrayList<String> files, String caption, boolean notify, int scheduleDate) {
                activity.finishFragment();
                SettingsBackupHelper.importSettings(parent, new File(files.get(0)));
            }

            @Override
            public void didSelectPhotos(ArrayList<SendMessagesHelper.SendingMediaInfo> photos, boolean notify, int scheduleDate) {
            }

            @Override
            public void startDocumentSelectActivity() {
            }
        });
        return fragment;
    }

    private void openFilePicker() {
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.setType("application/json");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        try {
            startActivityForResult(intent, 21);
        } catch (android.content.ActivityNotFoundException ex) {
            AlertUtil.showSimpleAlert(getParentActivity(), ex);
        }
    }

    @Override
    public void onActivityResultFragment(int requestCode, int resultCode, Intent data) {
        if (requestCode == 21 && resultCode == Activity.RESULT_OK && data != null) {
            Uri uri = data.getData();
            if (uri != null) {
                File cacheDir = AndroidUtilities.getCacheDir();
                String tempFile = UUID.randomUUID().toString().replace("-", "") + ".nekox-settings.json";
                File file = new File(cacheDir.getPath(), tempFile);
                try {
                    final InputStream inputStream = ApplicationLoader.applicationContext.getContentResolver().openInputStream(uri);
                    if (inputStream != null) {
                        OutputStream outputStream = new FileOutputStream(file);
                        final byte[] buffer = new byte[4 * 1024];
                        int read;
                        while ((read = inputStream.read(buffer)) != -1) {
                            outputStream.write(buffer, 0, read);
                        }
                        inputStream.close();
                        outputStream.flush();
                        outputStream.close();
                        SettingsBackupHelper.importSettings(getParentActivity(), file);
                    }
                } catch (Exception ignore) {
                }
            }
            super.onActivityResultFragment(requestCode, resultCode, data);
        }
    }
}
