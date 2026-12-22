package top.nkbe.niagram.vault.core;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import top.nkbe.niagram.vault.model.VaultPayloadV1;

/**
 * Dependency-free, R8-safe JSON serializer/deserializer for {@link VaultPayloadV1}.
 * Uses strict recursive-descent parsing with bounded nesting depth so malformed imported
 * files cannot trigger reflection errors or stack overflows.
 */
public final class VaultJson {

    private static final int MAX_DEPTH = 16;

    private VaultJson() {
    }

    public static byte[] encodeUtf8(VaultPayloadV1 payload) {
        return encode(payload).getBytes(StandardCharsets.UTF_8);
    }

    public static String encode(VaultPayloadV1 payload) {
        StringBuilder sb = new StringBuilder(1024);
        sb.append('{');
        writeIntField(sb, "schemaVersion", payload.schemaVersion, true);

        sb.append(",\"account\":");
        writeAccount(sb, payload.account != null ? payload.account : new VaultPayloadV1.AccountSummary());

        sb.append(",\"syncCursor\":");
        writeSyncCursor(sb, payload.syncCursor != null ? payload.syncCursor : new VaultPayloadV1.SyncCursor());

        sb.append(",\"messages\":[");
        if (payload.messages != null) {
            for (int i = 0; i < payload.messages.size(); i++) {
                if (i > 0) sb.append(',');
                writeMessage(sb, payload.messages.get(i));
            }
        }
        sb.append(']');

        sb.append(",\"savedDialogs\":[");
        if (payload.savedDialogs != null) {
            for (int i = 0; i < payload.savedDialogs.size(); i++) {
                if (i > 0) sb.append(',');
                writeSavedDialog(sb, payload.savedDialogs.get(i));
            }
        }
        sb.append(']');

        sb.append(",\"savedTags\":[");
        if (payload.savedTags != null) {
            for (int i = 0; i < payload.savedTags.size(); i++) {
                if (i > 0) sb.append(',');
                writeSavedTag(sb, payload.savedTags.get(i));
            }
        }
        sb.append(']');

        sb.append(",\"contacts\":[");
        if (payload.contacts != null) {
            for (int i = 0; i < payload.contacts.size(); i++) {
                if (i > 0) sb.append(',');
                writeContact(sb, payload.contacts.get(i));
            }
        }
        sb.append("]}");
        return sb.toString();
    }

    public static VaultPayloadV1 decodeUtf8(byte[] utf8) {
        return decode(new String(utf8, StandardCharsets.UTF_8));
    }

    @SuppressWarnings("unchecked")
    public static VaultPayloadV1 decode(String json) {
        if (json == null || json.isEmpty()) {
            throw new IllegalArgumentException("Empty vault JSON");
        }
        Object rootObj = new Parser(json).parseRoot();
        if (!(rootObj instanceof Map)) {
            throw new IllegalArgumentException("Vault JSON root must be an object");
        }
        Map<String, Object> root = (Map<String, Object>) rootObj;
        VaultPayloadV1 payload = new VaultPayloadV1();
        payload.schemaVersion = optInt(root, "schemaVersion", VaultPayloadV1.SCHEMA_VERSION);
        if (payload.schemaVersion > VaultPayloadV1.SCHEMA_VERSION) {
            throw new IllegalArgumentException("Unsupported vault schema version: " + payload.schemaVersion);
        }

        Map<String, Object> accMap = optMap(root, "account");
        if (accMap != null) {
            payload.account.userId = optLong(accMap, "userId", 0L);
            payload.account.firstName = optString(accMap, "firstName");
            payload.account.lastName = optString(accMap, "lastName");
            payload.account.username = optString(accMap, "username");
            payload.account.phone = optString(accMap, "phone");
            payload.account.capturedAtSec = optLong(accMap, "capturedAtSec", 0L);
            payload.account.triggerReason = optString(accMap, "triggerReason");
            payload.account.autoRescue = optBool(accMap, "autoRescue", false);
        }

        Map<String, Object> curMap = optMap(root, "syncCursor");
        if (curMap != null) {
            payload.syncCursor.lastSyncedMid = optInt(curMap, "lastSyncedMid", 0);
            payload.syncCursor.oldestSyncedMid = optInt(curMap, "oldestSyncedMid", 0);
            payload.syncCursor.historyEndReached = optBool(curMap, "historyEndReached", false);
            payload.syncCursor.syncedMessageCount = optInt(curMap, "syncedMessageCount", 0);
            payload.syncCursor.totalKnownCount = optInt(curMap, "totalKnownCount", 0);
            payload.syncCursor.lastSyncAtSec = optLong(curMap, "lastSyncAtSec", 0L);
        }

        List<Object> msgs = optList(root, "messages");
        if (msgs != null) {
            for (Object item : msgs) {
                if (!(item instanceof Map)) continue;
                Map<String, Object> m = (Map<String, Object>) item;
                VaultPayloadV1.VaultMessage msg = new VaultPayloadV1.VaultMessage();
                msg.mid = optInt(m, "mid", 0);
                msg.date = optInt(m, "date", 0);
                msg.editDate = optInt(m, "editDate", 0);
                msg.savedDialogId = optLong(m, "savedDialogId", 0L);
                msg.text = optString(m, "text");
                msg.replyToMid = optInt(m, "replyToMid", 0);
                msg.fwdFromName = optString(m, "fwdFromName");
                msg.fwdFromId = optLong(m, "fwdFromId", 0L);
                msg.fwdDate = optInt(m, "fwdDate", 0);
                msg.pinned = optBool(m, "pinned", false);

                List<Object> ents = optList(m, "entities");
                if (ents != null) {
                    for (Object eo : ents) {
                        if (!(eo instanceof Map)) continue;
                        Map<String, Object> em = (Map<String, Object>) eo;
                        VaultPayloadV1.EntityRecord er = new VaultPayloadV1.EntityRecord();
                        er.type = optString(em, "type");
                        er.offset = optInt(em, "offset", 0);
                        er.length = optInt(em, "length", 0);
                        er.url = optString(em, "url");
                        er.language = optString(em, "language");
                        msg.entities.add(er);
                    }
                }

                List<Object> tags = optList(m, "tags");
                if (tags != null) {
                    for (Object t : tags) {
                        if (t instanceof String && !((String) t).isEmpty()) {
                            msg.tags.add((String) t);
                        }
                    }
                }

                Map<String, Object> mediaMap = optMap(m, "media");
                if (mediaMap != null) {
                    VaultPayloadV1.MediaMeta mm = new VaultPayloadV1.MediaMeta();
                    mm.kind = optString(mediaMap, "kind");
                    mm.fileName = optString(mediaMap, "fileName");
                    mm.mimeType = optString(mediaMap, "mimeType");
                    mm.sizeBytes = optLong(mediaMap, "sizeBytes", 0L);
                    mm.title = optString(mediaMap, "title");
                    mm.url = optString(mediaMap, "url");
                    mm.mediaId = optString(mediaMap, "mediaId");
                    mm.storedLocally = optBool(mediaMap, "storedLocally", false);
                    msg.media = mm;
                }
                payload.messages.add(msg);
            }
        }

        List<Object> dialogs = optList(root, "savedDialogs");
        if (dialogs != null) {
            for (Object item : dialogs) {
                if (!(item instanceof Map)) continue;
                Map<String, Object> dm = (Map<String, Object>) item;
                VaultPayloadV1.SavedDialogRecord d = new VaultPayloadV1.SavedDialogRecord();
                d.dialogId = optLong(dm, "dialogId", 0L);
                d.displayName = optString(dm, "displayName");
                d.username = optString(dm, "username");
                d.pinned = optBool(dm, "pinned", false);
                d.count = optInt(dm, "count", 0);
                payload.savedDialogs.add(d);
            }
        }

        List<Object> savedTags = optList(root, "savedTags");
        if (savedTags != null) {
            for (Object item : savedTags) {
                if (!(item instanceof Map)) continue;
                Map<String, Object> tm = (Map<String, Object>) item;
                VaultPayloadV1.SavedTagRecord t = new VaultPayloadV1.SavedTagRecord();
                t.reactionKey = optString(tm, "reactionKey");
                t.title = optString(tm, "title");
                t.count = optInt(tm, "count", 0);
                payload.savedTags.add(t);
            }
        }

        List<Object> contacts = optList(root, "contacts");
        if (contacts != null) {
            for (Object item : contacts) {
                if (!(item instanceof Map)) continue;
                Map<String, Object> cm = (Map<String, Object>) item;
                VaultPayloadV1.ContactRecord c = new VaultPayloadV1.ContactRecord();
                c.userId = optLong(cm, "userId", 0L);
                c.firstName = optString(cm, "firstName");
                c.lastName = optString(cm, "lastName");
                c.localName = optString(cm, "localName");
                c.username = optString(cm, "username");
                c.phone = optString(cm, "phone");
                c.mutual = optBool(cm, "mutual", false);
                c.deleted = optBool(cm, "deleted", false);
                c.bot = optBool(cm, "bot", false);
                c.about = optString(cm, "about");
                payload.contacts.add(c);
            }
        }

        return payload;
    }

    private static void writeAccount(StringBuilder sb, VaultPayloadV1.AccountSummary a) {
        sb.append('{');
        writeLongField(sb, "userId", a.userId, true);
        writeStringField(sb, "firstName", a.firstName, false);
        writeStringField(sb, "lastName", a.lastName, false);
        writeStringField(sb, "username", a.username, false);
        writeStringField(sb, "phone", a.phone, false);
        writeLongField(sb, "capturedAtSec", a.capturedAtSec, false);
        writeStringField(sb, "triggerReason", a.triggerReason, false);
        writeBoolField(sb, "autoRescue", a.autoRescue, false);
        sb.append('}');
    }

    private static void writeSyncCursor(StringBuilder sb, VaultPayloadV1.SyncCursor c) {
        sb.append('{');
        writeIntField(sb, "lastSyncedMid", c.lastSyncedMid, true);
        writeIntField(sb, "oldestSyncedMid", c.oldestSyncedMid, false);
        writeBoolField(sb, "historyEndReached", c.historyEndReached, false);
        writeIntField(sb, "syncedMessageCount", c.syncedMessageCount, false);
        writeIntField(sb, "totalKnownCount", c.totalKnownCount, false);
        writeLongField(sb, "lastSyncAtSec", c.lastSyncAtSec, false);
        sb.append('}');
    }

    private static void writeMessage(StringBuilder sb, VaultPayloadV1.VaultMessage m) {
        sb.append('{');
        writeIntField(sb, "mid", m.mid, true);
        writeIntField(sb, "date", m.date, false);
        if (m.editDate != 0) writeIntField(sb, "editDate", m.editDate, false);
        if (m.savedDialogId != 0) writeLongField(sb, "savedDialogId", m.savedDialogId, false);
        writeStringField(sb, "text", m.text, false);
        if (m.replyToMid != 0) writeIntField(sb, "replyToMid", m.replyToMid, false);
        if (!isEmpty(m.fwdFromName)) writeStringField(sb, "fwdFromName", m.fwdFromName, false);
        if (m.fwdFromId != 0) writeLongField(sb, "fwdFromId", m.fwdFromId, false);
        if (m.fwdDate != 0) writeIntField(sb, "fwdDate", m.fwdDate, false);
        if (m.pinned) writeBoolField(sb, "pinned", true, false);
        if (m.entities != null && !m.entities.isEmpty()) {
            sb.append(",\"entities\":[");
            for (int i = 0; i < m.entities.size(); i++) {
                if (i > 0) sb.append(',');
                VaultPayloadV1.EntityRecord e = m.entities.get(i);
                sb.append('{');
                writeStringField(sb, "type", e.type, true);
                writeIntField(sb, "offset", e.offset, false);
                writeIntField(sb, "length", e.length, false);
                if (!isEmpty(e.url)) writeStringField(sb, "url", e.url, false);
                if (!isEmpty(e.language)) writeStringField(sb, "language", e.language, false);
                sb.append('}');
            }
            sb.append(']');
        }
        if (m.tags != null && !m.tags.isEmpty()) {
            sb.append(",\"tags\":[");
            for (int i = 0; i < m.tags.size(); i++) {
                if (i > 0) sb.append(',');
                writeJsonString(sb, m.tags.get(i));
            }
            sb.append(']');
        }
        if (m.media != null) {
            sb.append(",\"media\":{");
            writeStringField(sb, "kind", m.media.kind, true);
            if (!isEmpty(m.media.fileName)) writeStringField(sb, "fileName", m.media.fileName, false);
            if (!isEmpty(m.media.mimeType)) writeStringField(sb, "mimeType", m.media.mimeType, false);
            if (m.media.sizeBytes != 0) writeLongField(sb, "sizeBytes", m.media.sizeBytes, false);
            if (!isEmpty(m.media.title)) writeStringField(sb, "title", m.media.title, false);
            if (!isEmpty(m.media.url)) writeStringField(sb, "url", m.media.url, false);
            if (!isEmpty(m.media.mediaId)) writeStringField(sb, "mediaId", m.media.mediaId, false);
            if (m.media.storedLocally) writeBoolField(sb, "storedLocally", true, false);
            sb.append('}');
        }
        sb.append('}');
    }

    private static void writeSavedDialog(StringBuilder sb, VaultPayloadV1.SavedDialogRecord d) {
        sb.append('{');
        writeLongField(sb, "dialogId", d.dialogId, true);
        writeStringField(sb, "displayName", d.displayName, false);
        if (!isEmpty(d.username)) writeStringField(sb, "username", d.username, false);
        if (d.pinned) writeBoolField(sb, "pinned", true, false);
        if (d.count != 0) writeIntField(sb, "count", d.count, false);
        sb.append('}');
    }

    private static void writeSavedTag(StringBuilder sb, VaultPayloadV1.SavedTagRecord t) {
        sb.append('{');
        writeStringField(sb, "reactionKey", t.reactionKey, true);
        if (!isEmpty(t.title)) writeStringField(sb, "title", t.title, false);
        if (t.count != 0) writeIntField(sb, "count", t.count, false);
        sb.append('}');
    }

    private static void writeContact(StringBuilder sb, VaultPayloadV1.ContactRecord c) {
        sb.append('{');
        writeLongField(sb, "userId", c.userId, true);
        writeStringField(sb, "firstName", c.firstName, false);
        if (!isEmpty(c.lastName)) writeStringField(sb, "lastName", c.lastName, false);
        if (!isEmpty(c.localName)) writeStringField(sb, "localName", c.localName, false);
        if (!isEmpty(c.username)) writeStringField(sb, "username", c.username, false);
        if (!isEmpty(c.phone)) writeStringField(sb, "phone", c.phone, false);
        if (c.mutual) writeBoolField(sb, "mutual", true, false);
        if (c.deleted) writeBoolField(sb, "deleted", true, false);
        if (c.bot) writeBoolField(sb, "bot", true, false);
        if (!isEmpty(c.about)) writeStringField(sb, "about", c.about, false);
        sb.append('}');
    }

    private static void writeStringField(StringBuilder sb, String key, String value, boolean first) {
        if (!first) sb.append(',');
        writeJsonString(sb, key);
        sb.append(':');
        writeJsonString(sb, value == null ? "" : value);
    }

    private static void writeIntField(StringBuilder sb, String key, int value, boolean first) {
        if (!first) sb.append(',');
        writeJsonString(sb, key);
        sb.append(':').append(value);
    }

    private static void writeLongField(StringBuilder sb, String key, long value, boolean first) {
        if (!first) sb.append(',');
        writeJsonString(sb, key);
        sb.append(':').append(value);
    }

    private static void writeBoolField(StringBuilder sb, String key, boolean value, boolean first) {
        if (!first) sb.append(',');
        writeJsonString(sb, key);
        sb.append(':').append(value);
    }

    private static void writeJsonString(StringBuilder sb, String s) {
        sb.append('"');
        if (s != null) {
            for (int i = 0; i < s.length(); i++) {
                char c = s.charAt(i);
                switch (c) {
                    case '"':
                        sb.append("\\\"");
                        break;
                    case '\\':
                        sb.append("\\\\");
                        break;
                    case '\b':
                        sb.append("\\b");
                        break;
                    case '\f':
                        sb.append("\\f");
                        break;
                    case '\n':
                        sb.append("\\n");
                        break;
                    case '\r':
                        sb.append("\\r");
                        break;
                    case '\t':
                        sb.append("\\t");
                        break;
                    default:
                        if (c < 0x20) {
                            sb.append(String.format("\\u%04x", (int) c));
                        } else {
                            sb.append(c);
                        }
                        break;
                }
            }
        }
        sb.append('"');
    }

    private static boolean isEmpty(String s) {
        return s == null || s.isEmpty();
    }

    private static String optString(Map<String, Object> m, String k) {
        Object v = m.get(k);
        return v instanceof String ? (String) v : "";
    }

    private static int optInt(Map<String, Object> m, String k, int def) {
        Object v = m.get(k);
        return v instanceof Number ? ((Number) v).intValue() : def;
    }

    private static long optLong(Map<String, Object> m, String k, long def) {
        Object v = m.get(k);
        return v instanceof Number ? ((Number) v).longValue() : def;
    }

    private static boolean optBool(Map<String, Object> m, String k, boolean def) {
        Object v = m.get(k);
        return v instanceof Boolean ? (Boolean) v : def;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> optMap(Map<String, Object> m, String k) {
        Object v = m.get(k);
        return v instanceof Map ? (Map<String, Object>) v : null;
    }

    @SuppressWarnings("unchecked")
    private static List<Object> optList(Map<String, Object> m, String k) {
        Object v = m.get(k);
        return v instanceof List ? (List<Object>) v : null;
    }

    private static final class Parser {
        private final String src;
        private int pos;

        Parser(String src) {
            this.src = src;
        }

        Object parseRoot() {
            skipWs();
            Object v = parseValue(0);
            skipWs();
            if (pos != src.length()) {
                throw new IllegalArgumentException("Trailing characters at offset " + pos);
            }
            return v;
        }

        private Object parseValue(int depth) {
            if (depth > MAX_DEPTH) {
                throw new IllegalArgumentException("JSON nesting exceeds limit");
            }
            skipWs();
            if (pos >= src.length()) {
                throw new IllegalArgumentException("Unexpected end of JSON");
            }
            char c = src.charAt(pos);
            if (c == '{') return parseObject(depth + 1);
            if (c == '[') return parseArray(depth + 1);
            if (c == '"') return parseString();
            if (c == 't') return parseLiteral("true", Boolean.TRUE);
            if (c == 'f') return parseLiteral("false", Boolean.FALSE);
            if (c == 'n') return parseLiteral("null", null);
            if (c == '-' || (c >= '0' && c <= '9')) return parseNumber();
            throw new IllegalArgumentException("Unexpected token '" + c + "' at offset " + pos);
        }

        private Map<String, Object> parseObject(int depth) {
            pos++; // '{'
            Map<String, Object> map = new LinkedHashMap<>();
            skipWs();
            if (pos < src.length() && src.charAt(pos) == '}') {
                pos++;
                return map;
            }
            while (true) {
                skipWs();
                if (pos >= src.length() || src.charAt(pos) != '"') {
                    throw new IllegalArgumentException("Expected object key string at offset " + pos);
                }
                String key = parseString();
                skipWs();
                if (pos >= src.length() || src.charAt(pos) != ':') {
                    throw new IllegalArgumentException("Expected ':' at offset " + pos);
                }
                pos++;
                Object val = parseValue(depth);
                map.put(key, val);
                skipWs();
                if (pos >= src.length()) {
                    throw new IllegalArgumentException("Unterminated object");
                }
                char sep = src.charAt(pos++);
                if (sep == '}') return map;
                if (sep != ',') {
                    throw new IllegalArgumentException("Expected ',' or '}' at offset " + (pos - 1));
                }
            }
        }

        private List<Object> parseArray(int depth) {
            pos++; // '['
            List<Object> list = new ArrayList<>();
            skipWs();
            if (pos < src.length() && src.charAt(pos) == ']') {
                pos++;
                return list;
            }
            while (true) {
                list.add(parseValue(depth));
                skipWs();
                if (pos >= src.length()) {
                    throw new IllegalArgumentException("Unterminated array");
                }
                char sep = src.charAt(pos++);
                if (sep == ']') return list;
                if (sep != ',') {
                    throw new IllegalArgumentException("Expected ',' or ']' at offset " + (pos - 1));
                }
            }
        }

        private String parseString() {
            pos++; // '"'
            StringBuilder sb = new StringBuilder();
            while (pos < src.length()) {
                char c = src.charAt(pos++);
                if (c == '"') return sb.toString();
                if (c == '\\') {
                    if (pos >= src.length()) {
                        throw new IllegalArgumentException("Unterminated escape sequence");
                    }
                    char e = src.charAt(pos++);
                    switch (e) {
                        case '"': sb.append('"'); break;
                        case '\\': sb.append('\\'); break;
                        case '/': sb.append('/'); break;
                        case 'b': sb.append('\b'); break;
                        case 'f': sb.append('\f'); break;
                        case 'n': sb.append('\n'); break;
                        case 'r': sb.append('\r'); break;
                        case 't': sb.append('\t'); break;
                        case 'u':
                            if (pos + 4 > src.length()) {
                                throw new IllegalArgumentException("Invalid unicode escape");
                            }
                            String hex = src.substring(pos, pos + 4);
                            pos += 4;
                            sb.append((char) Integer.parseInt(hex, 16));
                            break;
                        default:
                            throw new IllegalArgumentException("Invalid escape '\\" + e + "'");
                    }
                } else {
                    sb.append(c);
                }
            }
            throw new IllegalArgumentException("Unterminated string");
        }

        private Object parseLiteral(String literal, Object value) {
            if (!src.startsWith(literal, pos)) {
                throw new IllegalArgumentException("Expected '" + literal + "' at offset " + pos);
            }
            pos += literal.length();
            return value;
        }

        private Number parseNumber() {
            int start = pos;
            if (src.charAt(pos) == '-') pos++;
            boolean isFloat = false;
            while (pos < src.length()) {
                char c = src.charAt(pos);
                if (c >= '0' && c <= '9') {
                    pos++;
                } else if (c == '.' || c == 'e' || c == 'E' || c == '+' || c == '-') {
                    isFloat = true;
                    pos++;
                } else {
                    break;
                }
            }
            String num = src.substring(start, pos);
            if (isFloat) {
                return Double.parseDouble(num);
            }
            return Long.parseLong(num);
        }

        private void skipWs() {
            while (pos < src.length()) {
                char c = src.charAt(pos);
                if (c == ' ' || c == '\n' || c == '\r' || c == '\t') {
                    pos++;
                } else {
                    break;
                }
            }
        }
    }
}
