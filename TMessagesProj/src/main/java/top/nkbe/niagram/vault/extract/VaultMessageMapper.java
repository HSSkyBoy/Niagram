package top.nkbe.niagram.vault.extract;

import android.text.TextUtils;

import org.telegram.messenger.DialogObject;
import org.telegram.messenger.UserObject;
import org.telegram.tgnet.TLRPC;

import java.util.Map;

import top.nkbe.niagram.helpers.LocalNameHelper;
import top.nkbe.niagram.vault.model.VaultPayloadV1;

/**
 * Maps Telegram TL objects into the TL-layer-independent {@link VaultPayloadV1} schema.
 * Reused by both LocalCacheExtractor and SavedMessagesSyncEngine.
 */
public final class VaultMessageMapper {

    private VaultMessageMapper() {
    }

    public static VaultPayloadV1.AccountSummary mapAccount(TLRPC.User selfUser, long selfUserId, String triggerReason, boolean autoRescue) {
        VaultPayloadV1.AccountSummary acc = new VaultPayloadV1.AccountSummary();
        acc.userId = selfUserId;
        if (selfUser != null) {
            acc.firstName = safe(selfUser.first_name);
            acc.lastName = safe(selfUser.last_name);
            String uname = UserObject.getPublicUsername(selfUser);
            acc.username = safe(uname != null ? uname : selfUser.username);
            acc.phone = safe(selfUser.phone);
        }
        acc.capturedAtSec = System.currentTimeMillis() / 1000L;
        acc.triggerReason = safe(triggerReason);
        acc.autoRescue = autoRescue;
        return acc;
    }

    public static VaultPayloadV1.VaultMessage mapMessage(
            TLRPC.Message msg,
            long selfUserId,
            Map<Long, TLRPC.User> users,
            Map<Long, TLRPC.Chat> chats
    ) {
        if (msg == null || msg.id <= 0 || msg instanceof TLRPC.TL_messageEmpty || msg instanceof TLRPC.TL_messageService) {
            return null;
        }
        VaultPayloadV1.VaultMessage vm = new VaultPayloadV1.VaultMessage();
        vm.mid = msg.id;
        vm.date = msg.date;
        vm.editDate = msg.edit_date;
        vm.text = safe(msg.message);
        vm.pinned = msg.pinned;
        vm.savedDialogId = resolveSavedDialogId(selfUserId, msg);

        if (msg.reply_to != null && msg.reply_to.reply_to_msg_id != 0) {
            vm.replyToMid = msg.reply_to.reply_to_msg_id;
        }

        if (msg.fwd_from != null) {
            vm.fwdDate = msg.fwd_from.date;
            if (!TextUtils.isEmpty(msg.fwd_from.from_name)) {
                vm.fwdFromName = msg.fwd_from.from_name;
            }
            TLRPC.Peer srcPeer = msg.fwd_from.saved_from_peer != null ? msg.fwd_from.saved_from_peer : msg.fwd_from.from_id;
            if (srcPeer != null) {
                long peerId = DialogObject.getPeerDialogId(srcPeer);
                vm.fwdFromId = peerId;
                if (TextUtils.isEmpty(vm.fwdFromName)) {
                    vm.fwdFromName = resolvePeerName(peerId, users, chats);
                }
            }
        }

        if (msg.entities != null && !msg.entities.isEmpty()) {
            for (TLRPC.MessageEntity entity : msg.entities) {
                VaultPayloadV1.EntityRecord er = mapEntity(entity);
                if (er != null) {
                    vm.entities.add(er);
                }
            }
        }

        if (msg.reactions != null && msg.reactions.reactions_as_tags && msg.reactions.results != null) {
            for (TLRPC.ReactionCount rc : msg.reactions.results) {
                if (rc == null || rc.reaction == null) continue;
                String key = reactionToKey(rc.reaction);
                if (!key.isEmpty() && !vm.tags.contains(key)) {
                    vm.tags.add(key);
                }
            }
        }

        if (msg.media != null && !(msg.media instanceof TLRPC.TL_messageMediaEmpty)) {
            vm.media = mapMediaMeta(msg.media);
        }

        // Skip completely empty entries with neither text nor media.
        if (vm.text.isEmpty() && vm.media == null) {
            return null;
        }
        return vm;
    }

    public static VaultPayloadV1.ContactRecord mapContact(TLRPC.User user, boolean mutual, String about) {
        if (user == null || user.id == 0 || user.self) {
            return null;
        }
        VaultPayloadV1.ContactRecord c = new VaultPayloadV1.ContactRecord();
        c.userId = user.id;
        c.firstName = safe(user.first_name);
        c.lastName = safe(user.last_name);
        try {
            c.localName = safe(LocalNameHelper.getUserNameOverride(user.id));
        } catch (Throwable ignore) {
            c.localName = "";
        }
        String uname = UserObject.getPublicUsername(user);
        c.username = safe(uname != null ? uname : user.username);
        c.phone = safe(user.phone);
        c.mutual = mutual || user.mutual_contact;
        c.deleted = user.deleted;
        c.bot = user.bot;
        c.about = safe(about);
        return c;
    }

    public static VaultPayloadV1.SavedTagRecord mapSavedTag(TLRPC.TL_savedReactionTag tag) {
        if (tag == null || tag.reaction == null) {
            return null;
        }
        String key = reactionToKey(tag.reaction);
        if (key.isEmpty()) {
            return null;
        }
        VaultPayloadV1.SavedTagRecord rec = new VaultPayloadV1.SavedTagRecord();
        rec.reactionKey = key;
        rec.title = safe(tag.title);
        rec.count = tag.count;
        return rec;
    }

    public static String reactionToKey(TLRPC.Reaction reaction) {
        if (reaction instanceof TLRPC.TL_reactionEmoji) {
            return safe(((TLRPC.TL_reactionEmoji) reaction).emoticon);
        } else if (reaction instanceof TLRPC.TL_reactionCustomEmoji) {
            return "custom:" + ((TLRPC.TL_reactionCustomEmoji) reaction).document_id;
        }
        return "";
    }

    public static long resolveSavedDialogId(long selfUserId, TLRPC.Message msg) {
        if (msg.saved_peer_id != null) {
            return DialogObject.getPeerDialogId(msg.saved_peer_id);
        }
        if (msg.from_id != null && msg.from_id.user_id == selfUserId) {
            if (msg.fwd_from != null && msg.fwd_from.saved_from_peer != null) {
                return DialogObject.getPeerDialogId(msg.fwd_from.saved_from_peer);
            } else if (msg.fwd_from != null && msg.fwd_from.from_id != null) {
                return selfUserId;
            } else if (msg.fwd_from != null) {
                return UserObject.ANONYMOUS;
            }
        }
        return selfUserId;
    }

    public static String resolvePeerName(long dialogId, Map<Long, TLRPC.User> users, Map<Long, TLRPC.Chat> chats) {
        if (dialogId == UserObject.ANONYMOUS) {
            return "Anonymous";
        }
        if (dialogId > 0 && users != null) {
            TLRPC.User u = users.get(dialogId);
            if (u != null) {
                String override = null;
                try {
                    override = LocalNameHelper.getUserNameOverride(dialogId);
                } catch (Throwable ignore) {
                }
                if (!TextUtils.isEmpty(override)) return override;
                String name = (safe(u.first_name) + " " + safe(u.last_name)).trim();
                if (!name.isEmpty()) return name;
                String uname = UserObject.getPublicUsername(u);
                if (!TextUtils.isEmpty(uname)) return "@" + uname;
            }
        } else if (dialogId < 0 && chats != null) {
            TLRPC.Chat ch = chats.get(-dialogId);
            if (ch != null && !TextUtils.isEmpty(ch.title)) {
                return ch.title;
            }
        }
        return "";
    }

    public static String resolvePeerUsername(long dialogId, Map<Long, TLRPC.User> users, Map<Long, TLRPC.Chat> chats) {
        if (dialogId > 0 && users != null) {
            TLRPC.User u = users.get(dialogId);
            if (u != null) {
                String uname = UserObject.getPublicUsername(u);
                return safe(uname != null ? uname : u.username);
            }
        } else if (dialogId < 0 && chats != null) {
            TLRPC.Chat ch = chats.get(-dialogId);
            if (ch != null) {
                return safe(ch.username);
            }
        }
        return "";
    }

    private static VaultPayloadV1.EntityRecord mapEntity(TLRPC.MessageEntity entity) {
        if (entity == null || entity.length <= 0) return null;
        String type;
        String url = "";
        String lang = "";
        if (entity instanceof TLRPC.TL_messageEntityBold) {
            type = "bold";
        } else if (entity instanceof TLRPC.TL_messageEntityItalic) {
            type = "italic";
        } else if (entity instanceof TLRPC.TL_messageEntityCode) {
            type = "code";
        } else if (entity instanceof TLRPC.TL_messageEntityPre) {
            type = "pre";
            lang = safe(entity.language);
        } else if (entity instanceof TLRPC.TL_messageEntityTextUrl) {
            type = "text_url";
            url = safe(entity.url);
        } else if (entity instanceof TLRPC.TL_messageEntityUrl) {
            type = "url";
        } else if (entity instanceof TLRPC.TL_messageEntitySpoiler) {
            type = "spoiler";
        } else if (entity instanceof TLRPC.TL_messageEntityStrike) {
            type = "strike";
        } else if (entity instanceof TLRPC.TL_messageEntityUnderline) {
            type = "underline";
        } else if (entity instanceof TLRPC.TL_messageEntityEmail) {
            type = "email";
        } else if (entity instanceof TLRPC.TL_messageEntityPhone) {
            type = "phone";
        } else if (entity instanceof TLRPC.TL_messageEntityMention) {
            type = "mention";
        } else if (entity instanceof TLRPC.TL_messageEntityHashtag) {
            type = "hashtag";
        } else if (entity instanceof TLRPC.TL_messageEntityCashtag) {
            type = "cashtag";
        } else if (entity instanceof TLRPC.TL_messageEntityBlockquote) {
            type = "blockquote";
        } else {
            return null;
        }
        VaultPayloadV1.EntityRecord er = new VaultPayloadV1.EntityRecord();
        er.type = type;
        er.offset = entity.offset;
        er.length = entity.length;
        er.url = url;
        er.language = lang;
        return er;
    }

    private static VaultPayloadV1.MediaMeta mapMediaMeta(TLRPC.MessageMedia media) {
        VaultPayloadV1.MediaMeta meta = new VaultPayloadV1.MediaMeta();
        if (media instanceof TLRPC.TL_messageMediaPhoto) {
            meta.kind = "photo";
            meta.mimeType = "image/jpeg";
            return meta;
        }
        if (media instanceof TLRPC.TL_messageMediaDocument) {
            TLRPC.Document doc = ((TLRPC.TL_messageMediaDocument) media).document;
            meta.kind = "document";
            if (doc != null) {
                meta.mimeType = safe(doc.mime_type);
                meta.sizeBytes = doc.size;
                meta.fileName = safe(doc.file_name);
                if (meta.fileName.isEmpty() && doc.attributes != null) {
                    for (TLRPC.DocumentAttribute attr : doc.attributes) {
                        if (attr instanceof TLRPC.TL_documentAttributeFilename) {
                            meta.fileName = safe(attr.file_name);
                            break;
                        }
                    }
                }
                if (meta.mimeType.startsWith("video/")) {
                    meta.kind = "video";
                } else if (meta.mimeType.startsWith("audio/")) {
                    meta.kind = "audio";
                } else if (meta.mimeType.startsWith("image/")) {
                    meta.kind = "photo";
                }
            }
            return meta;
        }
        if (media instanceof TLRPC.TL_messageMediaWebPage) {
            meta.kind = "webpage";
            TLRPC.WebPage wp = ((TLRPC.TL_messageMediaWebPage) media).webpage;
            if (wp != null) {
                meta.title = safe(wp.title);
                meta.url = safe(wp.url);
            }
            return meta;
        }
        meta.kind = "other";
        return meta;
    }

    private static String safe(String s) {
        return s == null ? "" : s;
    }
}
