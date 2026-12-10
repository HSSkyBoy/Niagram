package top.nkbe.niagram;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.Base64;
import android.util.SparseArray;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.graphics.ColorUtils;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.Emoji;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserObject;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.SerializedData;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.Components.AvatarDrawable;
import org.telegram.ui.Components.BackupImageView;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.ItemOptions;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.ProfileActivity;
import org.telegram.ui.TopicsFragment;

import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;

public class BackButtonMenuRecent {

    private static final int MAX_RECENT_DIALOGS = 25;

    private static final int CATEGORY_ALL = 0;
    private static final int CATEGORY_USERS = 1;
    private static final int CATEGORY_GROUPS = 2;
    private static final int CATEGORY_CHANNELS = 3;
    private static final int CATEGORY_BOTS = 4;

    private static final SharedPreferences preferences = ApplicationLoader.applicationContext.getSharedPreferences("nekorecentdialogs", Context.MODE_PRIVATE);
    private static final SparseArray<LinkedList<Long>> recentDialogs = new SparseArray<>();

    public static void addMenu(BaseFragment fragment, ItemOptions o) {
        addMenu(fragment, o, null);
    }

    public static void addMenu(BaseFragment fragment, ItemOptions o, View anchor) {
        if (fragment == null || o == null) return;
        final int currentAccount = fragment.getCurrentAccount();
        final LinkedList<Long> dialogs = getRecentDialogs(currentAccount);
        if (dialogs.isEmpty()) {
            return;
        }
        final Context context = fragment.getParentActivity();
        if (context == null) return;

        boolean hasPeer = false;
        for (Long dialogId : dialogs) {
            if (dialogId != null && fragment.getMessagesController().getUserOrChat(dialogId) != null) {
                hasPeer = true;
                break;
            }
        }
        if (!hasPeer) {
            return;
        }

        o.add(R.drawable.menu_recent, getString(R.string.RecentChats), () -> {
            o.dismiss();
            show(currentAccount, fragment, anchor != null ? anchor : o.getLayout());
        });
    }

    private static void open(BaseFragment fragment, long dialogId) {
        if (fragment == null) return;
        MessagesController messagesController = fragment.getMessagesController();
        TLRPC.Chat chat = messagesController.getChat(-dialogId);
        if (chat != null && ChatObject.isForum(chat)) {
            Bundle args = new Bundle();
            args.putLong("chat_id", chat.id);
            if (messagesController.isForum(dialogId)) {
                fragment.presentFragment(new TopicsFragment(args));
            } else {
                fragment.presentFragment(new ChatActivity(args));
            }
        } else {
            Bundle args = new Bundle();
            if (dialogId < 0) {
                args.putLong("chat_id", -dialogId);
            } else {
                args.putLong("user_id", dialogId);
            }
            fragment.presentFragment(new ChatActivity(args));
        }
    }

    private static void openProfile(BaseFragment fragment, long dialogId) {
        if (fragment == null) return;
        Bundle bundle = new Bundle();
        if (dialogId < 0) {
            bundle.putLong("chat_id", -dialogId);
        } else {
            bundle.putLong("user_id", dialogId);
        }
        fragment.presentFragment(new ProfileActivity(bundle));
    }

    private static int getPeerCategory(TLObject peer) {
        if (peer instanceof TLRPC.User user) {
            return user.bot ? CATEGORY_BOTS : CATEGORY_USERS;
        }
        if (peer instanceof TLRPC.Chat chat) {
            return ChatObject.isChannelAndNotMegaGroup(chat) ? CATEGORY_CHANNELS : CATEGORY_GROUPS;
        }
        return CATEGORY_ALL;
    }

    private static String getPeerDisplayName(TLObject peer) {
        if (peer instanceof TLRPC.Chat chat) {
            return chat.title == null ? "" : chat.title;
        }
        if (peer instanceof TLRPC.User user) {
            if (UserObject.isReplyUser(user)) {
                return getString(R.string.RepliesTitle);
            }
            if (UserObject.isDeleted(user)) {
                return getString(R.string.HiddenName);
            }
            if (user.self) {
                return getString(R.string.SavedMessages);
            }
            return UserObject.getUserName(user);
        }
        return "";
    }

    private static String getPeerUsername(TLObject peer) {
        if (peer instanceof TLRPC.Chat chat) {
            return ChatObject.getPublicUsername(chat);
        }
        if (peer instanceof TLRPC.User user) {
            return UserObject.getPublicUsername(user);
        }
        return null;
    }

    private static boolean isUserOnline(int currentAccount, TLObject peer) {
        if (!(peer instanceof TLRPC.User user)) {
            return false;
        }
        if (user.bot || user.self || UserObject.isReplyUser(user) || UserObject.isDeleted(user)) {
            return false;
        }
        return user.status != null && user.status.expires > ConnectionsManager.getInstance(currentAccount).getCurrentTime();
    }

    public static boolean hasRecentDialogs(int currentAccount) {
        LinkedList<Long> dialogs = getRecentDialogs(currentAccount);
        if (dialogs.isEmpty()) {
            return false;
        }
        MessagesController controller = MessagesController.getInstance(currentAccount);
        for (Long dialogId : dialogs) {
            if (dialogId != null && controller.getUserOrChat(dialogId) != null) {
                return true;
            }
        }
        return false;
    }

    public static void show(int currentAccount, BaseFragment fragment, View backButton) {
        if (fragment == null || fragment.getParentActivity() == null) {
            return;
        }
        int account = fragment.getCurrentAccount();
        LinkedList<Long> dialogs = getRecentDialogs(account);
        if (dialogs.isEmpty()) {
            return;
        }

        List<TLObject> allPeers = new ArrayList<>();
        for (Long dialogId : dialogs) {
            if (dialogId == null) continue;
            TLObject peer = MessagesController.getInstance(account).getUserOrChat(dialogId);
            if (peer != null) {
                allPeers.add(peer);
            }
        }
        if (allPeers.isEmpty()) {
            return;
        }

        fragment.showDialog(new RecentChatsBottomSheet(fragment, account, allPeers));
    }

    private static class RecentChatsBottomSheet extends BottomSheet {
        private final BaseFragment fragment;
        private final int currentAccount;
        private final List<TLObject> allPeers;
        private final List<TLObject> filteredPeers = new ArrayList<>();
        private final List<CategoryChip> categoryChips = new ArrayList<>();
        private final TextView countBadgeView;
        private final EditTextBoldCursor searchEditText;
        private final RecyclerListView listView;
        private final LinearLayout emptyContainer;
        private final TextView resetFilterButton;
        private final Adapter adapter;
        private int selectedCategory = CATEGORY_ALL;
        private String searchQuery = "";

        private record CategoryChip(int category, int labelRes, TextView view) {}

        RecentChatsBottomSheet(BaseFragment fragment, int currentAccount, List<TLObject> allPeers) {
            super(fragment.getParentActivity(), true, fragment.getResourceProvider());
            this.fragment = fragment;
            this.currentAccount = currentAccount;
            this.allPeers = new ArrayList<>(allPeers);

            Context context = getContext();
            smoothKeyboardAnimationEnabled = true;
            fixNavigationBar(getThemedColor(Theme.key_dialogBackground));
            setApplyTopPadding(false);
            setApplyBottomPadding(false);
            setAllowNestedScroll(true);

            LinearLayout root = new LinearLayout(context);
            root.setOrientation(LinearLayout.VERTICAL);
            root.setPadding(0, dp(8), 0, 0);
            root.setFocusableInTouchMode(true);
            root.requestFocus();

            // Drag handle pill
            View dragHandle = new View(context);
            dragHandle.setBackground(Theme.createRoundRectDrawable(dp(2), Theme.multAlpha(getThemedColor(Theme.key_dialogTextGray3), 0.35f)));
            root.addView(dragHandle, LayoutHelper.createLinear(36, 4, Gravity.CENTER_HORIZONTAL, 0, 2, 0, 8));

            // Header bar: Title + count pill badge + soft-red circular Clear button
            LinearLayout header = new LinearLayout(context);
            header.setOrientation(LinearLayout.HORIZONTAL);
            header.setGravity(Gravity.CENTER_VERTICAL);
            header.setPadding(dp(18), dp(4), dp(14), dp(10));

            LinearLayout titleCluster = new LinearLayout(context);
            titleCluster.setOrientation(LinearLayout.HORIZONTAL);
            titleCluster.setGravity(Gravity.CENTER_VERTICAL);

            TextView titleView = new TextView(context);
            titleView.setText(getString(R.string.RecentChats));
            titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 19);
            titleView.setTypeface(AndroidUtilities.bold());
            titleView.setTextColor(getThemedColor(Theme.key_dialogTextBlack));
            titleView.setSingleLine(true);
            titleView.setEllipsize(TextUtils.TruncateAt.END);
            titleCluster.addView(titleView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));

            int accent = getThemedColor(Theme.key_featuredStickers_addButton);
            countBadgeView = new TextView(context);
            countBadgeView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
            countBadgeView.setTypeface(AndroidUtilities.bold());
            countBadgeView.setTextColor(accent);
            countBadgeView.setBackground(Theme.createRoundRectDrawable(dp(10), Theme.multAlpha(accent, 0.14f)));
            countBadgeView.setPadding(dp(8), dp(2), dp(8), dp(2));
            countBadgeView.setGravity(Gravity.CENTER);
            titleCluster.addView(countBadgeView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL, 8, 0, 8, 0));

            header.addView(titleCluster, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));

            int redColor = getThemedColor(Theme.key_dialogTextRed);
            ImageView clearBtn = new ImageView(context);
            clearBtn.setScaleType(ImageView.ScaleType.CENTER);
            clearBtn.setImageResource(R.drawable.msg_clear);
            clearBtn.setColorFilter(new PorterDuffColorFilter(redColor, PorterDuff.Mode.MULTIPLY));
            clearBtn.setBackground(Theme.createSimpleSelectorCircleDrawable(dp(36), Theme.multAlpha(redColor, 0.12f), Theme.multAlpha(redColor, 0.24f)));
            clearBtn.setContentDescription(getString(R.string.ClearRecentChats));
            clearBtn.setOnClickListener(v -> new AlertDialog.Builder(context, resourcesProvider)
                    .setTitle(getString(R.string.ClearRecentChats))
                    .setMessage(getString(R.string.ClearRecentChatAlert))
                    .setPositiveButton(getString(R.string.ClearButton).toUpperCase(), (dialogInterface, i) -> {
                        clearRecentDialogs(currentAccount);
                        dismiss();
                    })
                    .setNegativeButton(getString(R.string.Cancel), null)
                    .makeRed(AlertDialog.BUTTON_POSITIVE)
                    .show());
            header.addView(clearBtn, LayoutHelper.createLinear(36, 36));

            root.addView(header, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

            // Capsule search bar
            FrameLayout searchContainer = new FrameLayout(context);
            searchContainer.setBackground(Theme.createRoundRectDrawable(dp(20), getThemedColor(Theme.key_dialogSearchBackground)));

            ImageView searchIcon = new ImageView(context);
            searchIcon.setScaleType(ImageView.ScaleType.FIT_CENTER);
            searchIcon.setImageResource(R.drawable.msg_search);
            searchIcon.setColorFilter(new PorterDuffColorFilter(getThemedColor(Theme.key_dialogSearchIcon), PorterDuff.Mode.MULTIPLY));
            searchContainer.addView(searchIcon, LayoutHelper.createFrame(18, 18, Gravity.LEFT | Gravity.CENTER_VERTICAL, 12, 0, 0, 0));

            searchEditText = new EditTextBoldCursor(context);
            searchEditText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14.5f);
            searchEditText.setTextColor(getThemedColor(Theme.key_dialogSearchText));
            searchEditText.setHintTextColor(getThemedColor(Theme.key_dialogSearchHint));
            searchEditText.setCursorColor(getThemedColor(Theme.key_dialogTextBlack));
            searchEditText.setCursorSize(dp(18));
            searchEditText.setCursorWidth(1.5f);
            searchEditText.setBackground(null);
            searchEditText.setSingleLine(true);
            searchEditText.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
            searchEditText.setHint(getString(R.string.Search));
            searchEditText.setGravity(Gravity.CENTER_VERTICAL);
            searchEditText.setPadding(0, 0, 0, 0);
            searchContainer.addView(searchEditText, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 40, Gravity.CENTER_VERTICAL, 38, 0, 40, 0));

            ImageView clearSearchBtn = new ImageView(context);
            clearSearchBtn.setScaleType(ImageView.ScaleType.CENTER);
            clearSearchBtn.setImageResource(R.drawable.msg_close);
            clearSearchBtn.setColorFilter(new PorterDuffColorFilter(getThemedColor(Theme.key_dialogSearchIcon), PorterDuff.Mode.MULTIPLY));
            clearSearchBtn.setBackground(Theme.createSelectorDrawable(getThemedColor(Theme.key_listSelector), Theme.RIPPLE_MASK_CIRCLE_20DP));
            clearSearchBtn.setVisibility(View.GONE);
            clearSearchBtn.setOnClickListener(v -> searchEditText.setText(""));
            searchContainer.addView(clearSearchBtn, LayoutHelper.createFrame(34, 34, Gravity.RIGHT | Gravity.CENTER_VERTICAL, 0, 0, 4, 0));

            searchEditText.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {}

                @Override
                public void afterTextChanged(Editable s) {
                    searchQuery = s == null ? "" : s.toString().trim().toLowerCase(Locale.ROOT);
                    clearSearchBtn.setVisibility(searchQuery.isEmpty() ? View.GONE : View.VISIBLE);
                    applyFilter();
                }
            });

            root.addView(searchContainer, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 40, 16, 0, 16, 10));

            // Category filter chips
            HorizontalScrollView chipScrollView = new HorizontalScrollView(context);
            chipScrollView.setHorizontalScrollBarEnabled(false);
            chipScrollView.setOverScrollMode(View.OVER_SCROLL_NEVER);
            chipScrollView.setPadding(dp(16), 0, dp(16), dp(10));
            chipScrollView.setClipToPadding(false);

            LinearLayout chipRow = new LinearLayout(context);
            chipRow.setOrientation(LinearLayout.HORIZONTAL);
            chipRow.setGravity(Gravity.CENTER_VERTICAL);

            int[][] categories = new int[][]{
                    {CATEGORY_ALL, R.string.FilterAllChatsShort},
                    {CATEGORY_USERS, R.string.RecentCategoryUsers},
                    {CATEGORY_GROUPS, R.string.FilterGroups},
                    {CATEGORY_CHANNELS, R.string.FilterChannels},
                    {CATEGORY_BOTS, R.string.FilterBots}
            };
            for (int[] entry : categories) {
                int cat = entry[0];
                int labelRes = entry[1];
                TextView chip = new TextView(context);
                chip.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
                chip.setSingleLine(true);
                chip.setGravity(Gravity.CENTER);
                chip.setPadding(dp(14), dp(6), dp(14), dp(6));
                chip.setOnClickListener(v -> {
                    if (selectedCategory != cat) {
                        selectedCategory = cat;
                        updateChipStyles();
                        applyFilter();
                    }
                });
                categoryChips.add(new CategoryChip(cat, labelRes, chip));
                chipRow.addView(chip, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 0, 8, 0));
            }
            chipScrollView.addView(chipRow, new FrameLayout.LayoutParams(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
            root.addView(chipScrollView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

            View divider = new View(context);
            divider.setBackgroundColor(getThemedColor(Theme.key_divider));
            root.addView(divider, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 1));

            // Content area: bounded pixel height (never pass raw px into LayoutHelper.createFrame)
            int maxListHeightPx = Math.min(dp(440), Math.max(dp(240), (int) (AndroidUtilities.displaySize.y * 0.56f)));
            int listHeightPx = Math.min(maxListHeightPx, Math.max(dp(180), this.allPeers.size() * dp(64) + dp(16)));

            FrameLayout contentFrame = new FrameLayout(context);

            listView = new RecyclerListView(context, resourcesProvider);
            listView.setLayoutManager(new LinearLayoutManager(context));
            listView.setClipToPadding(false);
            listView.setPadding(0, dp(6), 0, dp(12));
            listView.setVerticalScrollBarEnabled(true);
            adapter = new Adapter();
            listView.setAdapter(adapter);
            listView.setOnItemClickListener((view, position) -> {
                if (position < 0 || position >= filteredPeers.size()) {
                    return;
                }
                long dialogId = DialogObject.getDialogId(filteredPeers.get(position));
                dismiss();
                open(fragment, dialogId);
            });
            listView.setOnItemLongClickListener((view, position) -> {
                if (position < 0 || position >= filteredPeers.size()) {
                    return false;
                }
                long dialogId = DialogObject.getDialogId(filteredPeers.get(position));
                ItemOptions.makeOptions(container, resourcesProvider, view)
                        .setScrimViewBackground(Theme.createRoundRectDrawable(dp(12), getThemedColor(Theme.key_dialogBackground)))
                        .add(R.drawable.msg_message, getString(R.string.RecentChatsOpenChat), () -> {
                            dismiss();
                            open(fragment, dialogId);
                        })
                        .add(R.drawable.msg_openprofile, getString(R.string.OpenProfile), () -> {
                            dismiss();
                            openProfile(fragment, dialogId);
                        })
                        .add(R.drawable.msg_delete, getString(R.string.RecentChatsRemove), true, () -> removePeer(dialogId))
                        .show();
                return true;
            });
            contentFrame.addView(listView, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, listHeightPx));

            emptyContainer = new LinearLayout(context);
            emptyContainer.setOrientation(LinearLayout.VERTICAL);
            emptyContainer.setGravity(Gravity.CENTER);
            emptyContainer.setPadding(dp(24), dp(16), dp(24), dp(16));
            emptyContainer.setVisibility(View.GONE);

            ImageView emptyIcon = new ImageView(context);
            emptyIcon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            emptyIcon.setImageResource(R.drawable.msg_search);
            emptyIcon.setColorFilter(new PorterDuffColorFilter(Theme.multAlpha(getThemedColor(Theme.key_dialogTextGray3), 0.65f), PorterDuff.Mode.MULTIPLY));
            emptyContainer.addView(emptyIcon, LayoutHelper.createLinear(44, 44));

            TextView emptyText = new TextView(context);
            emptyText.setText(getString(R.string.FilterNoChats));
            emptyText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14.5f);
            emptyText.setTextColor(getReadableSecondaryTextColor(getThemedColor(Theme.key_dialogBackground), 0.65f));
            emptyText.setGravity(Gravity.CENTER);
            emptyContainer.addView(emptyText, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 10, 0, 0));

            resetFilterButton = new TextView(context);
            resetFilterButton.setText(getString(R.string.RecentChatsResetFilter));
            resetFilterButton.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.5f);
            resetFilterButton.setTypeface(AndroidUtilities.bold());
            resetFilterButton.setTextColor(getThemedColor(Theme.key_featuredStickers_buttonText));
            resetFilterButton.setBackground(Theme.createSimpleSelectorRoundRectDrawable(dp(16), accent, Theme.multAlpha(accent, 0.8f)));
            resetFilterButton.setPadding(dp(16), dp(8), dp(16), dp(8));
            resetFilterButton.setOnClickListener(v -> {
                selectedCategory = CATEGORY_ALL;
                searchEditText.setText("");
                updateChipStyles();
                applyFilter();
            });
            emptyContainer.addView(resetFilterButton, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 14, 0, 0));

            contentFrame.addView(emptyContainer, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, listHeightPx));
            root.addView(contentFrame, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

            setCustomView(root);
            updateCategoryChips();
            applyFilter();
        }

        @Override
        protected boolean canDismissWithSwipe() {
            return listView == null || !listView.canScrollVertically(-1);
        }

        private void updateCategoryChips() {
            int[] counts = new int[5];
            counts[CATEGORY_ALL] = allPeers.size();
            for (TLObject peer : allPeers) {
                int cat = getPeerCategory(peer);
                if (cat >= 1 && cat <= 4) {
                    counts[cat]++;
                }
            }
            if (selectedCategory != CATEGORY_ALL && counts[selectedCategory] == 0) {
                selectedCategory = CATEGORY_ALL;
            }
            for (CategoryChip entry : categoryChips) {
                int count = counts[entry.category];
                if (entry.category != CATEGORY_ALL && count == 0) {
                    entry.view.setVisibility(View.GONE);
                } else {
                    entry.view.setVisibility(View.VISIBLE);
                    entry.view.setText(getString(entry.labelRes) + " " + count);
                }
            }
            updateChipStyles();
        }

        private int getReadableSecondaryTextColor(int backgroundColor, float fallbackAlpha) {
            int opaqueBg = ColorUtils.setAlphaComponent(backgroundColor, 255);
            int candidate = getThemedColor(Theme.key_dialogTextGray2);
            int composited = ColorUtils.compositeColors(candidate, opaqueBg);
            if (ColorUtils.calculateContrast(composited, opaqueBg) >= 3.0) {
                return candidate;
            }
            return Theme.multAlpha(getThemedColor(Theme.key_dialogTextBlack), fallbackAlpha);
        }

        private void updateChipStyles() {
            int accent = getThemedColor(Theme.key_featuredStickers_addButton);
            int selectedText = getThemedColor(Theme.key_featuredStickers_buttonText);
            int inactiveBg = Theme.multAlpha(getThemedColor(Theme.key_dialogTextBlack), 0.06f);
            int dialogBg = ColorUtils.setAlphaComponent(getThemedColor(Theme.key_dialogBackground), 255);
            int inactiveChipCompositeBg = ColorUtils.compositeColors(inactiveBg, dialogBg);
            int inactiveText = getReadableSecondaryTextColor(inactiveChipCompositeBg, 0.72f);
            for (CategoryChip entry : categoryChips) {
                boolean selected = entry.category == selectedCategory;
                entry.view.setBackground(Theme.createRoundRectDrawable(dp(18), selected ? accent : inactiveBg));
                entry.view.setTextColor(selected ? selectedText : inactiveText);
                entry.view.setTypeface(selected ? AndroidUtilities.bold() : Typeface.DEFAULT);
            }
        }

        private void applyFilter() {
            filteredPeers.clear();
            for (TLObject peer : allPeers) {
                if (selectedCategory != CATEGORY_ALL && getPeerCategory(peer) != selectedCategory) {
                    continue;
                }
                if (!searchQuery.isEmpty()) {
                    String name = getPeerDisplayName(peer).toLowerCase(Locale.ROOT);
                    String username = getPeerUsername(peer);
                    boolean match = name.contains(searchQuery) || (username != null && username.toLowerCase(Locale.ROOT).contains(searchQuery));
                    if (!match) {
                        continue;
                    }
                }
                filteredPeers.add(peer);
            }
            if (filteredPeers.size() == allPeers.size()) {
                countBadgeView.setText(String.valueOf(allPeers.size()));
            } else {
                countBadgeView.setText(filteredPeers.size() + " / " + allPeers.size());
            }
            boolean isEmpty = filteredPeers.isEmpty();
            emptyContainer.setVisibility(isEmpty ? View.VISIBLE : View.GONE);
            listView.setVisibility(isEmpty ? View.GONE : View.VISIBLE);
            boolean hasActiveFilter = selectedCategory != CATEGORY_ALL || !searchQuery.isEmpty();
            resetFilterButton.setVisibility(isEmpty && hasActiveFilter ? View.VISIBLE : View.GONE);
            adapter.notifyDataSetChanged();
        }

        private void removePeer(long dialogId) {
            for (int i = 0; i < allPeers.size(); i++) {
                if (DialogObject.getDialogId(allPeers.get(i)) == dialogId) {
                    allPeers.remove(i);
                    break;
                }
            }
            removeFromRecentDialogs(currentAccount, dialogId);
            if (allPeers.isEmpty()) {
                dismiss();
                return;
            }
            updateCategoryChips();
            applyFilter();
        }

        private class Adapter extends RecyclerListView.SelectionAdapter {
            @Override
            public boolean isEnabled(RecyclerView.ViewHolder holder) {
                return true;
            }

            @NonNull
            @Override
            public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                return new Holder(new RecentPeerCell(parent.getContext()));
            }

            @Override
            public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
                TLObject peer = filteredPeers.get(position);
                long dialogId = DialogObject.getDialogId(peer);
                RecentPeerCell cell = (RecentPeerCell) holder.itemView;
                cell.bind(peer, dialogId);
                cell.profileButton.setOnClickListener(v -> {
                    dismiss();
                    openProfile(fragment, dialogId);
                });
                cell.removeButton.setOnClickListener(v -> removePeer(dialogId));
            }

            @Override
            public int getItemCount() {
                return filteredPeers.size();
            }

            class Holder extends RecyclerView.ViewHolder {
                Holder(@NonNull View itemView) {
                    super(itemView);
                }
            }
        }

        private class RecentPeerCell extends LinearLayout {
            private final BackupImageView avatarView;
            private final View onlineDot;
            private final TextView titleView;
            private final LinearLayout bottomRow;
            private final TextView unreadBadgeView;
            private final TextView categoryPillView;
            private final TextView metaView;
            private final ImageView profileButton;
            private final ImageView removeButton;

            RecentPeerCell(Context context) {
                super(context);
                setOrientation(HORIZONTAL);
                setGravity(Gravity.CENTER_VERTICAL);
                setPadding(dp(14), dp(8), dp(10), dp(8));
                setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(64)));

                FrameLayout avatarFrame = new FrameLayout(context);
                avatarView = new BackupImageView(context);
                avatarFrame.addView(avatarView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

                onlineDot = new View(context);
                GradientDrawable onlineDrawable = new GradientDrawable();
                onlineDrawable.setShape(GradientDrawable.OVAL);
                onlineDrawable.setColor(getThemedColor(Theme.key_chats_onlineCircle));
                onlineDrawable.setStroke(dp(2), getThemedColor(Theme.key_dialogBackground));
                onlineDot.setBackground(onlineDrawable);
                onlineDot.setVisibility(View.GONE);
                avatarFrame.addView(onlineDot, LayoutHelper.createFrame(12, 12, Gravity.END | Gravity.BOTTOM));

                addView(avatarFrame, LayoutHelper.createLinear(44, 44));

                LinearLayout textCol = new LinearLayout(context);
                textCol.setOrientation(VERTICAL);

                titleView = new TextView(context);
                titleView.setLines(1);
                titleView.setSingleLine(true);
                titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15.5f);
                titleView.setTypeface(AndroidUtilities.bold());
                titleView.setTextColor(getThemedColor(Theme.key_dialogTextBlack));
                titleView.setEllipsize(TextUtils.TruncateAt.END);
                textCol.addView(titleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

                bottomRow = new LinearLayout(context);
                bottomRow.setOrientation(HORIZONTAL);
                bottomRow.setGravity(Gravity.CENTER_VERTICAL);

                categoryPillView = new TextView(context);
                categoryPillView.setLines(1);
                categoryPillView.setSingleLine(true);
                categoryPillView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 10.5f);
                categoryPillView.setTypeface(AndroidUtilities.bold());
                categoryPillView.setGravity(Gravity.CENTER);
                categoryPillView.setPadding(dp(6), dp(1.5f), dp(6), dp(1.5f));
                bottomRow.addView(categoryPillView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL, 0, 0, 6, 0));

                metaView = new TextView(context);
                metaView.setLines(1);
                metaView.setSingleLine(true);
                metaView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
                metaView.setTextColor(getReadableSecondaryTextColor(getThemedColor(Theme.key_dialogBackground), 0.65f));
                metaView.setEllipsize(TextUtils.TruncateAt.END);
                bottomRow.addView(metaView, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));

                textCol.addView(bottomRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 3, 0, 0));

                addView(textCol, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, 12, 0, 6, 0));

                unreadBadgeView = new TextView(context);
                unreadBadgeView.setLines(1);
                unreadBadgeView.setSingleLine(true);
                unreadBadgeView.setIncludeFontPadding(false);
                unreadBadgeView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11.5f);
                unreadBadgeView.setTypeface(AndroidUtilities.bold());
                unreadBadgeView.setTextColor(getThemedColor(Theme.key_chats_unreadCounterText));
                unreadBadgeView.setGravity(Gravity.CENTER);
                unreadBadgeView.setVisibility(View.GONE);
                addView(unreadBadgeView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 20, Gravity.CENTER_VERTICAL, 4, 0, 4, 0));

                int iconColor = getThemedColor(Theme.key_dialogTextGray3);
                int selectorColor = getThemedColor(Theme.key_listSelector);

                profileButton = new ImageView(context);
                profileButton.setScaleType(ImageView.ScaleType.CENTER);
                profileButton.setImageResource(R.drawable.msg_openprofile);
                profileButton.setColorFilter(new PorterDuffColorFilter(iconColor, PorterDuff.Mode.MULTIPLY));
                profileButton.setBackground(Theme.createSelectorDrawable(selectorColor, Theme.RIPPLE_MASK_CIRCLE_20DP));
                profileButton.setContentDescription(getString(R.string.OpenProfile));
                addView(profileButton, LayoutHelper.createLinear(34, 34));

                removeButton = new ImageView(context);
                removeButton.setScaleType(ImageView.ScaleType.CENTER);
                removeButton.setImageResource(R.drawable.msg_close);
                removeButton.setColorFilter(new PorterDuffColorFilter(iconColor, PorterDuff.Mode.MULTIPLY));
                removeButton.setBackground(Theme.createSelectorDrawable(selectorColor, Theme.RIPPLE_MASK_CIRCLE_20DP));
                removeButton.setContentDescription(getString(R.string.RecentChatsRemove));
                addView(removeButton, LayoutHelper.createLinear(34, 34, Gravity.CENTER_VERTICAL, 2, 0, 0, 0));
            }

            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                super.onMeasure(
                        MeasureSpec.makeMeasureSpec(MeasureSpec.getSize(widthMeasureSpec), MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(dp(64), MeasureSpec.EXACTLY)
                );
            }

            void bind(TLObject peer, long dialogId) {
                AvatarDrawable avatarDrawable = new AvatarDrawable();
                avatarDrawable.setScaleSize(.85f);
                Drawable thumb = avatarDrawable;

                String title = getPeerDisplayName(peer);
                String catLabel = "";
                int pillColor = getThemedColor(Theme.key_featuredStickers_addButton);
                boolean online = false;

                if (peer instanceof TLRPC.Chat chat) {
                    avatarView.setRoundRadius(chat.forum ? dp(12) : dp(22));
                    avatarDrawable.setInfo(chat);
                    if (chat.photo != null && chat.photo.strippedBitmap != null) {
                        thumb = chat.photo.strippedBitmap;
                    }
                    avatarView.setImage(ImageLocation.getForChat(chat, ImageLocation.TYPE_SMALL), "50_50", thumb, chat);
                    if (ChatObject.isChannelAndNotMegaGroup(chat)) {
                        catLabel = getString(R.string.DiscussChannel);
                        pillColor = getThemedColor(Theme.key_avatar_backgroundOrange);
                    } else {
                        catLabel = getString(R.string.AccDescrGroup);
                        pillColor = getThemedColor(Theme.key_avatar_backgroundGreen);
                    }
                } else if (peer instanceof TLRPC.User user) {
                    avatarView.setRoundRadius(dp(22));
                    if (user.photo != null && user.photo.strippedBitmap != null) {
                        thumb = user.photo.strippedBitmap;
                    }
                    if (UserObject.isReplyUser(user)) {
                        avatarDrawable.setAvatarType(AvatarDrawable.AVATAR_TYPE_REPLIES);
                        avatarView.setImageDrawable(avatarDrawable);
                    } else if (user.self) {
                        avatarDrawable.setAvatarType(AvatarDrawable.AVATAR_TYPE_SAVED);
                        avatarView.setImageDrawable(avatarDrawable);
                    } else if (UserObject.isDeleted(user)) {
                        avatarDrawable.setInfo(user);
                        avatarView.setImage(ImageLocation.getForUser(user, ImageLocation.TYPE_SMALL), "50_50", avatarDrawable, user);
                    } else {
                        avatarDrawable.setInfo(user);
                        avatarView.setImage(ImageLocation.getForUser(user, ImageLocation.TYPE_SMALL), "50_50", thumb, user);
                    }
                    if (user.bot) {
                        catLabel = getString(R.string.Bot);
                        pillColor = getThemedColor(Theme.key_avatar_backgroundViolet);
                    } else {
                        catLabel = getString(R.string.RecentCategoryUsers);
                        pillColor = getThemedColor(Theme.key_avatar_backgroundBlue);
                    }
                    online = isUserOnline(currentAccount, user);
                }

                onlineDot.setVisibility(online ? View.VISIBLE : View.GONE);
                titleView.setText(Emoji.replaceEmoji(title, titleView.getPaint().getFontMetricsInt(), false));

                // Unread count / mark badge
                MessagesController controller = MessagesController.getInstance(currentAccount);
                TLRPC.Dialog dialog = controller.getDialog(dialogId);
                if (dialog != null && (dialog.unread_count > 0 || dialog.unread_mark)) {
                    boolean muted = controller.isDialogMuted(dialogId, 0);
                    int badgeColor = getThemedColor(muted ? Theme.key_chats_unreadCounterMuted : Theme.key_chats_unreadCounter);
                    if (dialog.unread_count > 0) {
                        unreadBadgeView.setText(dialog.unread_count > 99 ? "99+" : String.valueOf(dialog.unread_count));
                        unreadBadgeView.setMinWidth(dp(20));
                        unreadBadgeView.setPadding(dp(6), 0, dp(6), 0);
                        unreadBadgeView.setBackground(Theme.createRoundRectDrawable(dp(10), badgeColor));
                        LayoutParams lp = (LayoutParams) unreadBadgeView.getLayoutParams();
                        lp.width = LayoutParams.WRAP_CONTENT;
                        lp.height = dp(20);
                        lp.gravity = Gravity.CENTER_VERTICAL;
                        unreadBadgeView.setLayoutParams(lp);
                    } else {
                        unreadBadgeView.setText("");
                        unreadBadgeView.setMinWidth(0);
                        unreadBadgeView.setPadding(0, 0, 0, 0);
                        unreadBadgeView.setBackground(Theme.createRoundRectDrawable(dp(5), badgeColor));
                        LayoutParams lp = (LayoutParams) unreadBadgeView.getLayoutParams();
                        lp.width = dp(10);
                        lp.height = dp(10);
                        lp.gravity = Gravity.CENTER_VERTICAL;
                        unreadBadgeView.setLayoutParams(lp);
                    }
                    unreadBadgeView.setVisibility(View.VISIBLE);
                } else {
                    unreadBadgeView.setVisibility(View.GONE);
                }

                // Category pill
                if (!TextUtils.isEmpty(catLabel)) {
                    if (pillColor == 0) {
                        pillColor = getThemedColor(Theme.key_featuredStickers_addButton);
                    }
                    categoryPillView.setText(catLabel);
                    categoryPillView.setTextColor(pillColor);
                    categoryPillView.setBackground(Theme.createRoundRectDrawable(dp(6), Theme.multAlpha(pillColor, 0.14f)));
                    categoryPillView.setVisibility(View.VISIBLE);
                } else {
                    categoryPillView.setVisibility(View.GONE);
                }

                // Meta line (@username / member count / online)
                List<String> metaParts = new ArrayList<>(2);
                String username = getPeerUsername(peer);
                if (!TextUtils.isEmpty(username)) {
                    metaParts.add("@" + username);
                }
                if (peer instanceof TLRPC.Chat chat && chat.participants_count > 0) {
                    String pluralKey = ChatObject.isChannelAndNotMegaGroup(chat) ? "Subscribers" : "Members";
                    metaParts.add(LocaleController.formatPluralString(pluralKey, chat.participants_count));
                } else if (online) {
                    metaParts.add(getString(R.string.Online));
                }
                if (!metaParts.isEmpty()) {
                    metaView.setText(TextUtils.join(" · ", metaParts));
                    metaView.setVisibility(View.VISIBLE);
                } else {
                    metaView.setText("");
                    metaView.setVisibility(View.GONE);
                }
                bottomRow.setVisibility(categoryPillView.getVisibility() == View.VISIBLE || metaView.getVisibility() == View.VISIBLE ? View.VISIBLE : View.GONE);
            }
        }
    }

    private static LinkedList<Long> getRecentDialogs(int currentAccount) {
        LinkedList<Long> recentDialog = recentDialogs.get(currentAccount);
        if (recentDialog == null) {
            recentDialog = new LinkedList<>();
            String list = preferences.getString("recents_" + currentAccount, null);
            if (!TextUtils.isEmpty(list)) {
                SerializedData data = null;
                try {
                    byte[] bytes = Base64.decode(list, Base64.NO_WRAP | Base64.NO_PADDING);
                    data = new SerializedData(bytes);
                    int count = data.readInt32(false);
                    for (int a = 0; a < count; a++) {
                        recentDialog.add(data.readInt64(false));
                    }
                } catch (Exception ignored) {
                } finally {
                    if (data != null) {
                        data.cleanup();
                    }
                }
            }
            recentDialogs.put(currentAccount, recentDialog);
        }
        return recentDialog;
    }

    public static void addToRecentDialogs(int currentAccount, long dialogId) {
        LinkedList<Long> recentDialog = getRecentDialogs(currentAccount);
        for (int i = 0; i < recentDialog.size(); i++) {
            if (recentDialog.get(i) == dialogId) {
                recentDialog.remove(i);
                break;
            }
        }

        if (recentDialog.size() >= MAX_RECENT_DIALOGS) {
            recentDialog.removeLast();
        }
        recentDialog.addFirst(dialogId);
        LinkedList<Long> finalRecentDialog = new LinkedList<>(recentDialog);
        Utilities.globalQueue.postRunnable(() -> saveRecentDialogs(currentAccount, finalRecentDialog));
    }

    public static void removeFromRecentDialogs(int currentAccount, long dialogId) {
        LinkedList<Long> recentDialog = getRecentDialogs(currentAccount);
        boolean removed = false;
        for (int i = 0; i < recentDialog.size(); i++) {
            if (recentDialog.get(i) == dialogId) {
                recentDialog.remove(i);
                removed = true;
                break;
            }
        }
        if (removed) {
            LinkedList<Long> finalRecentDialog = new LinkedList<>(recentDialog);
            Utilities.globalQueue.postRunnable(() -> saveRecentDialogs(currentAccount, finalRecentDialog));
        }
    }

    private static void saveRecentDialogs(int currentAccount, LinkedList<Long> recentDialog) {
        SerializedData serializedData = new SerializedData();
        int count = recentDialog.size();
        serializedData.writeInt32(count);
        for (Long dialog : recentDialog) {
            serializedData.writeInt64(dialog);
        }
        preferences.edit().putString("recents_" + currentAccount, Base64.encodeToString(serializedData.toByteArray(), Base64.NO_WRAP | Base64.NO_PADDING)).apply();
        serializedData.cleanup();
    }

    public static void clearRecentDialogs(int currentAccount) {
        getRecentDialogs(currentAccount).clear();
        preferences.edit().putString("recents_" + currentAccount, "").apply();
    }
}
