package top.nkbe.niagram.helpers.remote;

import android.os.Build;
import android.text.TextUtils;

import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.BuildConfig;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLRPC;
import org.telegram.tlgen.*;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import top.nkbe.niagram.config.NyaConfig;
import top.nkbe.niagram.utils.HttpClient;

public class UpdateHelper extends BaseRemoteHelper {

    public static final int UPDATE_OFF = UpdateCheckPolicy.UPDATE_OFF;
    public static final int UPDATE_CHANNEL_RELEASE = UpdateCheckPolicy.UPDATE_CHANNEL_RELEASE;
    public static final int UPDATE_CHANNEL_BETA = UpdateCheckPolicy.UPDATE_CHANNEL_BETA;

    public static final String TELEGRAM_BETA_CHANNEL_USERNAME = "NiagramX";
    public static final String GITHUB_RELEASE_API_URL = "https://api.github.com/repos/HSSkyBoy/Niagram/releases/latest";

    // Matches e.g.:
    //   Niagram-v13.2.2-127b70d(1322)-arm64-v8a.apk
    //   Niagram-v13.2.2-127b70d.1322.-arm64-v8a.apk
    //   Niagram-v13.2.2(1322)-universal.apk
    private static final Pattern APK_FILENAME_PATTERN = Pattern.compile(
            "^.*?v([0-9]+(?:\\.[0-9]+)*)(?:-([a-f0-9]{6,40}))?(?:[.(]([0-9]+)[.)])?-([a-zA-Z0-9_.-]+)\\.apk$",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern APK_VERSION_CODE_PATTERN = Pattern.compile(
            "(?:[.(]([0-9]{4,})[.)])"
    );

    private final Object checkLock = new Object();
    private boolean normalCheckRunning = false;
    private final List<Delegate> pendingNormalDelegates = new ArrayList<>();

    public static UpdateHelper getInstance() {
        return InstanceHolder.instance;
    }

    public static boolean isAutoCheckEnabled() {
        return UpdateCheckPolicy.isAutoCheckEnabled(
                NyaConfig.INSTANCE.getCheckUpdateOnLaunch().Bool(),
                NyaConfig.INSTANCE.getAutoUpdateChannel().Int()
        );
    }

    public static int getEffectiveChannel() {
        return UpdateCheckPolicy.normalizeChannel(NyaConfig.INSTANCE.getAutoUpdateChannel().Int());
    }

    public static void setAutoCheckEnabled(boolean enabled) {
        NyaConfig.INSTANCE.getCheckUpdateOnLaunch().setConfigBool(enabled);
        if (enabled && NyaConfig.INSTANCE.getAutoUpdateChannel().Int() == UPDATE_OFF) {
            NyaConfig.INSTANCE.getAutoUpdateChannel().setConfigInt(UPDATE_CHANNEL_RELEASE);
        } else if (!enabled) {
            cleanAppUpdate();
        }
    }

    public static void setUpdateChannel(int channel) {
        NyaConfig.INSTANCE.getAutoUpdateChannel().setConfigInt(UpdateCheckPolicy.normalizeChannel(channel));
    }

    public static void cleanAppUpdate() {
        if (SharedConfig.pendingAppUpdate != null && SharedConfig.pendingAppUpdate.document != null) {
            File path = FileLoader.getInstance(UserConfig.selectedAccount).getPathToAttach(SharedConfig.pendingAppUpdate.document, true);
            if (path != null && path.exists()) {
                Utilities.globalQueue.postRunnable(() -> {
                    try {
                        if (!path.delete()) path.deleteOnExit();
                    } catch (Exception ignored) {
                    }
                });
            }
        }
        ApkDownloader.cleanStaleFiles(null);
        SharedConfig.pendingAppUpdate = null;
        SharedConfig.saveConfig();
        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.appUpdateAvailable);
    }

    @Override
    protected void onError(String text, Delegate delegate) {
        notifyDelegate(delegate, null, text);
    }

    @Override
    protected String getTag() {
        return getEffectiveChannel() == UPDATE_CHANNEL_BETA ? "updateBeta" : "updateRelease";
    }

    public void checkNewVersionAvailable(Delegate delegate) {
        checkNewVersionAvailable(delegate, false, false);
    }

    public void checkNewVersionAvailable(Delegate delegate, boolean updateAlways) {
        checkNewVersionAvailable(delegate, false, updateAlways);
    }

    public void checkNewVersionAvailable(Delegate delegate, boolean force, boolean updateAlways) {
        if (!isAutoCheckEnabled() && !force && !updateAlways) {
            notifyDelegate(delegate, null, null);
            return;
        }

        // Manual check while auto-update is OFF defaults to the stable GitHub Release channel.
        final int effectiveChannel = getEffectiveChannel();

        if (!updateAlways) {
            synchronized (checkLock) {
                if (delegate != null) {
                    pendingNormalDelegates.add(delegate);
                }
                if (normalCheckRunning) {
                    return;
                }
                normalCheckRunning = true;
            }
            Delegate fanOutDelegate = (res, error) -> {
                List<Delegate> delegates;
                synchronized (checkLock) {
                    normalCheckRunning = false;
                    delegates = new ArrayList<>(pendingNormalDelegates);
                    pendingNormalDelegates.clear();
                }
                for (Delegate d : delegates) {
                    if (d != null) {
                        d.onTLResponse(res, error);
                    }
                }
            };
            dispatchCheck(effectiveChannel, fanOutDelegate, false);
        } else {
            dispatchCheck(effectiveChannel, delegate, true);
        }
    }

    private void dispatchCheck(int channel, Delegate delegate, boolean updateAlways) {
        if (channel == UPDATE_CHANNEL_BETA) {
            checkTelegramBetaUpdate(delegate, updateAlways);
        } else {
            checkGitHubReleaseUpdate(delegate, updateAlways);
        }
    }

    private void checkGitHubReleaseUpdate(Delegate delegate, boolean updateAlways) {
        Utilities.globalQueue.postRunnable(() -> {
            try {
                OkHttpClient client = HttpClient.INSTANCE.getInstance();
                FetchResult result = fetchGitHubReleaseBody(client, GITHUB_RELEASE_API_URL);
                if (result.body == null) {
                    notifyDelegate(delegate, null, result.error != null ? result.error : "GitHub API request failed");
                    return;
                }
                parseGitHubRelease(result.body, delegate, updateAlways);
            } catch (Exception e) {
                FileLog.e(e);
                notifyDelegate(delegate, null, e.getMessage());
            }
        });
    }

    private static final class FetchResult {
        @Nullable final String body;
        @Nullable final String error;

        FetchResult(@Nullable String body, @Nullable String error) {
            this.body = body;
            this.error = error;
        }
    }

    private FetchResult fetchGitHubReleaseBody(OkHttpClient client, String url) {
        Request request = new Request.Builder()
                .url(url)
                .header("Accept", "application/vnd.github.v3+json")
                .header("User-Agent", "Niagram-Updater")
                .build();
        try (Response response = client.newCall(request).execute()) {
            if (!response.isSuccessful()) {
                String err = "GitHub API HTTP " + response.code();
                FileLog.d("UpdateHelper: " + url + " returned HTTP " + response.code());
                return new FetchResult(null, err);
            }
            String body = response.body() != null ? response.body().string() : null;
            if (TextUtils.isEmpty(body)) {
                return new FetchResult(null, "Empty response from GitHub");
            }
            return new FetchResult(body, null);
        } catch (Exception e) {
            FileLog.e(e);
            return new FetchResult(null, e.getMessage());
        }
    }

    private static final class GitHubApkAsset {
        final String name;
        final String downloadUrl;
        final long size;
        @Nullable final String digest;

        GitHubApkAsset(String name, String downloadUrl, long size, @Nullable String digest) {
            this.name = name;
            this.downloadUrl = downloadUrl;
            this.size = size;
            this.digest = digest;
        }
    }

    private void parseGitHubRelease(String jsonStr, Delegate delegate, boolean updateAlways) {
        if (TextUtils.isEmpty(jsonStr)) {
            notifyDelegate(delegate, null, "Empty response from GitHub");
            return;
        }
        try {
            JSONObject json = new JSONObject(jsonStr);
            String tagName = json.optString("tag_name", "").trim();
            String releaseName = json.optString("name", "").trim();
            String body = json.optString("body", "");
            JSONArray assets = json.optJSONArray("assets");

            if (assets == null || assets.length() == 0) {
                notifyDelegate(delegate, null, null);
                return;
            }

            Map<String, GitHubApkAsset> assetsByAbi = collectApkAssetsByAbi(assets);
            GitHubApkAsset chosenAsset = pickByAbiPreference(assetsByAbi);
            if (chosenAsset == null || TextUtils.isEmpty(chosenAsset.downloadUrl)) {
                notifyDelegate(delegate, null, null);
                return;
            }

            int remoteVersionCode = resolveReleaseVersionCode(tagName, releaseName, chosenAsset.name);
            boolean shouldUpdate = updateAlways || (remoteVersionCode > BuildConfig.VERSION_CODE);
            if (!shouldUpdate) {
                notifyDelegate(delegate, null, null);
                return;
            }

            ApkDownloader.registerAssetMeta(chosenAsset.downloadUrl, chosenAsset.size, chosenAsset.digest);

            String changelog = body;
            if (!TextUtils.isEmpty(chosenAsset.name)) {
                if (!TextUtils.isEmpty(changelog)) {
                    changelog += "\n\nAPK: " + chosenAsset.name;
                } else {
                    changelog = "APK: " + chosenAsset.name;
                }
            }

            TLGen_help_AppUpdate_appUpdate update = new TLGen_help_AppUpdate_appUpdate();
            update.version = formatReleaseVersionLabel(tagName, releaseName, chosenAsset.name, remoteVersionCode);
            update.text = changelog;
            update.url = chosenAsset.downloadUrl;
            update.flags |= 4;
            notifyDelegate(delegate, update, null);
        } catch (Exception e) {
            FileLog.e(e);
            notifyDelegate(delegate, null, e.getMessage());
        }
    }

    public static String extractAbi(String fileName) {
        if (TextUtils.isEmpty(fileName)) return null;
        String lower = fileName.toLowerCase(Locale.US);
        if (lower.contains("arm64-v8a")) return "arm64-v8a";
        if (lower.contains("armeabi-v7a")) return "armeabi-v7a";
        if (lower.contains("x86_64")) return "x86_64";
        if (lower.contains("universal")) return "universal";
        return null;
    }

    private Map<String, GitHubApkAsset> collectApkAssetsByAbi(JSONArray assets) throws JSONException {
        Map<String, GitHubApkAsset> map = new HashMap<>();
        for (int i = 0; i < assets.length(); i++) {
            JSONObject asset = assets.getJSONObject(i);
            String name = asset.optString("name", "");
            String downloadUrl = asset.optString("browser_download_url", "");
            if (!name.toLowerCase(Locale.US).endsWith(".apk") || TextUtils.isEmpty(downloadUrl)) {
                continue;
            }
            String abi = extractAbi(name);
            if (abi != null) {
                long size = asset.optLong("size", 0L);
                String digest = asset.isNull("digest") ? null : asset.optString("digest", null);
                map.put(abi, new GitHubApkAsset(name, downloadUrl, size, digest));
            }
        }
        return map;
    }

    private int resolveReleaseVersionCode(String tagName, String releaseName, String apkFileName) {
        Integer code = parseVersionCodeFromString(tagName);
        if (code != null) {
            return code;
        }
        code = parseVersionCodeFromString(releaseName);
        if (code != null) {
            return code;
        }
        if (!TextUtils.isEmpty(apkFileName)) {
            Matcher matcher = APK_FILENAME_PATTERN.matcher(apkFileName);
            if (matcher.matches()) {
                Integer fromPattern = tryParseInt(matcher.group(3));
                if (fromPattern != null && fromPattern > 0) {
                    return fromPattern;
                }
            }
            Matcher fallbackMatcher = APK_VERSION_CODE_PATTERN.matcher(apkFileName);
            if (fallbackMatcher.find()) {
                Integer fromFallback = tryParseInt(fallbackMatcher.group(1));
                if (fromFallback != null && fromFallback > 0) {
                    return fromFallback;
                }
            }
        }
        return 0;
    }

    @Nullable
    private Integer parseVersionCodeFromString(String value) {
        if (TextUtils.isEmpty(value)) return null;
        String clean = stripLeadingV(value).trim();
        Integer direct = tryParseInt(clean);
        if (direct != null && direct > 0) {
            return direct;
        }
        String[] parts = clean.split("[.\\-()\\s]+");
        for (int i = parts.length - 1; i >= 0; i--) {
            Integer code = tryParseInt(parts[i]);
            if (code != null && code >= 1000) {
                return code;
            }
        }
        return null;
    }

    private String formatReleaseVersionLabel(String tagName, String releaseName, String apkFileName, int versionCode) {
        if (!TextUtils.isEmpty(apkFileName)) {
            Matcher matcher = APK_FILENAME_PATTERN.matcher(apkFileName);
            if (matcher.matches()) {
                String semver = matcher.group(1);
                if (!TextUtils.isEmpty(semver)) {
                    return versionCode > 0 ? "v" + semver + " (" + versionCode + ")" : "v" + semver;
                }
            }
        }
        if (!TextUtils.isEmpty(releaseName)) {
            return releaseName;
        }
        return !TextUtils.isEmpty(tagName) ? tagName : String.valueOf(versionCode);
    }

    private static String stripLeadingV(String s) {
        return (s.length() > 0 && (s.charAt(0) == 'v' || s.charAt(0) == 'V')) ? s.substring(1) : s;
    }

    @Nullable
    private static Integer tryParseInt(@Nullable String s) {
        if (TextUtils.isEmpty(s)) return null;
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private void checkTelegramBetaUpdate(Delegate delegate, boolean updateAlways) {
        TLMethod_contacts_resolveUsername req = new TLMethod_contacts_resolveUsername();
        req.username = TELEGRAM_BETA_CHANNEL_USERNAME;
        getConnectionsManager().sendRequest(req, (response1, error1) -> {
            if (error1 != null) {
                notifyDelegate(delegate, null, error1.text);
                return;
            }
            if (!(response1 instanceof TLGen_contacts_ResolvedPeer resolvedPeer) || resolvedPeer.chats == null || resolvedPeer.chats.isEmpty()) {
                notifyDelegate(delegate, null, "CHANNEL_NOT_FOUND");
                return;
            }
            getMessagesController().putUsers(resolvedPeer.users, false);
            getMessagesController().putChats(resolvedPeer.chats, false);
            getMessagesStorage().putUsersAndChats(resolvedPeer.users, resolvedPeer.chats, false, true);

            TLGen_Chat chat = resolvedPeer.chats.get(0);
            TLGen_InputPeer_inputPeerChannel inputPeer = new TLGen_InputPeer_inputPeerChannel();
            inputPeer.channel_id = chat.id;
            inputPeer.access_hash = chat.access_hash;

            TLMethod_messages_getHistory reqHistory = new TLMethod_messages_getHistory();
            reqHistory.peer = inputPeer;
            reqHistory.limit = 30;
            reqHistory.offset_id = 0;

            getConnectionsManager().sendRequest(reqHistory, (response2, error2) -> {
                if (error2 != null) {
                    notifyDelegate(delegate, null, error2.text);
                    return;
                }
                if (!(response2 instanceof TLGen_messages_Messages res) || res.messages == null) {
                    notifyDelegate(delegate, null, null);
                    return;
                }
                parseChannelBetaMessages(res.messages, delegate, updateAlways);
            });
        });
    }

    private void parseChannelBetaMessages(ArrayList<TLRPC.Message> messages, Delegate delegate, boolean updateAlways) {
        if (messages == null || messages.isEmpty()) {
            notifyDelegate(delegate, null, null);
            return;
        }

        ApkReleaseGroup latestRelease = findLatestApkReleaseGroup(messages);
        if (latestRelease == null || latestRelease.abiDocuments.isEmpty()) {
            notifyDelegate(delegate, null, null);
            return;
        }

        boolean isNewer = updateAlways || isNewerBeta(latestRelease.commit, latestRelease.versionCode);
        if (!isNewer) {
            notifyDelegate(delegate, null, null);
            return;
        }

        TLRPC.Document chosenDocument = pickByAbiPreference(latestRelease.abiDocuments);
        if (chosenDocument == null) {
            notifyDelegate(delegate, null, null);
            return;
        }

        String docFileName = FileLoader.getDocumentFileName(chosenDocument);
        String changelog = latestRelease.changelog;
        if (!TextUtils.isEmpty(docFileName)) {
            if (!TextUtils.isEmpty(changelog)) {
                changelog += "\n\nAPK: " + docFileName;
            } else {
                changelog = "APK: " + docFileName;
            }
        }

        TLGen_help_AppUpdate_appUpdate update = new TLGen_help_AppUpdate_appUpdate();
        update.version = (!TextUtils.isEmpty(latestRelease.version) ? "v" + latestRelease.version : "")
                + (!TextUtils.isEmpty(latestRelease.commit) ? "-" + latestRelease.commit : "")
                + (latestRelease.versionCode > 0 ? " (" + latestRelease.versionCode + ")" : "");
        update.text = changelog;
        update.entities = latestRelease.changelogEntities;
        update.document = chosenDocument;
        update.flags |= 2;
        notifyDelegate(delegate, update, null);
    }

    private ApkReleaseGroup findLatestApkReleaseGroup(ArrayList<TLRPC.Message> messages) {
        // History is returned newest first. Group APKs by versionCode + commit (and link captions
        // from the same media group). The first group seen with the highest versionCode is latest.
        Map<String, ApkReleaseGroup> groups = new HashMap<>();
        Map<Long, ApkReleaseGroup> groupsByMediaGroupId = new HashMap<>();
        ApkReleaseGroup latest = null;

        for (TLRPC.Message message : messages) {
            if (message.media != null && message.media.document != null) {
                String fileName = FileLoader.getDocumentFileName(message.media.document);
                if (fileName == null || !fileName.toLowerCase(Locale.US).endsWith(".apk")) continue;

                Matcher matcher = APK_FILENAME_PATTERN.matcher(fileName);
                if (!matcher.matches()) continue;

                String version = matcher.group(1);
                String commit = matcher.group(2) != null ? matcher.group(2) : "";
                int versionCode = tryParseIntOrZero(matcher.group(3));
                String abi = extractAbi(fileName);
                if (abi == null && matcher.group(4) != null) {
                    abi = matcher.group(4).toLowerCase(Locale.US);
                }

                String key = versionCode + ":" + commit;
                ApkReleaseGroup group = groups.get(key);
                if (group == null && message.grouped_id != 0) {
                    group = groupsByMediaGroupId.get(message.grouped_id);
                }
                if (group == null) {
                    group = new ApkReleaseGroup(version, commit, versionCode, message.grouped_id);
                    groups.put(key, group);
                    if (message.grouped_id != 0) {
                        groupsByMediaGroupId.put(message.grouped_id, group);
                    }
                }
                if (latest == null || versionCode > latest.versionCode) {
                    latest = group;
                }

                if (abi != null && !group.abiDocuments.containsKey(abi)) {
                    group.abiDocuments.put(abi, message.media.document);
                }
                if (!TextUtils.isEmpty(message.message) && TextUtils.isEmpty(group.changelog)) {
                    group.changelog = message.message;
                    group.changelogEntities = message.entities;
                }
            }
        }
        return latest;
    }

    private static int tryParseIntOrZero(@Nullable String s) {
        Integer v = tryParseInt(s);
        return v != null ? v : 0;
    }

    private static final class ApkReleaseGroup {
        final String version;
        final String commit;
        final int versionCode;
        final long groupedId;
        final Map<String, TLRPC.Document> abiDocuments = new HashMap<>();
        String changelog = "";
        ArrayList<TLRPC.MessageEntity> changelogEntities;

        ApkReleaseGroup(String version, String commit, int versionCode, long groupedId) {
            this.version = version;
            this.commit = commit;
            this.versionCode = versionCode;
            this.groupedId = groupedId;
        }
    }

    private boolean isNewerBeta(String remoteCommit, int remoteVersionCode) {
        if (remoteVersionCode <= 0) {
            return false;
        }
        int currentVersionCode = BuildConfig.VERSION_CODE;
        String currentVersionString = BuildConfig.BUILD_VERSION_STRING;

        if (remoteVersionCode > currentVersionCode) {
            return true;
        }
        if (remoteVersionCode == currentVersionCode && !TextUtils.isEmpty(remoteCommit)) {
            return currentVersionString == null || !currentVersionString.contains(remoteCommit);
        }
        return false;
    }

    private <T> T pickByAbiPreference(Map<String, T> map) {
        if (map == null || map.isEmpty()) return null;

        if (Build.SUPPORTED_ABIS != null) {
            for (String abi : Build.SUPPORTED_ABIS) {
                if (abi == null) continue;
                String lower = abi.toLowerCase(Locale.US);
                if (map.containsKey(lower)) {
                    return map.get(lower);
                }
            }
        }

        // Fallback to universal APK
        if (map.containsKey("universal")) {
            return map.get("universal");
        }

        return null;
    }

    private void notifyDelegate(Delegate delegate, TLGen_help_AppUpdate_appUpdate update, String error) {
        if (delegate == null) return;
        AndroidUtilities.runOnUIThread(() -> delegate.onTLResponse(update, error));
    }

    private static final class InstanceHolder {
        private static final UpdateHelper instance = new UpdateHelper();
    }
}
