package top.nkbe.niagram.helpers;

import android.text.TextUtils;

import androidx.annotation.Nullable;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.telegram.SQLite.SQLiteCursor;
import org.telegram.SQLite.SQLiteDatabase;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.R;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.NativeByteBuffer;
import org.telegram.tgnet.TLRPC;
import org.telegram.tlgen.*;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TimeZone;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

public class ProfileDateHelper {
    private static final String JSON_FILE = "id_date.json";

    public static final long TELEGRAM_LAUNCH_SEC = 1376438400L; // 2013-08-14T00:00:00Z
    private static final double DEFAULT_IDS_PER_SECOND = 24.0;
    private static final long DEFAULT_FRONT_SPAN = 500_000_000L;
    private static final double DEFAULT_MAX_RATE_FACTOR = 2.0;
    private static final long MIN_EXTRAPOLATED_BAND_SEC = 30L * 86400L;
    private static final int LOCAL_MESSAGE_SCAN_LIMIT = 10;
    private static final TimeZone UTC = TimeZone.getTimeZone("UTC");

    private static final Set<Long> RESERVED_USER_IDS = Set.of(
            333000L,
            42777L,
            489000L,
            489001L,
            708513L,
            777000L,
            2666000L,
            4244000L,
            136817688L,
            1087968824L,
            1271266957L
    );

    private static final Object MODEL_LOCK = new Object();
    private static volatile Model cachedModel;

    public record Anchor(long id, long date, long low, long high) {
    }

    public record Model(
            long launch,
            long dataEnd,
            double idsPerSecond,
            long frontSpan,
            double maxRateFactor,
            List<Anchor> anchors
    ) {
    }

    public enum Source {
        SIGNUP_EVENT,
        TELEGRAM,
        ESTIMATE
    }

    public enum Bound {
        EXACT_DAY,
        EXACT_MONTH,
        RANGE,
        NOT_LATER_THAN
    }

    public record Estimate(
            Source source,
            Bound bound,
            long pointSec,
            long lowSec,
            long highSec,
            boolean narrowed
    ) {
    }

    public record InMemoryEvidence(
            @Nullable String registrationMonth,
            long earliestObservedSec
    ) {
    }

    public record ChatEvidence(
            long contactSignUpSec,
            long earliestMessageSec
    ) {
    }

    public interface DateFormatter {
        String formatDay(long epochSec);

        String formatYearMonth(long monthDisplaySec);

        String formatExact(String date);

        String formatApprox(String month);

        String formatRange(String fromMonth, String toMonth);

        String formatNotLaterThan(String month);
    }

    public static String formatNumericYearMonth(long epochSec) {
        Calendar cal = Calendar.getInstance(UTC);
        cal.setTimeInMillis(epochSec * 1000L);
        return String.format(Locale.US, "%02d/%02d",
                Math.floorMod(cal.get(Calendar.YEAR), 100),
                cal.get(Calendar.MONTH) + 1);
    }

    public static String formatNumericYearMonthDay(long epochSec) {
        Calendar cal = Calendar.getInstance(UTC);
        cal.setTimeInMillis(epochSec * 1000L);
        return String.format(Locale.US, "%02d/%02d/%02d",
                Math.floorMod(cal.get(Calendar.YEAR), 100),
                cal.get(Calendar.MONTH) + 1,
                cal.get(Calendar.DAY_OF_MONTH));
    }

    private static final DateFormatter ANDROID_FORMATTER = new DateFormatter() {
        @Override
        public String formatDay(long epochSec) {
            return formatNumericYearMonthDay(epochSec);
        }

        @Override
        public String formatYearMonth(long monthDisplaySec) {
            return formatNumericYearMonth(monthDisplaySec);
        }

        @Override
        public String formatExact(String date) {
            return LocaleController.formatString(R.string.RegistrationDateExact, date);
        }

        @Override
        public String formatApprox(String month) {
            return LocaleController.formatString(R.string.RegistrationDateApproximately, month);
        }

        @Override
        public String formatRange(String fromMonth, String toMonth) {
            return LocaleController.formatString(R.string.RegistrationDateRange, fromMonth, toMonth);
        }

        @Override
        public String formatNotLaterThan(String month) {
            return LocaleController.formatString(R.string.RegistrationDateNotLaterThan, month);
        }
    };

    public static boolean isReservedUserId(long userId) {
        return userId <= 0 || RESERVED_USER_IDS.contains(userId);
    }

    public static long minValidTimestamp(long a, long b) {
        long min = 0L;
        if (a >= TELEGRAM_LAUNCH_SEC) {
            min = a;
        }
        if (b >= TELEGRAM_LAUNCH_SEC && (min == 0L || b < min)) {
            min = b;
        }
        return min;
    }

    public static Model parseModel(String json) {
        if (json == null || json.trim().isEmpty()) {
            return null;
        }
        JsonElement rootElement = JsonParser.parseString(json);
        if (!rootElement.isJsonObject()) {
            return null;
        }
        JsonObject object = rootElement.getAsJsonObject();
        JsonArray data = object.has("data") && object.get("data").isJsonArray()
                ? object.getAsJsonArray("data")
                : null;
        if (data == null || data.isEmpty()) {
            return null;
        }

        long launch = getLong(object, "launch", TELEGRAM_LAUNCH_SEC);
        if (launch < TELEGRAM_LAUNCH_SEC) {
            launch = TELEGRAM_LAUNCH_SEC;
        }
        double idsPerSecond = getDouble(object, "idsPerSecond", DEFAULT_IDS_PER_SECOND);
        if (idsPerSecond <= 0 || Double.isNaN(idsPerSecond) || Double.isInfinite(idsPerSecond)) {
            idsPerSecond = DEFAULT_IDS_PER_SECOND;
        }
        long frontSpan = getLong(object, "frontSpan", DEFAULT_FRONT_SPAN);
        if (frontSpan < 0) {
            frontSpan = 0;
        }
        double maxRateFactor = getDouble(object, "maxRateFactor", DEFAULT_MAX_RATE_FACTOR);
        if (maxRateFactor < 1.0 || Double.isNaN(maxRateFactor) || Double.isInfinite(maxRateFactor)) {
            maxRateFactor = DEFAULT_MAX_RATE_FACTOR;
        }

        List<Anchor> parsed = new ArrayList<>(data.size());
        for (int i = 0; i < data.size(); i++) {
            JsonElement elem = data.get(i);
            if (!elem.isJsonObject()) {
                continue;
            }
            JsonObject o = elem.getAsJsonObject();
            if (!o.has("id") || !o.has("date")) {
                continue;
            }
            long id = o.get("id").getAsLong();
            long date = o.get("date").getAsLong();
            long low = o.has("low") ? o.get("low").getAsLong() : date;
            long high = o.has("high") ? o.get("high").getAsLong() : date;
            parsed.add(new Anchor(id, date, low, high));
        }
        if (parsed.isEmpty()) {
            return null;
        }

        parsed.sort(Comparator.comparingLong(Anchor::id));

        // Deduplicate identical IDs (keeping later entry) and enforce monotonic invariants defensively.
        List<Anchor> anchors = new ArrayList<>(parsed.size());
        for (Anchor raw : parsed) {
            long date = Math.max(launch, raw.date());
            long low = Math.max(launch, Math.min(date, raw.low()));
            long high = Math.max(date, raw.high());

            if (!anchors.isEmpty() && anchors.get(anchors.size() - 1).id() == raw.id()) {
                anchors.remove(anchors.size() - 1);
            }
            if (!anchors.isEmpty()) {
                Anchor prev = anchors.get(anchors.size() - 1);
                low = Math.max(prev.low(), low);
                date = Math.max(prev.date(), Math.max(low, date));
                high = Math.max(prev.high(), Math.max(date, high));
            }
            anchors.add(new Anchor(raw.id(), date, low, high));
        }

        long lastDate = anchors.get(anchors.size() - 1).date();
        long dataEnd = Math.max(getLong(object, "dataEnd", lastDate), lastDate);
        return new Model(launch, dataEnd, idsPerSecond, frontSpan, maxRateFactor, List.copyOf(anchors));
    }

    private static long getLong(JsonObject obj, String key, long fallback) {
        if (obj.has(key) && obj.get(key).isJsonPrimitive()) {
            try {
                return obj.get(key).getAsLong();
            } catch (Exception ignored) {
            }
        }
        return fallback;
    }

    private static double getDouble(JsonObject obj, String key, double fallback) {
        if (obj.has(key) && obj.get(key).isJsonPrimitive()) {
            try {
                return obj.get(key).getAsDouble();
            } catch (Exception ignored) {
            }
        }
        return fallback;
    }

    @Nullable
    public static Model getModel() {
        Model m = cachedModel;
        if (m != null) {
            return m;
        }
        synchronized (MODEL_LOCK) {
            if (cachedModel != null) {
                return cachedModel;
            }
            try (InputStream in = ApplicationLoader.applicationContext.getAssets().open(JSON_FILE);
                 ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[10240];
                int c;
                while ((c = in.read(buffer)) != -1) {
                    bos.write(buffer, 0, c);
                }
                String json = bos.toString(StandardCharsets.UTF_8.name());
                cachedModel = parseModel(json);
            } catch (Exception e) {
                FileLog.e(e);
            }
            return cachedModel;
        }
    }

    @Nullable
    public static long[] parseRegistrationMonth(@Nullable String raw, long effectiveNowSec) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        int dotIdx = trimmed.indexOf('.');
        if (dotIdx <= 0 || dotIdx != trimmed.lastIndexOf('.') || dotIdx >= trimmed.length() - 1) {
            return null;
        }
        String monthStr = trimmed.substring(0, dotIdx);
        String yearStr = trimmed.substring(dotIdx + 1);
        if (monthStr.length() > 2 || yearStr.length() != 4) {
            return null;
        }
        int month = parseStrictAsciiInt(monthStr);
        int year = parseStrictAsciiInt(yearStr);
        if (month < 1 || month > 12 || year < 2013 || (year == 2013 && month < 8)) {
            return null;
        }
        long startSec = utcMonthStartSec(year, month);
        if (startSec > effectiveNowSec) {
            return null;
        }
        long nextStartSec = month == 12 ? utcMonthStartSec(year + 1, 1) : utcMonthStartSec(year, month + 1);
        long endSec = Math.min(nextStartSec - 1L, effectiveNowSec);
        if (endSec < startSec) {
            endSec = startSec;
        }
        return new long[]{startSec, endSec};
    }

    private static int parseStrictAsciiInt(String s) {
        if (s.isEmpty()) {
            return -1;
        }
        int val = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < '0' || c > '9') {
                return -1;
            }
            val = val * 10 + (c - '0');
        }
        return val;
    }

    private static long utcMonthStartSec(int year, int month) {
        Calendar cal = Calendar.getInstance(UTC, Locale.US);
        cal.clear();
        cal.set(year, month - 1, 1, 0, 0, 0);
        return cal.getTimeInMillis() / 1000L;
    }

    public static long monthDisplayEpochSec(long utcSec) {
        Calendar cal = Calendar.getInstance(UTC, Locale.US);
        cal.setTimeInMillis(utcSec * 1000L);
        int year = cal.get(Calendar.YEAR);
        int month = cal.get(Calendar.MONTH);
        Calendar mid = Calendar.getInstance(UTC, Locale.US);
        mid.clear();
        mid.set(year, month, 15, 12, 0, 0);
        return mid.getTimeInMillis() / 1000L;
    }

    public static boolean isSameUtcMonth(long secA, long secB) {
        Calendar calA = Calendar.getInstance(UTC, Locale.US);
        calA.setTimeInMillis(secA * 1000L);
        Calendar calB = Calendar.getInstance(UTC, Locale.US);
        calB.setTimeInMillis(secB * 1000L);
        return calA.get(Calendar.YEAR) == calB.get(Calendar.YEAR)
                && calA.get(Calendar.MONTH) == calB.get(Calendar.MONTH);
    }

    @Nullable
    public static Estimate resolve(
            long userId,
            @Nullable String registrationMonth,
            long contactSignUpSec,
            long earliestObservedSec,
            long nowSec
    ) {
        return resolve(getModel(), userId, registrationMonth, contactSignUpSec, earliestObservedSec, nowSec);
    }

    @Nullable
    public static Estimate resolve(
            @Nullable Model model,
            long userId,
            @Nullable String registrationMonth,
            long contactSignUpSec,
            long earliestObservedSec,
            long nowSec
    ) {
        if (isReservedUserId(userId)) {
            return null;
        }
        long launch = model != null ? model.launch() : TELEGRAM_LAUNCH_SEC;
        long dataEnd = model != null ? model.dataEnd() : 0L;
        long effectiveNow = Math.max(nowSec, dataEnd);
        boolean validSignup = contactSignUpSec >= launch && contactSignUpSec <= effectiveNow;

        long[] regRange = parseRegistrationMonth(registrationMonth, effectiveNow);
        if (regRange != null) {
            if (validSignup && contactSignUpSec >= regRange[0] - 86400L && contactSignUpSec <= regRange[1] + 86400L) {
                return new Estimate(Source.SIGNUP_EVENT, Bound.EXACT_DAY, contactSignUpSec, contactSignUpSec, contactSignUpSec, false);
            }
            long mid = regRange[0] + (regRange[1] - regRange[0]) / 2L;
            return new Estimate(Source.TELEGRAM, Bound.EXACT_MONTH, mid, regRange[0], regRange[1], false);
        }

        if (validSignup) {
            return new Estimate(Source.SIGNUP_EVENT, Bound.EXACT_DAY, contactSignUpSec, contactSignUpSec, contactSignUpSec, false);
        }

        boolean validObserved = earliestObservedSec >= launch && earliestObservedSec <= effectiveNow;
        if (model == null || model.anchors().size() < 2) {
            if (validObserved) {
                return new Estimate(Source.ESTIMATE, Bound.NOT_LATER_THAN, earliestObservedSec, launch, earliestObservedSec, true);
            }
            return null;
        }

        List<Anchor> anchors = model.anchors();
        int n = anchors.size();
        Anchor first = anchors.get(0);
        Anchor last = anchors.get(n - 1);

        long point;
        long low;
        long high;

        if (userId <= first.id()) {
            high = Math.min(first.high(), effectiveNow);
            point = Math.min(first.date(), high);
            low = Math.max(launch, Math.min(first.low(), point));
        } else if (userId >= last.id()) {
            double offset = (double) (userId - last.id());
            long lastBand = Math.max(MIN_EXTRAPOLATED_BAND_SEC, last.high() - last.low());
            long upper = Math.max(last.date(), effectiveNow);
            point = clampDoubleToLong(last.date() + offset / model.idsPerSecond(), last.date(), upper);
            long lowCap = Math.min(point, Math.max(upper - lastBand, last.low()));
            low = clampDoubleToLong(
                    last.low() + offset / (model.idsPerSecond() * model.maxRateFactor()),
                    last.low(),
                    Math.max(last.low(), lowCap)
            );
            low = Math.max(launch, low);
            high = upper;
        } else {
            int idx = findUpperAnchorIndex(anchors, userId);
            Anchor a = anchors.get(idx - 1);
            Anchor b = anchors.get(idx);
            double t = (double) (userId - a.id()) / (double) (b.id() - a.id());
            point = lerp(a.date(), b.date(), t);
            low = lerp(a.low(), b.low(), t);
            high = lerp(a.high(), b.high(), t);

            long dist = last.id() - userId;
            if (model.frontSpan() > 0 && dist < model.frontSpan() && effectiveNow > dataEnd) {
                double w = 1.0 - (double) dist / (double) model.frontSpan();
                high += Math.round((effectiveNow - dataEnd) * w);
            }
            high = Math.min(high, effectiveNow);
            point = Math.min(point, high);
            low = Math.max(launch, Math.min(low, point));
        }

        Bound bound = Bound.RANGE;
        boolean narrowed = false;
        if (validObserved && earliestObservedSec < high) {
            if (earliestObservedSec >= low) {
                high = earliestObservedSec;
                point = Math.min(point, high);
                narrowed = true;
            } else {
                long width = Math.max(0L, high - low);
                high = earliestObservedSec;
                point = earliestObservedSec;
                low = Math.max(launch, earliestObservedSec - width);
                bound = Bound.NOT_LATER_THAN;
                narrowed = true;
            }
        }

        return new Estimate(Source.ESTIMATE, bound, point, low, high, narrowed);
    }

    private static int findUpperAnchorIndex(List<Anchor> anchors, long userId) {
        int lo = 1;
        int hi = anchors.size() - 1;
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (anchors.get(mid).id() < userId) {
                lo = mid + 1;
            } else {
                hi = mid;
            }
        }
        return lo;
    }

    private static long lerp(long a, long b, double t) {
        return Math.round(a + t * (b - a));
    }

    private static long clampDoubleToLong(double value, long lower, long upper) {
        if (Double.isNaN(value) || value <= lower) {
            return lower;
        }
        if (value >= upper) {
            return upper;
        }
        return Math.round(value);
    }

    @Nullable
    public static String formatEstimate(@Nullable Estimate estimate) {
        return formatEstimate(estimate, ANDROID_FORMATTER);
    }

    @Nullable
    public static String formatEstimate(@Nullable Estimate estimate, DateFormatter formatter) {
        if (estimate == null || formatter == null) {
            return null;
        }
        return switch (estimate.bound()) {
            case EXACT_DAY -> formatter.formatExact(formatter.formatDay(estimate.pointSec()));
            case EXACT_MONTH -> formatter.formatExact(formatter.formatYearMonth(monthDisplayEpochSec(estimate.pointSec())));
            case NOT_LATER_THAN -> formatter.formatNotLaterThan(formatter.formatYearMonth(monthDisplayEpochSec(estimate.highSec())));
            case RANGE -> {
                if (isSameUtcMonth(estimate.lowSec(), estimate.highSec())) {
                    yield formatter.formatApprox(formatter.formatYearMonth(monthDisplayEpochSec(estimate.pointSec())));
                }
                yield formatter.formatRange(
                        formatter.formatYearMonth(monthDisplayEpochSec(estimate.lowSec())),
                        formatter.formatYearMonth(monthDisplayEpochSec(estimate.highSec()))
                );
            }
        };
    }

    @Nullable
    public static String getUserTime(@Nullable Long userId) {
        if (userId == null || isReservedUserId(userId)) {
            return null;
        }
        Model model = getModel();
        if (model == null) {
            return LocaleController.getString(R.string.NumberUnknown);
        }
        long nowSec = System.currentTimeMillis() / 1000L;
        Estimate estimate = resolve(model, userId, null, 0L, 0L, nowSec);
        return formatEstimate(estimate);
    }

    public static InMemoryEvidence collectInMemoryEvidence(
            int currentAccount,
            long userId,
            @Nullable TLGen_UserFull userInfo,
            int fromChatJoined
    ) {
        String regMonth = null;
        if (userInfo != null && userInfo.settings != null && !TextUtils.isEmpty(userInfo.settings.registration_month)) {
            regMonth = userInfo.settings.registration_month;
        } else {
            TLGen_PeerSettings peerSettings = MessagesController.getInstance(currentAccount).getPeerSettings(userId);
            if (peerSettings != null && !TextUtils.isEmpty(peerSettings.registration_month)) {
                regMonth = peerSettings.registration_month;
            }
        }

        long earliest = 0L;
        long personalPhotoId = 0L;
        if (userInfo != null) {
            if (userInfo.personal_photo != null) {
                personalPhotoId = userInfo.personal_photo.id;
            }
            if (userInfo.profile_photo != null && userInfo.profile_photo.date > 0) {
                earliest = minValidTimestamp(earliest, userInfo.profile_photo.date);
            }
            if (userInfo.fallback_photo != null && userInfo.fallback_photo.date > 0) {
                earliest = minValidTimestamp(earliest, userInfo.fallback_photo.date);
            }
        }

        MessagesController.DialogPhotos dialogPhotos = MessagesController.getInstance(currentAccount).getDialogPhotos(userId);
        if (dialogPhotos != null && !dialogPhotos.photos.isEmpty()) {
            for (int i = 0; i < dialogPhotos.photos.size(); i++) {
                TLRPC.Photo photo = dialogPhotos.photos.get(i);
                if (photo == null || photo.date <= 0) {
                    continue;
                }
                if (personalPhotoId != 0L && photo.id == personalPhotoId) {
                    continue;
                }
                earliest = minValidTimestamp(earliest, photo.date);
            }
        }

        if (fromChatJoined > 0) {
            earliest = minValidTimestamp(earliest, fromChatJoined);
        }

        return new InMemoryEvidence(regMonth, earliest);
    }

    public static void loadLocalChatEvidenceAsync(
            int currentAccount,
            long userId,
            Utilities.Callback<ChatEvidence> callback
    ) {
        if (callback == null) {
            return;
        }
        if (isReservedUserId(userId)) {
            AndroidUtilities.runOnUIThread(() -> callback.run(new ChatEvidence(0L, 0L)));
            return;
        }
        final MessagesStorage storage = MessagesStorage.getInstance(currentAccount);
        final boolean isSelf = userId == UserConfig.getInstance(currentAccount).getClientUserId();
        storage.getStorageQueue().postRunnable(() -> {
            long contactSignUp = 0L;
            long earliestMessage = 0L;
            try {
                SQLiteDatabase database = storage.getDatabase();
                if (database != null) {
                    ChatEvidence primary = scanLocalDialog(database, userId, LOCAL_MESSAGE_SCAN_LIMIT, !isSelf);
                    contactSignUp = primary.contactSignUpSec();
                    earliestMessage = primary.earliestMessageSec();
                    if (isSelf) {
                        ChatEvidence service = scanLocalDialog(database, 777000L, 5, false);
                        earliestMessage = minValidTimestamp(earliestMessage, service.earliestMessageSec());
                    }
                }
            } catch (Exception e) {
                FileLog.e(e);
            }
            final long finalSignUp = contactSignUp;
            final long finalEarliest = earliestMessage;
            AndroidUtilities.runOnUIThread(() -> callback.run(new ChatEvidence(finalSignUp, finalEarliest)));
        });
    }

    private static ChatEvidence scanLocalDialog(
            SQLiteDatabase database,
            long dialogId,
            int limit,
            boolean checkSignUp
    ) {
        long contactSignUp = 0L;
        long earliestMessage = 0L;
        SQLiteCursor cursor = null;
        try {
            cursor = database.queryFinalized(String.format(
                    Locale.US,
                    "SELECT date, data FROM messages_v2 WHERE uid = %d ORDER BY date ASC LIMIT %d",
                    dialogId,
                    limit
            ));
            while (cursor.next()) {
                int rowDate = cursor.intValue(0);
                NativeByteBuffer data = cursor.byteBufferValue(1);
                if (data == null) {
                    continue;
                }
                try {
                    TLRPC.Message message = TLRPC.Message.TLdeserialize(data, data.readInt32(false), false);
                    if (message == null
                            || message instanceof TLRPC.TL_messageEmpty
                            || (message.fwd_from != null && message.fwd_from.imported)) {
                        continue;
                    }
                    long msgDate = message.date > 0 ? message.date : rowDate;
                    if (msgDate < TELEGRAM_LAUNCH_SEC) {
                        continue;
                    }
                    earliestMessage = minValidTimestamp(earliestMessage, msgDate);
                    if (checkSignUp
                            && message instanceof TLRPC.TL_messageService
                            && message.action instanceof TLGen_MessageAction_messageActionContactSignUp) {
                        contactSignUp = minValidTimestamp(contactSignUp, msgDate);
                    }
                } finally {
                    data.reuse();
                }
            }
        } catch (Exception e) {
            FileLog.e(e);
        } finally {
            if (cursor != null) {
                cursor.dispose();
            }
        }
        return new ChatEvidence(contactSignUp, earliestMessage);
    }

    private static final int MAX_CHAT_CREATION_CACHE_SIZE = 256;
    private static final ConcurrentHashMap<String, ChatCreationDate> CHAT_CREATION_CACHE = new ConcurrentHashMap<>();

    public enum ChatCreationKind {
        CREATED,
        MIGRATED,
        EARLIEST_VISIBLE
    }

    public record ChatCreationDate(
            ChatCreationKind kind,
            long dateSec
    ) {
    }

    public interface ChatCreationFormatter {
        String formatDay(long epochSec);

        String formatCreated(String date);

        String formatMigrated(String date);

        String formatEarliestVisible(String date);
    }

    private static final ChatCreationFormatter ANDROID_CHAT_CREATION_FORMATTER = new ChatCreationFormatter() {
        @Override
        public String formatDay(long epochSec) {
            return formatNumericYearMonthDay(epochSec);
        }

        @Override
        public String formatCreated(String date) {
            return LocaleController.formatString(R.string.ChatCreationDateExact, date);
        }

        @Override
        public String formatMigrated(String date) {
            return LocaleController.formatString(R.string.ChatCreationDateMigrated, date);
        }

        @Override
        public String formatEarliestVisible(String date) {
            return LocaleController.formatString(R.string.ChatCreationDateEarliestVisible, date);
        }
    };

    private static boolean isChannelChat(@Nullable TLGen_Chat chat) {
        return chat instanceof TLGen_Chat_channel
                || chat instanceof TLGen_Chat_channelForbidden
                || chat instanceof TLGen_Chat_community
                || chat instanceof TLGen_Chat_communityForbidden;
    }

    private static boolean isUnavailableChat(@Nullable TLGen_Chat chat) {
        return chat == null
                || chat instanceof TLGen_Chat_chatEmpty
                || chat instanceof TLGen_Chat_chatForbidden
                || chat instanceof TLGen_Chat_channelForbidden
                || chat instanceof TLGen_Chat_communityForbidden;
    }

    public static int extractChannelParticipantJoinDate(@Nullable TLRPC.ChannelParticipant participant) {
        if (participant == null
                || participant instanceof TLRPC.TL_channelParticipantCreator
                || participant instanceof TLRPC.TL_channelParticipantLeft
                || participant instanceof TLRPC.TL_channelParticipantBanned) {
            return 0;
        }
        return participant.date >= TELEGRAM_LAUNCH_SEC ? participant.date : 0;
    }

    public static int extractChatParticipantJoinDate(@Nullable TLRPC.ChatParticipant participant) {
        if (participant == null || participant instanceof TLRPC.TL_chatParticipantCreator) {
            return 0;
        }
        if (participant instanceof TLRPC.TL_chatChannelParticipant channelParticipant) {
            return extractChannelParticipantJoinDate(channelParticipant.channelParticipant);
        }
        return participant.date >= TELEGRAM_LAUNCH_SEC ? participant.date : 0;
    }

    public static int findMemberJoinDateInChatFull(@Nullable TLGen_ChatFull chatFull, long userId) {
        if (chatFull == null || chatFull.participants == null || chatFull.participants.participants == null || userId == 0) {
            return 0;
        }
        for (int i = 0; i < chatFull.participants.participants.size(); i++) {
            TLRPC.ChatParticipant cp = chatFull.participants.participants.get(i);
            if (cp != null && cp.user_id == userId) {
                return extractChatParticipantJoinDate(cp);
            }
        }
        return 0;
    }

    public static int resolveSelfChatJoinDate(@Nullable TLGen_Chat chat, @Nullable TLGen_ChatFull chatInfo, long selfUserId) {
        if (isUnavailableChat(chat) || chat.kicked || chat.deactivated) {
            return 0;
        }
        if (isChannelChat(chat)) {
            if (chat.left) {
                return 0;
            }
            return chat.date >= TELEGRAM_LAUNCH_SEC ? chat.date : 0;
        }
        return findMemberJoinDateInChatFull(chatInfo, selfUserId);
    }

    @Nullable
    public static String formatChatCreationDate(@Nullable ChatCreationDate creationDate) {
        return formatChatCreationDate(creationDate, ANDROID_CHAT_CREATION_FORMATTER);
    }

    @Nullable
    public static String formatChatCreationDate(@Nullable ChatCreationDate creationDate, @Nullable ChatCreationFormatter formatter) {
        if (creationDate == null || formatter == null || creationDate.dateSec() < TELEGRAM_LAUNCH_SEC) {
            return null;
        }
        String day = formatter.formatDay(creationDate.dateSec());
        return switch (creationDate.kind()) {
            case CREATED -> formatter.formatCreated(day);
            case MIGRATED -> formatter.formatMigrated(day);
            case EARLIEST_VISIBLE -> formatter.formatEarliestVisible(day);
        };
    }

    @Nullable
    public static ChatCreationDate resolveImmediateChatCreationDate(@Nullable TLGen_Chat chat) {
        if (isUnavailableChat(chat)) {
            return null;
        }
        if (!isChannelChat(chat)) {
            return chat.date >= TELEGRAM_LAUNCH_SEC ? new ChatCreationDate(ChatCreationKind.CREATED, chat.date) : null;
        }
        if (chat.left) {
            return chat.date >= TELEGRAM_LAUNCH_SEC ? new ChatCreationDate(ChatCreationKind.CREATED, chat.date) : null;
        }
        return null;
    }

    @Nullable
    public static ChatCreationDate resolveCreationFromFirstMessage(@Nullable List<TLRPC.Message> messages) {
        if (messages == null || messages.isEmpty()) {
            return null;
        }
        for (int i = 0; i < messages.size(); i++) {
            TLRPC.Message msg = messages.get(i);
            if (msg == null || msg.id != 1 || msg instanceof TLRPC.TL_messageEmpty || msg.date < TELEGRAM_LAUNCH_SEC) {
                continue;
            }
            if (msg instanceof TLRPC.TL_messageService) {
                if (msg.action instanceof TLGen_MessageAction_messageActionChannelCreate) {
                    return new ChatCreationDate(ChatCreationKind.CREATED, msg.date);
                }
                if (msg.action instanceof TLGen_MessageAction_messageActionChannelMigrateFrom) {
                    return new ChatCreationDate(ChatCreationKind.MIGRATED, msg.date);
                }
            }
            return new ChatCreationDate(ChatCreationKind.EARLIEST_VISIBLE, msg.date);
        }
        return null;
    }

    @Nullable
    public static ChatCreationDate resolveCreationFromEarliestHistory(@Nullable List<TLRPC.Message> messages) {
        if (messages == null || messages.isEmpty()) {
            return null;
        }
        TLRPC.Message earliest = null;
        for (int i = 0; i < messages.size(); i++) {
            TLRPC.Message msg = messages.get(i);
            if (msg == null || msg instanceof TLRPC.TL_messageEmpty || msg.date < TELEGRAM_LAUNCH_SEC) {
                continue;
            }
            if (earliest == null || msg.date < earliest.date) {
                earliest = msg;
            }
        }
        if (earliest == null) {
            return null;
        }
        if (earliest.id == 1 && earliest instanceof TLRPC.TL_messageService) {
            if (earliest.action instanceof TLGen_MessageAction_messageActionChannelCreate) {
                return new ChatCreationDate(ChatCreationKind.CREATED, earliest.date);
            }
            if (earliest.action instanceof TLGen_MessageAction_messageActionChannelMigrateFrom) {
                return new ChatCreationDate(ChatCreationKind.MIGRATED, earliest.date);
            }
        }
        return new ChatCreationDate(ChatCreationKind.EARLIEST_VISIBLE, earliest.date);
    }

    private static void cacheChatCreationIfImmutable(String cacheKey, @Nullable ChatCreationDate result) {
        if (result == null || (result.kind() != ChatCreationKind.CREATED && result.kind() != ChatCreationKind.MIGRATED)) {
            return;
        }
        if (CHAT_CREATION_CACHE.size() >= MAX_CHAT_CREATION_CACHE_SIZE && !CHAT_CREATION_CACHE.containsKey(cacheKey)) {
            CHAT_CREATION_CACHE.clear();
        }
        CHAT_CREATION_CACHE.put(cacheKey, result);
    }

    public static Runnable loadChatCreationDateAsync(
            int currentAccount,
            @Nullable TLGen_Chat chat,
            @Nullable TLGen_ChatFull chatInfo,
            @Nullable Utilities.Callback<ChatCreationDate> callback
    ) {
        if (callback == null) {
            return () -> {
            };
        }
        ChatCreationDate immediate = resolveImmediateChatCreationDate(chat);
        if (immediate != null) {
            AndroidUtilities.runOnUIThread(() -> callback.run(immediate));
            return () -> {
            };
        }
        if (isUnavailableChat(chat) || !isChannelChat(chat)) {
            AndroidUtilities.runOnUIThread(() -> callback.run(null));
            return () -> {
            };
        }
        final String cacheKey = currentAccount + ":" + chat.id;
        ChatCreationDate cached = CHAT_CREATION_CACHE.get(cacheKey);
        if (cached != null) {
            AndroidUtilities.runOnUIThread(() -> callback.run(cached));
            return () -> {
            };
        }

        final AtomicBoolean cancelled = new AtomicBoolean(false);
        final AtomicInteger activeReqId = new AtomicInteger(0);
        final Runnable cancel = () -> {
            cancelled.set(true);
            int reqId = activeReqId.getAndSet(0);
            if (reqId != 0) {
                ConnectionsManager.getInstance(currentAccount).cancelRequest(reqId, true);
            }
        };

        final Runnable fetchEarliestHistory = () -> {
            if (cancelled.get()) {
                return;
            }
            TLGen_InputPeer peer = MessagesController.getInstance(currentAccount).getInputPeer(-chat.id);
            if (peer == null || peer instanceof TLGen_InputPeer_inputPeerEmpty) {
                AndroidUtilities.runOnUIThread(() -> {
                    if (!cancelled.get()) {
                        callback.run(null);
                    }
                });
                return;
            }
            TLMethod_messages_getHistory historyReq = new TLMethod_messages_getHistory();
            historyReq.peer = peer;
            historyReq.offset_id = 1;
            historyReq.add_offset = -1;
            historyReq.limit = 1;
            int reqId = ConnectionsManager.getInstance(currentAccount).sendRequest(historyReq, (response, error) -> {
                activeReqId.set(0);
                if (cancelled.get()) {
                    return;
                }
                ChatCreationDate resolved = null;
                if (response instanceof TLGen_messages_Messages res) {
                    resolved = resolveCreationFromEarliestHistory(res.messages);
                }
                cacheChatCreationIfImmutable(cacheKey, resolved);
                final ChatCreationDate finalResult = resolved;
                AndroidUtilities.runOnUIThread(() -> {
                    if (!cancelled.get()) {
                        callback.run(finalResult);
                    }
                });
            });
            if (cancelled.get()) {
                ConnectionsManager.getInstance(currentAccount).cancelRequest(reqId, true);
            } else {
                activeReqId.set(reqId);
            }
        };

        if (chatInfo != null && chatInfo.available_min_id > 1) {
            fetchEarliestHistory.run();
            return cancel;
        }

        TLGen_InputChannel inputChannel = MessagesController.getInstance(currentAccount).getInputChannel(chat);
        if (inputChannel == null || inputChannel instanceof TLGen_InputChannel_inputChannelEmpty) {
            fetchEarliestHistory.run();
            return cancel;
        }

        TLMethod_channels_getMessages msgReq = new TLMethod_channels_getMessages();
        msgReq.channel = inputChannel;
        msgReq.id.add(MessagesController.getInputMessage(1));
        int reqId = ConnectionsManager.getInstance(currentAccount).sendRequest(msgReq, (response, error) -> {
            activeReqId.set(0);
            if (cancelled.get()) {
                return;
            }
            ChatCreationDate resolved = null;
            if (response instanceof TLGen_messages_Messages res) {
                resolved = resolveCreationFromFirstMessage(res.messages);
            }
            if (resolved != null) {
                cacheChatCreationIfImmutable(cacheKey, resolved);
                final ChatCreationDate finalResult = resolved;
                AndroidUtilities.runOnUIThread(() -> {
                    if (!cancelled.get()) {
                        callback.run(finalResult);
                    }
                });
            } else {
                fetchEarliestHistory.run();
            }
        });
        if (cancelled.get()) {
            ConnectionsManager.getInstance(currentAccount).cancelRequest(reqId, true);
        } else {
            activeReqId.set(reqId);
        }
        return cancel;
    }
}
