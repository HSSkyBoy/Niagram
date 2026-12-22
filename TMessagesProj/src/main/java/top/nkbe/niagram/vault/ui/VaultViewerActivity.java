package top.nkbe.niagram.vault.ui;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.app.Activity;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.os.SystemClock;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.R;
import org.telegram.messenger.SendMessagesHelper;
import org.telegram.messenger.UserConfig;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.LayoutHelper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import top.nkbe.niagram.vault.core.VaultMerger;
import top.nkbe.niagram.vault.model.VaultPayloadV1;

/**
 * Offline, read-only viewer for unlocked Niagram Vault contents.
 * Enforces FLAG_SECURE, auto-locks after 30s in the background, keeps all plaintext
 * strictly in memory, and clears sensitive clipboard copies after 45s.
 */
public class VaultViewerActivity extends BaseFragment {

    private static final int TAB_MESSAGES = 0;
    private static final int TAB_CONTACTS = 1;
    private static final long AUTO_LOCK_MS = 30_000L;

    private VaultPayloadV1 payload;
    private int currentTab = TAB_MESSAGES;
    private String searchQuery = "";
    private String selectedTag;
    private Long selectedDialogId;

    private boolean appliedSecureFlag;
    private long pausedAtElapsedMs;

    private final List<VaultPayloadV1.VaultMessage> visibleMessages = new ArrayList<>();
    private final List<VaultPayloadV1.ContactRecord> visibleContacts = new ArrayList<>();
    private final Map<Long, String> savedDialogNames = new HashMap<>();

    private TextView tabMessagesView;
    private TextView tabContactsView;
    private HorizontalScrollView chipScrollView;
    private LinearLayout chipsLayout;
    private TextView emptyView;
    private RecyclerView recyclerView;
    private VaultAdapter adapter;

    @Override
    public View createView(Context context) {
        payload = VaultSessionHolder.getPayload();
        if (payload == null) {
            finishFragment();
            return new FrameLayout(context);
        }

        if (payload.savedDialogs != null) {
            for (VaultPayloadV1.SavedDialogRecord d : payload.savedDialogs) {
                if (d != null && !TextUtils.isEmpty(d.displayName)) {
                    savedDialogNames.put(d.dialogId, d.displayName);
                }
            }
        }

        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setAllowOverlayTitle(true);
        String title = VaultSessionHolder.getTitle();
        actionBar.setTitle(TextUtils.isEmpty(title) ? getString(R.string.VaultTitle) : title);
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                }
            }
        });

        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray));

        // Search input
        LinearLayout searchWrap = new LinearLayout(context);
        searchWrap.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
        searchWrap.setPadding(dp(16), dp(8), dp(16), dp(8));
        EditTextBoldCursor searchField = new EditTextBoldCursor(context);
        searchField.setHint(getString(R.string.Search));
        searchField.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        searchField.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        searchField.setHintTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteHintText));
        searchField.setCursorColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueHeader));
        searchField.setCursorSize(dp(18));
        searchField.setCursorWidth(1.5f);
        searchField.setSingleLine(true);
        GradientDrawable searchBg = new GradientDrawable();
        searchBg.setCornerRadius(dp(18));
        searchBg.setColor(Theme.getColor(Theme.key_windowBackgroundGray));
        searchField.setBackground(searchBg);
        searchField.setPadding(dp(14), dp(8), dp(14), dp(8));
        searchField.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                searchQuery = s != null ? s.toString() : "";
                applyFilters();
            }
        });
        searchWrap.addView(searchField, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 38));
        root.addView(searchWrap, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        // Tabs
        LinearLayout tabBar = new LinearLayout(context);
        tabBar.setOrientation(LinearLayout.HORIZONTAL);
        tabBar.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
        int msgTotal = payload.messages != null ? payload.messages.size() : 0;
        int contactTotal = payload.contacts != null ? payload.contacts.size() : 0;

        tabMessagesView = createTabView(context, getString(R.string.VaultTabMessages) + " (" + msgTotal + ")", TAB_MESSAGES);
        tabContactsView = createTabView(context, getString(R.string.VaultTabContacts) + " (" + contactTotal + ")", TAB_CONTACTS);
        tabBar.addView(tabMessagesView, LayoutHelper.createLinear(0, 44, 1f));
        tabBar.addView(tabContactsView, LayoutHelper.createLinear(0, 44, 1f));
        root.addView(tabBar, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 44));

        // Optional filter chips (tags / saved dialogs)
        chipScrollView = new HorizontalScrollView(context);
        chipScrollView.setHorizontalScrollBarEnabled(false);
        chipScrollView.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));
        chipsLayout = new LinearLayout(context);
        chipsLayout.setOrientation(LinearLayout.HORIZONTAL);
        chipsLayout.setPadding(dp(12), dp(6), dp(12), dp(8));
        chipScrollView.addView(chipsLayout, LayoutHelper.createScroll(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.LEFT));
        root.addView(chipScrollView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        rebuildFilterChips(context);

        View divider = new View(context);
        divider.setBackgroundColor(Theme.getColor(Theme.key_divider));
        root.addView(divider, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 1));

        FrameLayout listContainer = new FrameLayout(context);
        recyclerView = new RecyclerView(context);
        recyclerView.setLayoutManager(new LinearLayoutManager(context));
        recyclerView.setPadding(0, dp(6), 0, dp(12));
        recyclerView.setClipToPadding(false);
        adapter = new VaultAdapter();
        recyclerView.setAdapter(adapter);
        listContainer.addView(recyclerView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        emptyView = new TextView(context);
        emptyView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        emptyView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
        emptyView.setGravity(Gravity.CENTER);
        emptyView.setText(getString(R.string.NoResult));
        listContainer.addView(emptyView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        root.addView(listContainer, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 0, 1f));

        updateTabStyles();
        applyFilters();
        fragmentView = root;
        return fragmentView;
    }

    @Override
    public void onResume() {
        super.onResume();
        if (pausedAtElapsedMs > 0 && SystemClock.elapsedRealtime() - pausedAtElapsedMs > AUTO_LOCK_MS) {
            VaultSessionHolder.clear();
            payload = null;
            finishFragment();
            return;
        }
        pausedAtElapsedMs = 0L;
        Activity activity = getParentActivity();
        if (activity != null) {
            Window w = activity.getWindow();
            if (w != null && (w.getAttributes().flags & WindowManager.LayoutParams.FLAG_SECURE) == 0) {
                w.addFlags(WindowManager.LayoutParams.FLAG_SECURE);
                appliedSecureFlag = true;
            }
        }
    }

    @Override
    public void onPause() {
        super.onPause();
        pausedAtElapsedMs = SystemClock.elapsedRealtime();
        if (appliedSecureFlag) {
            Activity activity = getParentActivity();
            if (activity != null && activity.getWindow() != null) {
                activity.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
            }
            appliedSecureFlag = false;
        }
    }

    @Override
    public void onFragmentDestroy() {
        super.onFragmentDestroy();
        VaultSessionHolder.clear();
        payload = null;
        visibleMessages.clear();
        visibleContacts.clear();
    }

    private TextView createTabView(Context context, String label, int tabIndex) {
        TextView tv = new TextView(context);
        tv.setText(label);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        tv.setTypeface(AndroidUtilities.bold());
        tv.setGravity(Gravity.CENTER);
        tv.setBackground(Theme.createSelectorDrawable(Theme.getColor(Theme.key_listSelector), 2));
        tv.setOnClickListener(v -> {
            if (currentTab != tabIndex) {
                currentTab = tabIndex;
                updateTabStyles();
                applyFilters();
            }
        });
        return tv;
    }

    private void updateTabStyles() {
        int active = Theme.getColor(Theme.key_windowBackgroundWhiteBlueText);
        int inactive = Theme.getColor(Theme.key_windowBackgroundWhiteGrayText);
        tabMessagesView.setTextColor(currentTab == TAB_MESSAGES ? active : inactive);
        tabContactsView.setTextColor(currentTab == TAB_CONTACTS ? active : inactive);
        boolean showChips = currentTab == TAB_MESSAGES && chipsLayout.getChildCount() > 1;
        chipScrollView.setVisibility(showChips ? View.VISIBLE : View.GONE);
    }

    private void rebuildFilterChips(Context context) {
        chipsLayout.removeAllViews();
        addChip(context, getString(R.string.VaultFilterAll), selectedTag == null && selectedDialogId == null, () -> {
            selectedTag = null;
            selectedDialogId = null;
            rebuildFilterChips(context);
            applyFilters();
        });
        if (payload.savedTags != null) {
            for (VaultPayloadV1.SavedTagRecord tag : payload.savedTags) {
                if (tag == null || TextUtils.isEmpty(tag.reactionKey)) continue;
                String label = tag.reactionKey + (TextUtils.isEmpty(tag.title) ? "" : " " + tag.title);
                boolean active = tag.reactionKey.equals(selectedTag);
                addChip(context, label, active, () -> {
                    selectedTag = active ? null : tag.reactionKey;
                    selectedDialogId = null;
                    rebuildFilterChips(context);
                    applyFilters();
                });
            }
        }
        if (payload.savedDialogs != null && payload.savedDialogs.size() > 1) {
            String sourceLabel = selectedDialogId != null
                    ? (savedDialogNames.containsKey(selectedDialogId) ? savedDialogNames.get(selectedDialogId) : "ID " + selectedDialogId)
                    : getString(R.string.VaultFilterSource);
            addChip(context, sourceLabel + " ▾", selectedDialogId != null, this::showSourceDialogPicker);
        }
        chipScrollView.setVisibility(currentTab == TAB_MESSAGES && chipsLayout.getChildCount() > 1 ? View.VISIBLE : View.GONE);
    }

    private void addChip(Context context, String text, boolean active, Runnable onClick) {
        TextView chip = new TextView(context);
        chip.setText(text);
        chip.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        chip.setPadding(dp(12), dp(6), dp(12), dp(6));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(14));
        bg.setColor(active
                ? Theme.getColor(Theme.key_featuredStickers_addButton)
                : Theme.getColor(Theme.key_windowBackgroundGray));
        chip.setBackground(bg);
        chip.setTextColor(active
                ? Theme.getColor(Theme.key_featuredStickers_buttonText)
                : Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        chip.setOnClickListener(v -> onClick.run());
        LinearLayout.LayoutParams lp = LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 0, 8, 0);
        chipsLayout.addView(chip, lp);
    }

    private void showSourceDialogPicker() {
        Activity activity = getParentActivity();
        if (activity == null || payload == null || payload.savedDialogs == null) return;
        List<VaultPayloadV1.SavedDialogRecord> dialogs = payload.savedDialogs;
        CharSequence[] labels = new CharSequence[dialogs.size() + 1];
        labels[0] = getString(R.string.VaultFilterAll);
        for (int i = 0; i < dialogs.size(); i++) {
            VaultPayloadV1.SavedDialogRecord d = dialogs.get(i);
            labels[i + 1] = !TextUtils.isEmpty(d.displayName) ? d.displayName : ("ID " + d.dialogId);
        }
        new AlertDialog.Builder(activity)
                .setTitle(getString(R.string.VaultFilterSource))
                .setItems(labels, (dialog, which) -> {
                    if (which == 0) {
                        selectedDialogId = null;
                    } else {
                        selectedDialogId = dialogs.get(which - 1).dialogId;
                        selectedTag = null;
                    }
                    rebuildFilterChips(activity);
                    applyFilters();
                })
                .show();
    }

    private void applyFilters() {
        if (payload == null) return;
        if (currentTab == TAB_MESSAGES) {
            visibleMessages.clear();
            visibleMessages.addAll(VaultMerger.filterMessages(payload.messages, searchQuery, selectedDialogId, selectedTag));
            emptyView.setVisibility(visibleMessages.isEmpty() ? View.VISIBLE : View.GONE);
        } else {
            visibleContacts.clear();
            visibleContacts.addAll(VaultMerger.filterContacts(payload.contacts, searchQuery));
            emptyView.setVisibility(visibleContacts.isEmpty() ? View.VISIBLE : View.GONE);
        }
        if (adapter != null) {
            adapter.notifyDataSetChanged();
        }
    }

    private void showMessageActions(VaultPayloadV1.VaultMessage m) {
        Activity activity = getParentActivity();
        if (activity == null) return;
        boolean loggedIn = UserConfig.getInstance(currentAccount).isClientActivated();
        List<CharSequence> options = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        if (!TextUtils.isEmpty(m.text)) {
            options.add(getString(R.string.VaultCopySensitive));
            actions.add(() -> copySensitive(m.text));
        }
        String firstCode = extractFirstCode(m);
        if (!TextUtils.isEmpty(firstCode)) {
            options.add(getString(R.string.VaultCopyCodeSnippet));
            actions.add(() -> copySensitive(firstCode));
        }
        if (loggedIn && !TextUtils.isEmpty(m.text)) {
            options.add(getString(R.string.VaultSendSingleToSaved));
            actions.add(() -> confirmSendSingleToSaved(m));
        }
        showDetailActionDialog(activity, LocaleController.formatDateTime(m.date, true), buildFullMessageText(m), options, actions);
    }

    private void confirmSendSingleToSaved(VaultPayloadV1.VaultMessage m) {
        Activity activity = getParentActivity();
        if (activity == null) return;
        new AlertDialog.Builder(activity)
                .setTitle(getString(R.string.VaultSendSingleToSaved))
                .setMessage(getString(R.string.VaultSendSingleWarning))
                .setNegativeButton(getString(R.string.Cancel), null)
                .setPositiveButton(getString(R.string.Send), (d, w) -> {
                    long selfId = UserConfig.getInstance(currentAccount).getClientUserId();
                    if (selfId == 0) return;
                    String header = "[" + LocaleController.formatDateTime(m.date, false)
                            + (!TextUtils.isEmpty(m.fwdFromName) ? " · " + m.fwdFromName : "") + "]\n";
                    SendMessagesHelper.getInstance(currentAccount).sendMessage(
                            SendMessagesHelper.SendMessageParams.of(header + m.text, selfId)
                    );
                    BulletinFactory.of(this).createSimpleBulletin(R.raw.import_check, getString(R.string.VaultSentToSaved)).show();
                })
                .show();
    }

    private void showContactActions(VaultPayloadV1.ContactRecord c) {
        Activity activity = getParentActivity();
        if (activity == null) return;
        boolean loggedIn = UserConfig.getInstance(currentAccount).isClientActivated();
        List<CharSequence> options = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();

        if (!TextUtils.isEmpty(c.username)) {
            options.add(getString(R.string.VaultCopyUsername) + " (@" + c.username + ")");
            actions.add(() -> copySensitive("@" + c.username));
            options.add(getString(R.string.VaultCopyLink) + " (t.me/" + c.username + ")");
            actions.add(() -> copySensitive("https://t.me/" + c.username));
            if (loggedIn) {
                options.add(getString(R.string.VaultOpenProfile));
                actions.add(() -> MessagesController.getInstance(currentAccount).openByUserName(c.username, this, 1));
            }
        }
        if (!TextUtils.isEmpty(c.phone)) {
            String phone = VaultMerger.formatPhoneForCopy(c.phone);
            options.add(getString(R.string.VaultCopyPhone) + " (" + phone + ")");
            actions.add(() -> copySensitive(phone));
        }
        options.add(getString(R.string.VaultCopyAllContactInfo));
        actions.add(() -> copySensitive(buildContactSummary(c)));

        showDetailActionDialog(activity, VaultMerger.formatContactDisplayName(c), buildContactSummary(c), options, actions);
    }

    private void showDetailActionDialog(
            Activity activity,
            String title,
            String detailText,
            List<CharSequence> options,
            List<Runnable> actions
    ) {
        android.widget.ScrollView scroll = new android.widget.ScrollView(activity);
        LinearLayout content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(22), dp(8), dp(22), dp(4));

        TextView bodyView = new TextView(activity);
        bodyView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        bodyView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        bodyView.setText(detailText);
        bodyView.setTextIsSelectable(true);
        content.addView(bodyView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 12));

        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle(title)
                .setView(scroll)
                .setPositiveButton(getString(R.string.Close), null)
                .create();

        if (!options.isEmpty()) {
            View div = new View(activity);
            div.setBackgroundColor(Theme.getColor(Theme.key_divider));
            content.addView(div, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 1, 0, 0, 0, 4));
            for (int i = 0; i < options.size(); i++) {
                final Runnable action = actions.get(i);
                TextView row = new TextView(activity);
                row.setText(options.get(i));
                row.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
                row.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText));
                row.setPadding(dp(2), dp(11), dp(2), dp(11));
                row.setBackground(Theme.createSelectorDrawable(Theme.getColor(Theme.key_listSelector), 2));
                row.setOnClickListener(v -> {
                    dialog.dismiss();
                    action.run();
                });
                content.addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
            }
        }
        scroll.addView(content, LayoutHelper.createScroll(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP));
        dialog.show();
    }

    private void copySensitive(String text) {
        if (VaultSessionHolder.copySensitiveText(getContext(), getString(R.string.VaultTitle), text)) {
            BulletinFactory.of(this).createSimpleBulletin(R.raw.copy, getString(R.string.VaultCopiedSensitive)).show();
        }
    }

    private String buildFullMessageText(VaultPayloadV1.VaultMessage m) {
        StringBuilder sb = new StringBuilder();
        if (!TextUtils.isEmpty(m.fwdFromName)) {
            sb.append("↳ ").append(m.fwdFromName).append('\n');
        }
        if (m.media != null) {
            sb.append('[').append(formatMediaBadge(m.media)).append("]\n");
        }
        if (!TextUtils.isEmpty(m.text)) {
            sb.append(m.text);
        }
        return sb.toString().trim();
    }

    private String buildContactSummary(VaultPayloadV1.ContactRecord c) {
        StringBuilder sb = new StringBuilder();
        String originalName = ((c.firstName == null ? "" : c.firstName) + " " + (c.lastName == null ? "" : c.lastName)).trim();
        if (!originalName.isEmpty()) sb.append(originalName).append('\n');
        if (!TextUtils.isEmpty(c.localName)) sb.append(getString(R.string.VaultLocalNameLabel)).append(": ").append(c.localName).append('\n');
        if (!TextUtils.isEmpty(c.username)) sb.append('@').append(c.username).append('\n');
        if (!TextUtils.isEmpty(c.phone)) sb.append(VaultMerger.formatPhoneForCopy(c.phone)).append('\n');
        if (!TextUtils.isEmpty(c.about)) sb.append(c.about).append('\n');
        sb.append("ID: ").append(c.userId);
        return sb.toString().trim();
    }

    private String formatMediaBadge(VaultPayloadV1.MediaMeta media) {
        String base;
        if ("photo".equals(media.kind)) {
            base = getString(R.string.VaultMediaPhoto);
        } else if ("video".equals(media.kind)) {
            base = getString(R.string.VaultMediaVideo);
        } else if ("webpage".equals(media.kind)) {
            base = !TextUtils.isEmpty(media.title) ? media.title : media.url;
        } else if (!TextUtils.isEmpty(media.fileName)) {
            base = media.fileName;
        } else {
            base = getString(R.string.VaultMediaFile);
        }
        if (media.sizeBytes > 0) {
            return base + " · " + AndroidUtilities.formatFileSize(media.sizeBytes);
        }
        return base;
    }

    private String extractFirstCode(VaultPayloadV1.VaultMessage m) {
        if (m == null || TextUtils.isEmpty(m.text) || m.entities == null) return "";
        for (VaultPayloadV1.EntityRecord e : m.entities) {
            if ("code".equals(e.type) || "pre".equals(e.type)) {
                int start = Math.max(0, Math.min(m.text.length(), e.offset));
                int end = Math.max(start, Math.min(m.text.length(), e.offset + e.length));
                if (end > start) {
                    return m.text.substring(start, end);
                }
            }
        }
        return "";
    }

    private final class VaultAdapter extends RecyclerView.Adapter<VaultAdapter.Holder> {

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            Context ctx = parent.getContext();
            LinearLayout card = new LinearLayout(ctx);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(14), dp(12), dp(14), dp(12));
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(10));
            bg.setColor(Theme.getColor(Theme.key_windowBackgroundWhite));
            card.setBackground(bg);

            RecyclerView.LayoutParams lp = new RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            lp.setMargins(dp(12), dp(4), dp(12), dp(4));
            card.setLayoutParams(lp);

            TextView meta = new TextView(ctx);
            meta.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
            meta.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlueText));
            card.addView(meta, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 4));

            TextView body = new TextView(ctx);
            body.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
            body.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
            body.setMaxLines(6);
            body.setEllipsize(TextUtils.TruncateAt.END);
            card.addView(body, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

            TextView sub = new TextView(ctx);
            sub.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
            sub.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
            sub.setMaxLines(2);
            sub.setEllipsize(TextUtils.TruncateAt.END);
            card.addView(sub, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 4, 0, 0));

            return new Holder(card, meta, body, sub);
        }

        @Override
        public void onBindViewHolder(@NonNull Holder h, int position) {
            if (currentTab == TAB_MESSAGES) {
                VaultPayloadV1.VaultMessage m = visibleMessages.get(position);
                StringBuilder meta = new StringBuilder(LocaleController.formatDateTime(m.date, true));
                if (!TextUtils.isEmpty(m.fwdFromName)) {
                    meta.append(" · ↳ ").append(m.fwdFromName);
                }
                if (m.tags != null && !m.tags.isEmpty()) {
                    meta.append(" · ").append(TextUtils.join(" ", m.tags));
                }
                h.meta.setText(meta.toString());
                h.body.setText(!TextUtils.isEmpty(m.text) ? m.text : (m.media != null ? "[" + formatMediaBadge(m.media) + "]" : ""));
                if (m.media != null && !TextUtils.isEmpty(m.text)) {
                    h.sub.setVisibility(View.VISIBLE);
                    h.sub.setText("[" + formatMediaBadge(m.media) + "]");
                } else {
                    h.sub.setVisibility(View.GONE);
                }
                h.itemView.setOnClickListener(v -> showMessageActions(m));
            } else {
                VaultPayloadV1.ContactRecord c = visibleContacts.get(position);
                VaultMerger.ContactRecoveryType type = VaultMerger.classifyContactRecovery(c);
                String badge;
                if (type == VaultMerger.ContactRecoveryType.PHONE) {
                    badge = getString(R.string.VaultRecoveryPhone);
                } else if (type == VaultMerger.ContactRecoveryType.USERNAME) {
                    badge = getString(R.string.VaultRecoveryUsername);
                } else {
                    badge = getString(R.string.VaultRecoveryRefOnly);
                }
                h.meta.setText(badge + (c.mutual ? " · " + getString(R.string.VaultMutualContact) : ""));
                h.body.setText(VaultMerger.formatContactDisplayName(c));

                StringBuilder sub = new StringBuilder();
                if (!TextUtils.isEmpty(c.username)) sub.append('@').append(c.username);
                if (!TextUtils.isEmpty(c.phone)) {
                    if (sub.length() > 0) sub.append(" · ");
                    sub.append(VaultMerger.formatPhoneForCopy(c.phone));
                }
                if (!TextUtils.isEmpty(c.about)) {
                    if (sub.length() > 0) sub.append('\n');
                    sub.append(c.about);
                }
                if (sub.length() > 0) {
                    h.sub.setVisibility(View.VISIBLE);
                    h.sub.setText(sub.toString());
                } else {
                    h.sub.setVisibility(View.GONE);
                }
                h.itemView.setOnClickListener(v -> showContactActions(c));
            }
        }

        @Override
        public int getItemCount() {
            return currentTab == TAB_MESSAGES ? visibleMessages.size() : visibleContacts.size();
        }

        final class Holder extends RecyclerView.ViewHolder {
            final TextView meta;
            final TextView body;
            final TextView sub;

            Holder(View itemView, TextView meta, TextView body, TextView sub) {
                super(itemView);
                this.meta = meta;
                this.body = body;
                this.sub = sub;
            }
        }
    }
}
