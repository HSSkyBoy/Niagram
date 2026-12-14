package top.nkbe.niagram.settings;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.LocaleController.getString;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.core.graphics.ColorUtils;
import androidx.recyclerview.widget.DefaultItemAnimator;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LiteMode;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.EdgeToEdgeSupportMode;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.HeaderCell;
import org.telegram.ui.Cells.ShadowSectionCell;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Cells.TextInfoPrivacyCell;
import org.telegram.ui.Cells.TextSettingsCell;
import org.telegram.ui.Components.BlurredRecyclerView;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.SizeNotifierFrameLayout;
import org.telegram.ui.Components.blur3.BlurredBackgroundDrawableViewFactory;
import org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable;
import org.telegram.ui.Components.blur3.drawable.color.BlurredBackgroundProvider;
import org.telegram.ui.Components.blur3.drawable.color.impl.BlurredBackgroundProviderImpl;
import org.telegram.utils.glass.GlassEngine;
import org.telegram.utils.glass.source.GlassSourceBitmap;
import org.telegram.utils.glass.source.GlassSourceColor;
import org.telegram.utils.glass.source.GlassSourceWrapped;

import kotlin.Unit;
import top.nkbe.niagram.config.NyaConfig;
import top.nkbe.niagram.helpers.ChatHeaderConfigHelper;
import top.nkbe.niagram.ui.PopupBuilder;

public class NekoChatHeaderSettingsActivity extends BaseFragment {

    private static final int VIEW_TYPE_PREVIEW = 0;
    private static final int VIEW_TYPE_HEADER = 1;
    private static final int VIEW_TYPE_CHECK = 2;
    private static final int VIEW_TYPE_SETTINGS = 3;
    private static final int VIEW_TYPE_INFO = 4;
    private static final int VIEW_TYPE_DIVIDER = 5;

    private BlurredRecyclerView listView;
    private ListAdapter listAdapter;
    private ChatHeaderPreviewCell previewCell;

    private int rowCount;
    private int previewRow = -1;
    private int dividerPreviewRow = -1;
    private int headerCapsuleRow = -1;
    private int compactCapsuleRow = -1;
    private int avatarPositionRow = -1;
    private int centerTitleRow = -1;
    private int hideCapsuleBgRow = -1;
    private int hideTopicIconRow = -1;
    private int hideAvatarArrowBadgeRow = -1;
    private int infoRow = -1;
    private int resetRow = -1;
    private int dividerResetRow = -1;

    @Override
    public ActionBar createActionBar(Context context) {
        ActionBar bar = super.createActionBar(context);
        bar.setBackgroundColor(getThemedColor(Theme.key_windowBackgroundWhite));
        bar.setItemsColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText), false);
        bar.setTitleColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
        bar.setCastShadows(false);
        return bar;
    }

    @Override
    public boolean isLightStatusBar() {
        return ColorUtils.calculateLuminance(getThemedColor(Theme.key_windowBackgroundWhite)) > 0.7;
    }

    @Override
    public boolean isSupportEdgeToEdge() {
        return true;
    }

    @Override
    public EdgeToEdgeSupportMode getEdgeToEdgeSupportMode() {
        return EdgeToEdgeSupportMode.VERTICAL;
    }

    @Override
    public void onInsets(int left, int top, int right, int bottom) {
        if (listView != null) {
            listView.setPadding(0, 0, 0, bottom);
            listView.setClipToPadding(false);
        }
    }

    @Override
    public boolean onFragmentCreate() {
        super.onFragmentCreate();
        updateRows();
        return true;
    }

    private void updateRows() {
        rowCount = 0;
        previewRow = rowCount++;
        dividerPreviewRow = rowCount++;

        headerCapsuleRow = rowCount++;
        compactCapsuleRow = rowCount++;
        avatarPositionRow = rowCount++;
        centerTitleRow = rowCount++;
        hideCapsuleBgRow = rowCount++;
        hideTopicIconRow = rowCount++;
        hideAvatarArrowBadgeRow = rowCount++;
        infoRow = rowCount++;

        resetRow = rowCount++;
        dividerResetRow = rowCount++;
    }

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setTitle(getString(R.string.ChatHeaderSettings));
        if (AndroidUtilities.isTablet()) {
            actionBar.setOccupyStatusBar(false);
        }
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                }
            }
        });

        SizeNotifierFrameLayout frameLayout = new SizeNotifierFrameLayout(context);
        frameLayout.setBackgroundColor(getThemedColor(Theme.key_windowBackgroundGray));
        fragmentView = frameLayout;

        listView = new BlurredRecyclerView(context);
        listView.additionalClipBottom = dp(200);
        listView.setLayoutManager(new LinearLayoutManager(context, LinearLayoutManager.VERTICAL, false));
        listView.setVerticalScrollBarEnabled(false);
        listView.setSections(dp(16), dp(24), true);
        listView.setItemAnimator(new DefaultItemAnimator());
        listAdapter = new ListAdapter(context);
        listView.setAdapter(listAdapter);
        frameLayout.addView(listView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        actionBar.setAdaptiveBackground(listView);

        listView.setOnItemClickListener((view, position) -> {
            if (position == compactCapsuleRow) {
                boolean next = !NyaConfig.INSTANCE.getChatHeaderCompactCapsule().Bool();
                NyaConfig.INSTANCE.getChatHeaderCompactCapsule().setConfigBool(next);
                if (view instanceof TextCheckCell cell) {
                    cell.setChecked(next);
                }
                refreshPreview();
            } else if (position == avatarPositionRow) {
                showAvatarPositionPopup(view);
            } else if (position == centerTitleRow) {
                boolean next = !NyaConfig.INSTANCE.getChatHeaderCenterTitle().Bool();
                NyaConfig.INSTANCE.getChatHeaderCenterTitle().setConfigBool(next);
                if (view instanceof TextCheckCell cell) {
                    cell.setChecked(next);
                }
                refreshPreview();
            } else if (position == hideCapsuleBgRow) {
                boolean next = !NyaConfig.INSTANCE.getChatHeaderHideCapsuleBg().Bool();
                NyaConfig.INSTANCE.getChatHeaderHideCapsuleBg().setConfigBool(next);
                if (view instanceof TextCheckCell cell) {
                    cell.setChecked(next);
                }
                refreshPreview();
            } else if (position == hideTopicIconRow) {
                boolean next = !NyaConfig.INSTANCE.getChatHeaderHideTopicIcon().Bool();
                NyaConfig.INSTANCE.getChatHeaderHideTopicIcon().setConfigBool(next);
                if (view instanceof TextCheckCell cell) {
                    cell.setChecked(next);
                }
            } else if (position == hideAvatarArrowBadgeRow) {
                boolean next = !NyaConfig.INSTANCE.getHideAvatarArrowBadge().Bool();
                NyaConfig.INSTANCE.getHideAvatarArrowBadge().setConfigBool(next);
                if (view instanceof TextCheckCell cell) {
                    cell.setChecked(next);
                }
                NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.mainUserInfoChanged);
            } else if (position == resetRow) {
                showResetConfirmation();
            }
        });

        return fragmentView;
    }

    @Override
    public void onResume() {
        super.onResume();
        if (previewCell != null) {
            previewCell.refreshGlass();
        }
    }

    private String getAvatarPositionLabel(int pos) {
        return switch (ChatHeaderConfigHelper.clampAvatarPosition(pos)) {
            case ChatHeaderConfigHelper.AVATAR_RIGHT -> getString(R.string.ChatHeaderAvatarRight);
            case ChatHeaderConfigHelper.AVATAR_HIDDEN -> getString(R.string.ChatHeaderAvatarHidden);
            default -> getString(R.string.ChatHeaderAvatarLeft);
        };
    }

    private void showAvatarPositionPopup(View anchor) {
        if (getParentActivity() == null || anchor == null) {
            return;
        }
        String[] labels = new String[]{
                getString(R.string.ChatHeaderAvatarLeft),
                getString(R.string.ChatHeaderAvatarRight),
                getString(R.string.ChatHeaderAvatarHidden)
        };
        PopupBuilder builder = new PopupBuilder(anchor);
        builder.setItems(labels, (which, __) -> {
            NyaConfig.INSTANCE.getChatHeaderAvatarPosition().setConfigInt(ChatHeaderConfigHelper.clampAvatarPosition(which));
            if (listAdapter != null && avatarPositionRow >= 0) {
                listAdapter.notifyItemChanged(avatarPositionRow);
            }
            refreshPreview();
            return Unit.INSTANCE;
        });
        builder.show();
    }

    @SuppressLint("NotifyDataSetChanged")
    private void showResetConfirmation() {
        if (getParentActivity() == null) {
            return;
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity());
        builder.setTitle(getString(R.string.ChatHeaderResetDefaults));
        builder.setMessage(getString(R.string.ChatHeaderResetConfirm));
        builder.setPositiveButton(getString(R.string.Reset), (dialog, which) -> {
            ChatHeaderConfigHelper.resetDefaults();
            if (listAdapter != null) {
                listAdapter.notifyDataSetChanged();
            }
            refreshPreview();
            BulletinFactory.of(this).createSimpleBulletin(R.raw.info, getString(R.string.ChatHeaderResetDone)).show();
        });
        builder.setNegativeButton(getString(R.string.Cancel), null);
        AlertDialog dialog = builder.create();
        showDialog(dialog);
        View positive = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        if (positive instanceof android.widget.TextView tv) {
            tv.setTextColor(getThemedColor(Theme.key_text_RedBold));
        }
    }

    private void refreshPreview() {
        if (previewCell != null) {
            previewCell.invalidate();
        }
    }

    private class ListAdapter extends RecyclerListView.SelectionAdapter {
        private final Context mContext;

        ListAdapter(Context context) {
            mContext = context;
        }

        @Override
        public int getItemCount() {
            return rowCount;
        }

        @Override
        public int getItemViewType(int position) {
            if (position == previewRow) {
                return VIEW_TYPE_PREVIEW;
            } else if (position == headerCapsuleRow) {
                return VIEW_TYPE_HEADER;
            } else if (position == compactCapsuleRow || position == centerTitleRow || position == hideCapsuleBgRow || position == hideTopicIconRow || position == hideAvatarArrowBadgeRow) {
                return VIEW_TYPE_CHECK;
            } else if (position == avatarPositionRow || position == resetRow) {
                return VIEW_TYPE_SETTINGS;
            } else if (position == infoRow) {
                return VIEW_TYPE_INFO;
            }
            return VIEW_TYPE_DIVIDER;
        }

        @Override
        public boolean isEnabled(RecyclerView.ViewHolder holder) {
            int type = holder.getItemViewType();
            return type == VIEW_TYPE_CHECK || type == VIEW_TYPE_SETTINGS;
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view;
            switch (viewType) {
                case VIEW_TYPE_PREVIEW -> {
                    previewCell = new ChatHeaderPreviewCell(mContext);
                    view = previewCell;
                }
                case VIEW_TYPE_HEADER -> view = new HeaderCell(mContext);
                case VIEW_TYPE_CHECK -> view = new TextCheckCell(mContext);
                case VIEW_TYPE_SETTINGS -> view = new TextSettingsCell(mContext);
                case VIEW_TYPE_INFO -> view = new TextInfoPrivacyCell(mContext);
                default -> view = new ShadowSectionCell(mContext);
            }
            view.setLayoutParams(new RecyclerView.LayoutParams(RecyclerView.LayoutParams.MATCH_PARENT, RecyclerView.LayoutParams.WRAP_CONTENT));
            return new RecyclerListView.Holder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            int type = holder.getItemViewType();
            if (type == VIEW_TYPE_HEADER) {
                HeaderCell cell = (HeaderCell) holder.itemView;
                cell.setText(getString(R.string.ChatHeaderCapsuleSection));
            } else if (type == VIEW_TYPE_CHECK) {
                TextCheckCell cell = (TextCheckCell) holder.itemView;
                if (position == compactCapsuleRow) {
                    cell.setTextAndValueAndCheck(
                            getString(R.string.ChatHeaderCompactCapsule),
                            getString(R.string.ChatHeaderCompactCapsuleInfo),
                            NyaConfig.INSTANCE.getChatHeaderCompactCapsule().Bool(),
                            true,
                            true);
                } else if (position == centerTitleRow) {
                    cell.setTextAndCheck(getString(R.string.ChatHeaderCenterTitle), NyaConfig.INSTANCE.getChatHeaderCenterTitle().Bool(), true);
                } else if (position == hideCapsuleBgRow) {
                    cell.setTextAndCheck(getString(R.string.ChatHeaderHideCapsuleBg), NyaConfig.INSTANCE.getChatHeaderHideCapsuleBg().Bool(), true);
                } else if (position == hideTopicIconRow) {
                    cell.setTextAndValueAndCheck(
                            getString(R.string.ChatHeaderHideTopicIcon),
                            getString(R.string.ChatHeaderHideTopicIconInfo),
                            NyaConfig.INSTANCE.getChatHeaderHideTopicIcon().Bool(),
                            true,
                            true);
                } else if (position == hideAvatarArrowBadgeRow) {
                    cell.setTextAndValueAndCheck(
                            getString(R.string.HideAvatarArrowBadge),
                            getString(R.string.HideAvatarArrowBadgeInfo),
                            NyaConfig.INSTANCE.getHideAvatarArrowBadge().Bool(),
                            true,
                            false);
                }
            } else if (type == VIEW_TYPE_SETTINGS) {
                TextSettingsCell cell = (TextSettingsCell) holder.itemView;
                if (position == avatarPositionRow) {
                    cell.setTextColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
                    cell.setTextAndValue(
                            getString(R.string.ChatHeaderAvatarPosition),
                            getAvatarPositionLabel(NyaConfig.INSTANCE.getChatHeaderAvatarPosition().Int()),
                            true,
                            true);
                } else if (position == resetRow) {
                    cell.setTextColor(getThemedColor(Theme.key_text_RedRegular));
                    cell.setText(getString(R.string.ChatHeaderResetDefaults), false);
                }
            } else if (type == VIEW_TYPE_INFO) {
                TextInfoPrivacyCell cell = (TextInfoPrivacyCell) holder.itemView;
                cell.setText(getString(R.string.ChatHeaderSettingsInfo));
            }
        }
    }

    private class ChatHeaderPreviewCell extends FrameLayout {

        private static final int PILL_SIZE_DP = 44;

        private final GlassSourceBitmap glassBitmapSource = new GlassSourceBitmap();
        private final GlassSourceWrapped glassWrapped = new GlassSourceWrapped();
        private final BlurredBackgroundDrawableViewFactory glassFactory;
        private final BlurredBackgroundProvider capsuleProvider;

        private BlurredBackgroundDrawable backDrawable;
        private BlurredBackgroundDrawable capsuleDrawable;
        private BlurredBackgroundDrawable menuDrawable;

        private Bitmap sceneBitmap;
        private Bitmap blurredGlassBitmap;
        private int lastMeasuredWidth;
        private int lastMeasuredHeight;
        private Drawable lastWallpaper;
        private boolean lastDark;
        private int lastGlassGen = -1;

        private final Paint bubblePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint avatarBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint iconPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path backPath = new Path();
        private final TextPaint avatarLetterPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint titlePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint subPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final RectF tmpRect = new RectF();

        ChatHeaderPreviewCell(Context context) {
            super(context);
            setWillNotDraw(false);
            setClipChildren(false);

            glassFactory = new BlurredBackgroundDrawableViewFactory(glassWrapped);
            capsuleProvider = BlurredBackgroundProviderImpl.topPanelChatActivity(getResourceProvider());

            titlePaint.setTypeface(AndroidUtilities.bold());
            titlePaint.setTextSize(dp(15.5f));
            subPaint.setTextSize(dp(12f));
            avatarLetterPaint.setTypeface(AndroidUtilities.bold());
            avatarLetterPaint.setTextSize(dp(14));
            avatarLetterPaint.setTextAlign(Paint.Align.CENTER);

            iconPaint.setStyle(Paint.Style.STROKE);
            iconPaint.setStrokeCap(Paint.Cap.ROUND);
            iconPaint.setStrokeJoin(Paint.Join.ROUND);
            iconPaint.setStrokeWidth(dp(2));

            rebuildDrawables();
        }

        private void rebuildDrawables() {
            final boolean blurOn = LiteMode.isEnabled(LiteMode.FLAG_CHAT_BLUR);
            final boolean liquidOn = Build.VERSION.SDK_INT >= 33 && LiteMode.isEnabled(LiteMode.FLAG_LIQUID_GLASS);

            lastGlassGen = GlassEngine.getGlassSettingsGenerationId();
            glassFactory.setLiquidGlassEffectAllowed(liquidOn);
            glassWrapped.setSource(blurOn ? glassBitmapSource : new GlassSourceColor());

            backDrawable = glassFactory.create(this, capsuleProvider);
            backDrawable.setRadius(dp(PILL_SIZE_DP / 2f));
            capsuleDrawable = glassFactory.create(this, capsuleProvider);
            capsuleDrawable.setRadius(dp(PILL_SIZE_DP / 2f));
            menuDrawable = glassFactory.create(this, capsuleProvider);
            menuDrawable.setRadius(dp(PILL_SIZE_DP / 2f));
            if (liquidOn) {
                backDrawable.setLiquidGlassEffectAllowed();
                capsuleDrawable.setLiquidGlassEffectAllowed();
                menuDrawable.setLiquidGlassEffectAllowed();
            }
        }

        void refreshGlass() {
            if (lastGlassGen != GlassEngine.getGlassSettingsGenerationId()) {
                rebuildDrawables();
            }
            if (getMeasuredWidth() > 0 && getMeasuredHeight() > 0) {
                ensureSceneBitmaps(getMeasuredWidth(), getMeasuredHeight(), false);
            }
            if (backDrawable != null) {
                backDrawable.updateColors();
                backDrawable.invalidateSelf();
            }
            if (capsuleDrawable != null) {
                capsuleDrawable.updateColors();
                capsuleDrawable.invalidateSelf();
            }
            if (menuDrawable != null) {
                menuDrawable.updateColors();
                menuDrawable.invalidateSelf();
            }
            invalidate();
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(dp(146), MeasureSpec.EXACTLY));
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            if (w > 0 && h > 0) {
                ensureSceneBitmaps(w, h, true);
            }
        }

        private void ensureSceneBitmaps(int w, int h, boolean forceRebuild) {
            Drawable wallpaper = Theme.getCachedWallpaperNonBlocking();
            boolean isDark = getResourceProvider() != null ? getResourceProvider().isDark() : Theme.isCurrentThemeDark();
            boolean needScene = forceRebuild || sceneBitmap == null || sceneBitmap.isRecycled()
                    || lastMeasuredWidth != w || lastMeasuredHeight != h || lastWallpaper != wallpaper || lastDark != isDark;
            if (!needScene) {
                return;
            }
            lastMeasuredWidth = w;
            lastMeasuredHeight = h;
            lastWallpaper = wallpaper;
            lastDark = isDark;

            int scale = 4;
            int bw = Math.max(1, w / scale);
            int bh = Math.max(1, h / scale);
            if (sceneBitmap != null && !sceneBitmap.isRecycled()) {
                sceneBitmap.recycle();
            }
            sceneBitmap = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(sceneBitmap);
            c.scale(1f / scale, 1f / scale);
            drawSceneBackground(c, w, h, wallpaper, isDark);

            if (blurredGlassBitmap != null && !blurredGlassBitmap.isRecycled()) {
                blurredGlassBitmap.recycle();
            }
            blurredGlassBitmap = sceneBitmap.copy(Bitmap.Config.ARGB_8888, true);
            Utilities.stackBlurBitmap(blurredGlassBitmap, 6);
            glassBitmapSource.setBitmap(blurredGlassBitmap);
            glassBitmapSource.setParentSize(w, h, 0);
        }

        private void drawSceneBackground(Canvas canvas, int w, int h, Drawable wallpaper, boolean isDark) {
            if (wallpaper != null) {
                wallpaper.setBounds(0, 0, w, h);
                wallpaper.draw(canvas);
            } else {
                Paint bgPaint = new Paint();
                int topColor = isDark ? 0xFF1B2432 : 0xFFE3ECF5;
                int botColor = isDark ? 0xFF281D38 : 0xFFF4EAE1;
                bgPaint.setShader(new LinearGradient(0, 0, w, h, topColor, botColor, Shader.TileMode.CLAMP));
                canvas.drawRect(0, 0, w, h, bgPaint);
            }

            bubblePaint.setColor(getThemedColor(Theme.key_chat_inBubble));
            tmpRect.set(dp(18), dp(22), w * 0.52f, dp(56));
            canvas.drawRoundRect(tmpRect, dp(16), dp(16), bubblePaint);

            bubblePaint.setColor(getThemedColor(Theme.key_chat_outBubble));
            tmpRect.set(w * 0.42f, dp(64), w - dp(18), dp(100));
            canvas.drawRoundRect(tmpRect, dp(16), dp(16), bubblePaint);

            bubblePaint.setColor(getThemedColor(Theme.key_chat_inBubble));
            tmpRect.set(dp(24), dp(106), w * 0.65f, dp(136));
            canvas.drawRoundRect(tmpRect, dp(15), dp(15), bubblePaint);
        }

        @Override
        protected void dispatchDraw(@NonNull Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) {
                super.dispatchDraw(canvas);
                return;
            }
            if (lastGlassGen != GlassEngine.getGlassSettingsGenerationId()) {
                rebuildDrawables();
            }
            ensureSceneBitmaps(w, h, false);

            Drawable wallpaper = Theme.getCachedWallpaperNonBlocking();
            boolean isDark = getResourceProvider() != null ? getResourceProvider().isDark() : Theme.isCurrentThemeDark();
            drawSceneBackground(canvas, w, h, wallpaper, isDark);

            final int edge = dp(10);
            final int pillGap = dp(8);
            final int pillSize = dp(PILL_SIZE_DP);
            final int pillTop = dp(18);
            final int pillBottom = pillTop + pillSize;

            // 1. Back circular pill
            final int backLeft = edge;
            final int backRight = backLeft + pillSize;
            if (backDrawable != null) {
                backDrawable.setBounds(backLeft, pillTop, backRight, pillBottom);
                backDrawable.draw(canvas);
            }

            // 2. Menu circular pill
            final int menuRight = w - edge;
            final int menuLeft = menuRight - pillSize;
            if (menuDrawable != null) {
                menuDrawable.setBounds(menuLeft, pillTop, menuRight, pillBottom);
                menuDrawable.draw(canvas);
            }

            // 3. Center header capsule
            final boolean compact = ChatHeaderConfigHelper.isCompactCapsule();
            final int avatarPos = ChatHeaderConfigHelper.getAvatarPosition();
            final boolean hasAvatar = avatarPos != ChatHeaderConfigHelper.AVATAR_HIDDEN;
            final boolean centerTitle = ChatHeaderConfigHelper.isCenterTitle();
            final boolean hideBg = ChatHeaderConfigHelper.isHideCapsuleBg();

            String previewTitle = getString(R.string.ChatHeaderPreviewTitle);
            String previewSub = getString(R.string.ChatHeaderPreviewSubtitle);
            int maxAvailW = Math.max(0, (menuLeft - pillGap) - (backRight + pillGap));
            int avatarSize = dp(34);
            int avatarGap = dp(8);
            int textEdge = dp(10);

            int visualW = (int) Math.ceil(Math.max(titlePaint.measureText(previewTitle), subPaint.measureText(previewSub)))
                    + (hasAvatar ? (avatarSize + avatarGap + dp(20)) : dp(28));
            int capW = compact
                    ? ChatHeaderConfigHelper.computeCompactBoxWidth(visualW, hasAvatar, dp(148), dp(96), maxAvailW)
                    : maxAvailW;
            int capLeft = backRight + pillGap + Math.max(0, (maxAvailW - capW) / 2);
            int capRight = capLeft + capW;

            if (!hideBg && capsuleDrawable != null) {
                capsuleDrawable.setBounds(capLeft, pillTop, capRight, pillBottom);
                capsuleDrawable.draw(canvas);
            }

            int innerLeft = capLeft + dp(6);
            int innerW = Math.max(0, capW - dp(12));
            int titleW = Math.round(titlePaint.measureText(previewTitle));
            int subW = Math.round(subPaint.measureText(previewSub));
            ChatHeaderConfigHelper.HeaderLayout hl = ChatHeaderConfigHelper.computeHeaderLayout(
                    innerLeft, innerW, avatarSize, avatarGap, textEdge,
                    titleW, subW, avatarPos, hasAvatar, centerTitle);

            if (hasAvatar) {
                float cx = hl.avatarLeft + avatarSize / 2f;
                float cy = pillTop + pillSize / 2f;
                avatarBgPaint.setColor(getThemedColor(Theme.key_chats_actionBackground));
                canvas.drawCircle(cx, cy, avatarSize / 2f, avatarBgPaint);
                avatarLetterPaint.setColor(0xFFFFFFFF);
                float textY = cy - (avatarLetterPaint.descent() + avatarLetterPaint.ascent()) / 2f;
                canvas.drawText("N", cx, textY, avatarLetterPaint);
            }

            CharSequence drawnTitle = TextUtils.ellipsize(previewTitle, titlePaint, hl.textRegionWidth, TextUtils.TruncateAt.END);
            CharSequence drawnSub = TextUtils.ellipsize(previewSub, subPaint, hl.textRegionWidth, TextUtils.TruncateAt.END);
            int drawnTitleW = Math.round(titlePaint.measureText(drawnTitle, 0, drawnTitle.length()));
            int drawnSubW = Math.round(subPaint.measureText(drawnSub, 0, drawnSub.length()));
            int finalTitleX = centerTitle
                    ? hl.textRegionLeft + Math.max(0, (hl.textRegionWidth - drawnTitleW) / 2)
                    : hl.titleLeft;
            int finalSubX = centerTitle
                    ? hl.textRegionLeft + Math.max(0, (hl.textRegionWidth - drawnSubW) / 2)
                    : hl.subtitleLeft;

            titlePaint.setColor(getThemedColor(Theme.key_windowBackgroundWhiteBlackText));
            subPaint.setColor(getThemedColor(Theme.key_windowBackgroundWhiteGrayText));
            canvas.drawText(drawnTitle, 0, drawnTitle.length(), finalTitleX, pillTop + dp(20), titlePaint);
            canvas.drawText(drawnSub, 0, drawnSub.length(), finalSubX, pillTop + dp(35), subPaint);

            // Icons in back & menu pills
            int iconColor = getThemedColor(Theme.key_windowBackgroundWhiteBlackText);
            iconPaint.setColor(iconColor);
            iconPaint.setStyle(Paint.Style.STROKE);
            float bCx = (backLeft + backRight) / 2f;
            float bCy = (pillTop + pillBottom) / 2f;
            backPath.reset();
            backPath.moveTo(bCx + dp(5.5f), bCy);
            backPath.lineTo(bCx - dp(5.5f), bCy);
            backPath.moveTo(bCx - dp(0.5f), bCy - dp(5));
            backPath.lineTo(bCx - dp(5.5f), bCy);
            backPath.lineTo(bCx - dp(0.5f), bCy + dp(5));
            canvas.drawPath(backPath, iconPaint);

            iconPaint.setStyle(Paint.Style.FILL);
            float mCx = (menuLeft + menuRight) / 2f;
            float mCy = (pillTop + pillBottom) / 2f;
            float dotR = dp(1.8f);
            canvas.drawCircle(mCx, mCy - dp(6), dotR, iconPaint);
            canvas.drawCircle(mCx, mCy, dotR, iconPaint);
            canvas.drawCircle(mCx, mCy + dp(6), dotR, iconPaint);

            super.dispatchDraw(canvas);
        }

        @Override
        protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            if (sceneBitmap != null && !sceneBitmap.isRecycled()) {
                sceneBitmap.recycle();
                sceneBitmap = null;
            }
            if (blurredGlassBitmap != null && !blurredGlassBitmap.isRecycled()) {
                blurredGlassBitmap.recycle();
                blurredGlassBitmap = null;
            }
        }
    }
}
