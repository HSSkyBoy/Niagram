package top.nkbe.niagram;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.drawable.Drawable;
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
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.ChatObject;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.Emoji;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.UserObject;
import org.telegram.messenger.Utilities;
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
        private final TextView subtitleView;
        private final TextView emptyView;
        private final Adapter adapter;
        private int selectedCategory = CATEGORY_ALL;
        private String searchQuery = "";

        private record CategoryChip(int category, TextView view) {}

        RecentChatsBottomSheet(BaseFragment fragment, int currentAccount, List<TLObject> allPeers) {
            super(fragment.getParentActivity(), true, fragment.getResourceProvider());
            this.fragment = fragment;
            this.currentAccount = currentAccount;
            this.allPeers = allPeers;

            Context context = getContext();
            fixNavigationBar(getThemedColor(Theme.key_dialogBackground));

            LinearLayout root = new LinearLayout(context);
            root.setOrientation(LinearLayout.VERTICAL);
            root.setPadding(0, dp(12), 0, dp(8));
            root.setFocusableInTouchMode(true);
            root.requestFocus();

            LinearLayout header = new LinearLayout(context);
            header.setOrientation(LinearLayout.HORIZONTAL);
            header.setGravity(Gravity.CENTER_VERTICAL);
            header.setPadding(dp(20), dp(2), dp(12), dp(10));

            LinearLayout titleCol = new LinearLayout(context);
            titleCol.setOrientation(LinearLayout.VERTICAL);

            TextView titleView = new TextView(context);
            titleView.setText(getString(R.string.RecentChats));
            titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18);
            titleView.setTypeface(AndroidUtilities.bold());
            titleView.setTextColor(getThemedColor(Theme.key_dialogTextBlack));
            titleCol.addView(titleView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));

            subtitleView = new TextView(context);
            subtitleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
            subtitleView.setTextColor(getThemedColor(Theme.key_dialogTextGray2));
            titleCol.addView(subtitleView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 0));

            header.addView(titleCol, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));

            ImageView clearBtn = new ImageView(context);
            clearBtn.setScaleType(ImageView.ScaleType.CENTER);
            clearBtn.setImageResource(R.drawable.msg_clear);
            clearBtn.setColorFilter(new PorterDuffColorFilter(getThemedColor(Theme.key_dialogTextRed), PorterDuff.Mode.MULTIPLY));
            clearBtn.setBackground(Theme.createSelectorDrawable(getThemedColor(Theme.key_listSelector), Theme.RIPPLE_MASK_CIRCLE_20DP));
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
            header.addView(clearBtn, LayoutHelper.createLinear(40, 40));

            root.addView(header, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

            FrameLayout searchContainer = new FrameLayout(context);
            searchContainer.setBackground(Theme.createRoundRectDrawable(dp(12), getThemedColor(Theme.key_dialogSearchBackground)));

            ImageView searchIcon = new ImageView(context);
            searchIcon.setScaleType(ImageView.ScaleType.CENTER);
            searchIcon.setImageResource(R.drawable.msg_search);
            searchIcon.setColorFilter(new PorterDuffColorFilter(getThemedColor(Theme.key_dialogSearchIcon), PorterDuff.Mode.MULTIPLY));
            searchContainer.addView(searchIcon, LayoutHelper.createFrame(36, 38, Gravity.LEFT | Gravity.CENTER_VERTICAL, 4, 0, 0, 0));

            EditTextBoldCursor searchEditText = new EditTextBoldCursor(context);
            searchEditText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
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
            searchContainer.addView(searchEditText, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, 38, Gravity.CENTER_VERTICAL, 40, 0, 38, 0));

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

            root.addView(searchContainer, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 38, 16, 0, 16, 8));

            int[] counts = new int[5];
            counts[CATEGORY_ALL] = allPeers.size();
            for (TLObject peer : allPeers) {
                int cat = getPeerCategory(peer);
                if (cat >= 1 && cat <= 4) {
                    counts[cat]++;
                }
            }

            HorizontalScrollView chipScrollView = new HorizontalScrollView(context);
            chipScrollView.setHorizontalScrollBarEnabled(false);
            chipScrollView.setOverScrollMode(View.OVER_SCROLL_NEVER);
            chipScrollView.setPadding(dp(16), 0, dp(16), dp(8));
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
                if (cat != CATEGORY_ALL && counts[cat] == 0) {
                    continue;
                }
                TextView chip = new TextView(context);
                chip.setText(getString(entry[1]) + " " + counts[cat]);
                chip.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
                chip.setSingleLine(true);
                chip.setGravity(Gravity.CENTER);
                chip.setPadding(dp(12), dp(6), dp(12), dp(6));
                chip.setOnClickListener(v -> {
                    if (selectedCategory != cat) {
                        selectedCategory = cat;
                        updateChipStyles();
                        applyFilter();
                    }
                });
                categoryChips.add(new CategoryChip(cat, chip));
                chipRow.addView(chip, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 0, 6, 0));
            }
            chipScrollView.addView(chipRow, new FrameLayout.LayoutParams(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
            root.addView(chipScrollView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

            View divider = new View(context);
            divider.setBackgroundColor(getThemedColor(Theme.key_divider));
            root.addView(divider, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 1));

            int listHeight = Math.min(dp(380), Math.max(dp(220), AndroidUtilities.displaySize.y * 45 / 100));
            FrameLayout contentFrame = new FrameLayout(context);

            emptyView = new TextView(context);
            emptyView.setText(getString(R.string.FilterNoChats));
            emptyView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
            emptyView.setTextColor(getThemedColor(Theme.key_dialogTextGray2));
            emptyView.setGravity(Gravity.CENTER);
            emptyView.setVisibility(View.GONE);
            contentFrame.addView(emptyView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, listHeight));

            RecyclerListView listView = new RecyclerListView(context, resourcesProvider);
            listView.setLayoutManager(new LinearLayoutManager(context));
            listView.setClipToPadding(false);
            listView.setPadding(0, dp(4), 0, dp(4));
            adapter = new Adapter();
            listView.setAdapter(adapter);
            contentFrame.addView(listView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, listHeight));

            root.addView(contentFrame, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

            setCustomView(root);
            updateChipStyles();
            applyFilter();
        }

        private void updateChipStyles() {
            int accent = getThemedColor(Theme.key_featuredStickers_addButton);
            int inactiveBg = Theme.multAlpha(getThemedColor(Theme.key_dialogTextBlack), 0.06f);
            int inactiveText = getThemedColor(Theme.key_dialogTextGray2);
            for (CategoryChip entry : categoryChips) {
                boolean selected = entry.category == selectedCategory;
                entry.view.setBackground(Theme.createRoundRectDrawable(dp(16), selected ? Theme.multAlpha(accent, 0.16f) : inactiveBg));
                entry.view.setTextColor(selected ? accent : inactiveText);
                entry.view.setTypeface(selected ? AndroidUtilities.bold() : android.graphics.Typeface.DEFAULT);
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
                subtitleView.setText(String.valueOf(allPeers.size()));
            } else {
                subtitleView.setText(filteredPeers.size() + " / " + allPeers.size());
            }
            emptyView.setVisibility(filteredPeers.isEmpty() ? View.VISIBLE : View.GONE);
            adapter.notifyDataSetChanged();
        }

        private class Adapter extends RecyclerView.Adapter<Adapter.Holder> {
            @NonNull
            @Override
            public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                return new Holder(new RecentPeerCell(parent.getContext()));
            }

            @Override
            public void onBindViewHolder(@NonNull Holder holder, int position) {
                TLObject peer = filteredPeers.get(position);
                long dialogId = DialogObject.getDialogId(peer);
                RecentPeerCell cell = (RecentPeerCell) holder.itemView;
                cell.bind(peer);
                cell.setOnClickListener(v -> {
                    dismiss();
                    open(fragment, dialogId);
                });
                cell.setOnLongClickListener(v -> {
                    dismiss();
                    openProfile(fragment, dialogId);
                    return true;
                });
                cell.profileButton.setOnClickListener(v -> {
                    dismiss();
                    openProfile(fragment, dialogId);
                });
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

        private class RecentPeerCell extends FrameLayout {
            private final BackupImageView avatarView;
            private final TextView titleView;
            private final TextView subtitleView;
            private final ImageView profileButton;

            RecentPeerCell(Context context) {
                super(context);
                setBackground(Theme.getSelectorDrawable(getThemedColor(Theme.key_listSelector), false));
                setLayoutParams(new RecyclerView.LayoutParams(LayoutHelper.MATCH_PARENT, dp(56)));

                avatarView = new BackupImageView(context);
                addView(avatarView, LayoutHelper.createFrameRelatively(40, 40, Gravity.START | Gravity.CENTER_VERTICAL, 16, 0, 0, 0));

                LinearLayout textCol = new LinearLayout(context);
                textCol.setOrientation(LinearLayout.VERTICAL);

                titleView = new TextView(context);
                titleView.setLines(1);
                titleView.setSingleLine(true);
                titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
                titleView.setTypeface(AndroidUtilities.bold());
                titleView.setTextColor(getThemedColor(Theme.key_dialogTextBlack));
                titleView.setEllipsize(TextUtils.TruncateAt.END);
                textCol.addView(titleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

                subtitleView = new TextView(context);
                subtitleView.setLines(1);
                subtitleView.setSingleLine(true);
                subtitleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
                subtitleView.setTextColor(getThemedColor(Theme.key_dialogTextGray2));
                subtitleView.setEllipsize(TextUtils.TruncateAt.END);
                textCol.addView(subtitleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 1, 0, 0));

                addView(textCol, LayoutHelper.createFrameRelatively(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.START | Gravity.CENTER_VERTICAL, 68, 0, 52, 0));

                profileButton = new ImageView(context);
                profileButton.setScaleType(ImageView.ScaleType.CENTER);
                profileButton.setImageResource(R.drawable.msg_openprofile);
                profileButton.setColorFilter(new PorterDuffColorFilter(getThemedColor(Theme.key_dialogTextGray3), PorterDuff.Mode.MULTIPLY));
                profileButton.setBackground(Theme.createSelectorDrawable(getThemedColor(Theme.key_listSelector), Theme.RIPPLE_MASK_CIRCLE_20DP));
                addView(profileButton, LayoutHelper.createFrameRelatively(36, 36, Gravity.END | Gravity.CENTER_VERTICAL, 0, 0, 12, 0));
            }

            void bind(TLObject peer) {
                AvatarDrawable avatarDrawable = new AvatarDrawable();
                avatarDrawable.setScaleSize(.8f);
                Drawable thumb = avatarDrawable;

                String title = getPeerDisplayName(peer);
                String catLabel;
                if (peer instanceof TLRPC.Chat chat) {
                    avatarView.setRoundRadius(chat.forum ? dp(10) : dp(20));
                    avatarDrawable.setInfo(chat);
                    if (chat.photo != null && chat.photo.strippedBitmap != null) {
                        thumb = chat.photo.strippedBitmap;
                    }
                    avatarView.setImage(ImageLocation.getForChat(chat, ImageLocation.TYPE_SMALL), "50_50", thumb, chat);
                    catLabel = ChatObject.isChannelAndNotMegaGroup(chat) ? getString(R.string.DiscussChannel) : getString(R.string.AccDescrGroup);
                } else if (peer instanceof TLRPC.User user) {
                    avatarView.setRoundRadius(dp(20));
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
                    } else {
                        catLabel = getString(R.string.RecentCategoryUsers);
                    }
                } else {
                    catLabel = "";
                }

                titleView.setText(Emoji.replaceEmoji(title, titleView.getPaint().getFontMetricsInt(), false));
                String username = getPeerUsername(peer);
                if (!TextUtils.isEmpty(username)) {
                    subtitleView.setText(catLabel + " · @" + username);
                } else {
                    subtitleView.setText(catLabel);
                }
            }
        }
    }

    private static LinkedList<Long> getRecentDialogs(int currentAccount) {
        LinkedList<Long> recentDialog = recentDialogs.get(currentAccount);
        if (recentDialog == null) {
            recentDialog = new LinkedList<>();
            String list = preferences.getString("recents_" + currentAccount, null);
            if (!TextUtils.isEmpty(list)) {
                byte[] bytes = Base64.decode(list, Base64.NO_WRAP | Base64.NO_PADDING);
                SerializedData data = new SerializedData(bytes);
                int count = data.readInt32(false);
                for (int a = 0; a < count; a++) {
                    recentDialog.add(data.readInt64(false));
                }
                data.cleanup();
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

        if (recentDialog.size() > MAX_RECENT_DIALOGS) {
            recentDialog.removeLast();
        }
        recentDialog.addFirst(dialogId);
        LinkedList<Long> finalRecentDialog = new LinkedList<>(recentDialog);
        Utilities.globalQueue.postRunnable(() -> saveRecentDialogs(currentAccount, finalRecentDialog));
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
