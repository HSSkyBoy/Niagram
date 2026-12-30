package org.telegram.ui.Components;

import android.graphics.drawable.Drawable;
import android.view.View;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.DialogObject;
import org.telegram.tgnet.TLObject;
import org.telegram.tlgen.*;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.Premium.PremiumGradient;

public class StatusBadgeComponent {

    private final View parentView;
    private final AnimatedEmojiDrawable.SwapAnimatedEmojiDrawable statusDrawable;
    private Drawable verifiedDrawable;

    public StatusBadgeComponent(View parentView) {
        this(parentView, 18);
    }

    public StatusBadgeComponent(View parentView, int sizeDp) {
        this.parentView = parentView;
        statusDrawable = new AnimatedEmojiDrawable.SwapAnimatedEmojiDrawable(parentView, AndroidUtilities.dp(sizeDp));
    }

    public Drawable updateDrawable(TLObject object, int colorFilter, boolean animated) {
        if (object instanceof TLGen_User) {
            return updateDrawable((TLGen_User) object, null, colorFilter, animated);
        } else if (object instanceof TLGen_Chat) {
            return updateDrawable(null, (TLGen_Chat) object, colorFilter, animated);
        }
        return updateDrawable(null, null, colorFilter, animated);
    }

    public Drawable updateDrawable(TLGen_User user, TLGen_Chat chat, int colorFilter, boolean animated) {
        if (chat != null && top.nkbe.niagram.helpers.NiagramVerifiedHelper.isVerified(chat)) {
            android.content.Context context = parentView != null ? parentView.getContext() : org.telegram.messenger.ApplicationLoader.applicationContext;
            Drawable d = top.nkbe.niagram.helpers.NiagramVerifiedHelper.createVerifiedDrawable(context, top.nkbe.niagram.helpers.NiagramVerifiedHelper.getChatVerifiedType(chat), Theme.getColor(Theme.key_chats_verifiedBackground));
            statusDrawable.set(d, animated);
            statusDrawable.setColor(null);
        } else if (chat != null && DialogObject.getEmojiStatusDocumentId(chat.emoji_status) != 0) {
            statusDrawable.set(DialogObject.getEmojiStatusDocumentId(chat.emoji_status), animated);
            statusDrawable.setColor(colorFilter);
        } else if (user != null && top.nkbe.niagram.helpers.NiagramVerifiedHelper.isVerified(user)) {
            android.content.Context context = parentView != null ? parentView.getContext() : org.telegram.messenger.ApplicationLoader.applicationContext;
            Drawable d = top.nkbe.niagram.helpers.NiagramVerifiedHelper.createVerifiedDrawable(context, top.nkbe.niagram.helpers.NiagramVerifiedHelper.getUserVerifiedType(user), Theme.getColor(Theme.key_chats_verifiedBackground));
            statusDrawable.set(d, animated);
            statusDrawable.setColor(null);
        } else if (user != null && DialogObject.getEmojiStatusDocumentId(user.emoji_status) != 0) {
            statusDrawable.set(DialogObject.getEmojiStatusDocumentId(user.emoji_status), animated);
            statusDrawable.setColor(colorFilter);
        } else if (user != null && user.premium) {
            statusDrawable.set(PremiumGradient.getInstance().premiumStarDrawableMini, animated);
            statusDrawable.setColor(colorFilter);
        } else {
            statusDrawable.set((Drawable) null, animated);
            statusDrawable.setColor(null);
        }
        return statusDrawable;
    }

    public Drawable getDrawable() {
        return statusDrawable;
    }

    public void onAttachedToWindow() {
        statusDrawable.attach();
    }

    public void onDetachedFromWindow() {
        statusDrawable.detach();
    }
}
