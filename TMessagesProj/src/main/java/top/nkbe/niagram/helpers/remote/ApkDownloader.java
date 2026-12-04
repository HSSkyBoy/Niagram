package top.nkbe.niagram.helpers.remote;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.os.Build;
import android.text.TextUtils;

import androidx.annotation.Nullable;
import androidx.core.content.pm.PackageInfoCompat;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.Utilities;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

// Downloads an APK from an HTTPS URL (GitHub Release asset) into the
// app's private storage, verifies integrity, version, and signatures, and reports progress.
public class ApkDownloader {

    public enum VerifyResult {
        VALID,
        FILE_MISSING,
        INVALID_ARCHIVE,
        PACKAGE_MISMATCH,
        SIGNATURE_MISMATCH,
        VERSION_DOWNGRADE
    }

    public static final class AssetMeta {
        public final long size;
        @Nullable
        public final String sha256;

        public AssetMeta(long size, @Nullable String sha256) {
            this.size = size;
            this.sha256 = sha256;
        }
    }

    public interface Callback {
        default void onProgress(float progress) {}
        void onSuccess(File file);
        default void onError(String message) {}
    }

    private static final int BUFFER_SIZE = 16384;
    private static final long PROGRESS_THROTTLE_MS = 100;
    private static final int CONNECT_TIMEOUT_S = 30;
    private static final int READ_TIMEOUT_S = 60;
    private static final int WRITE_TIMEOUT_S = 60;

    // 1. URL Domain validation
    private static final String[] GITHUB_RELEASE_PREFIXES = new String[] {
            "https://github.com/HSSkyBoy/Niagram/releases/"
    };

    private static final ConcurrentHashMap<String, AssetMeta> assetMetadata = new ConcurrentHashMap<>();
    private static final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Niagram-ApkDownloader");
        t.setDaemon(true);
        return t;
    });
    private static volatile OkHttpClient client;

    private static OkHttpClient getClient() {
        OkHttpClient local = client;
        if (local == null) {
            synchronized (ApkDownloader.class) {
                local = client;
                if (local == null) {
                    local = top.nkbe.niagram.utils.HttpClient.INSTANCE.getInstance().newBuilder()
                            .connectTimeout(CONNECT_TIMEOUT_S, TimeUnit.SECONDS)
                            .readTimeout(READ_TIMEOUT_S, TimeUnit.SECONDS)
                            .writeTimeout(WRITE_TIMEOUT_S, TimeUnit.SECONDS)
                            .build();
                    client = local;
                }
            }
        }
        return local;
    }

    public static void registerAssetMeta(String url, long size, @Nullable String digest) {
        if (TextUtils.isEmpty(url)) {
            return;
        }
        String normalizedSha256 = normalizeSha256(digest);
        if (size > 0 || normalizedSha256 != null) {
            assetMetadata.put(url, new AssetMeta(size, normalizedSha256));
        }
    }

    @Nullable
    public static AssetMeta getAssetMeta(String url) {
        if (TextUtils.isEmpty(url)) {
            return null;
        }
        return assetMetadata.get(url);
    }

    @Nullable
    private static String normalizeSha256(@Nullable String digest) {
        if (TextUtils.isEmpty(digest)) {
            return null;
        }
        String value = digest.trim().toLowerCase(Locale.US);
        if (value.startsWith("sha256:")) {
            value = value.substring("sha256:".length()).trim();
        }
        if (value.length() != 64) {
            return null;
        }
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            boolean hex = (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f');
            if (!hex) {
                return null;
            }
        }
        return value;
    }

    private static boolean isUrlAllowed(String url) {
        if (url == null) {
            return false;
        }
        for (String prefix : GITHUB_RELEASE_PREFIXES) {
            if (url.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    public static File getDestFile(String url) {
        File dir = ApplicationLoader.getFilesDirFixed("update");
        return new File(dir, Utilities.MD5(url) + ".apk");
    }

    public static boolean isInUpdateDir(File file) {
        if (file == null) {
            return false;
        }
        try {
            File dir = ApplicationLoader.getFilesDirFixed("update");
            if (dir == null) {
                return false;
            }
            String dirPath = dir.getCanonicalPath();
            String filePath = file.getCanonicalPath();
            return filePath.startsWith(dirPath + File.separator);
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Clean up stale .tmp and older APK files in files/update/ directory.
     */
    public static void cleanStaleFiles(@Nullable File currentTarget) {
        try {
            File dir = ApplicationLoader.getFilesDirFixed("update");
            if (dir != null && dir.exists()) {
                File[] files = dir.listFiles();
                if (files != null) {
                    for (File f : files) {
                        if (currentTarget != null && f.getAbsolutePath().equals(currentTarget.getAbsolutePath())) {
                            continue;
                        }
                        if (!f.delete()) {
                            f.deleteOnExit();
                        }
                    }
                }
            }
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    /**
     * Verifies that the APK has the matching package name, matching signing certificates, and
     * does not downgrade the currently installed versionCode.
     */
    public static VerifyResult verifyApkForSelfUpdate(Context context, File apkFile) {
        if (context == null || apkFile == null || !apkFile.exists() || !apkFile.isFile()) {
            return VerifyResult.FILE_MISSING;
        }
        try {
            PackageManager pm = context.getPackageManager();
            String currentPackageName = context.getPackageName();
            PackageInfo currentPkg;
            PackageInfo archivePkg;

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                currentPkg = pm.getPackageInfo(currentPackageName, PackageManager.GET_SIGNING_CERTIFICATES);
                archivePkg = pm.getPackageArchiveInfo(apkFile.getAbsolutePath(), PackageManager.GET_SIGNING_CERTIFICATES);
            } else {
                currentPkg = pm.getPackageInfo(currentPackageName, PackageManager.GET_SIGNATURES);
                archivePkg = pm.getPackageArchiveInfo(apkFile.getAbsolutePath(), PackageManager.GET_SIGNATURES);
            }

            if (archivePkg == null) {
                FileLog.e("ApkDownloader: Unable to parse package archive info for " + apkFile.getAbsolutePath());
                return VerifyResult.INVALID_ARCHIVE;
            }

            if (!currentPackageName.equals(archivePkg.packageName)) {
                FileLog.e("ApkDownloader: Package name mismatch! Current: " + currentPackageName + ", Downloaded: " + archivePkg.packageName);
                return VerifyResult.PACKAGE_MISMATCH;
            }

            boolean signatureMatched;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                if (currentPkg.signingInfo == null || archivePkg.signingInfo == null) {
                    FileLog.e("ApkDownloader: signingInfo is null on API 28+");
                    return VerifyResult.SIGNATURE_MISMATCH;
                }
                Signature[] currentSigs = currentPkg.signingInfo.hasMultipleSigners()
                        ? currentPkg.signingInfo.getApkContentsSigners()
                        : currentPkg.signingInfo.getSigningCertificateHistory();
                Signature[] archiveSigs = archivePkg.signingInfo.hasMultipleSigners()
                        ? archivePkg.signingInfo.getApkContentsSigners()
                        : archivePkg.signingInfo.getSigningCertificateHistory();
                signatureMatched = matchSignatures(currentSigs, archiveSigs);
            } else {
                if (currentPkg.signatures == null || archivePkg.signatures == null) {
                    FileLog.e("ApkDownloader: signatures array is null");
                    return VerifyResult.SIGNATURE_MISMATCH;
                }
                signatureMatched = matchSignatures(currentPkg.signatures, archivePkg.signatures);
            }

            if (!signatureMatched) {
                FileLog.e("ApkDownloader: Signature mismatch for " + apkFile.getAbsolutePath());
                return VerifyResult.SIGNATURE_MISMATCH;
            }

            long currentVersionCode = PackageInfoCompat.getLongVersionCode(currentPkg);
            long archiveVersionCode = PackageInfoCompat.getLongVersionCode(archivePkg);
            if (archiveVersionCode < currentVersionCode) {
                FileLog.e("ApkDownloader: Refusing downgrade APK! Current: " + currentVersionCode + ", Downloaded: " + archiveVersionCode);
                return VerifyResult.VERSION_DOWNGRADE;
            }

            return VerifyResult.VALID;
        } catch (Exception e) {
            FileLog.e("ApkDownloader: Error verifying APK: " + e.getMessage(), e);
            return VerifyResult.INVALID_ARCHIVE;
        }
    }

    /**
     * Verifies an APK for self-update and deletes it immediately if it exists but is tampered,
     * corrupt, mismatched, or a downgrade.
     */
    public static VerifyResult verifyAndDeleteIfInvalid(Context context, File apkFile) {
        VerifyResult result = verifyApkForSelfUpdate(context, apkFile);
        if (result != VerifyResult.VALID && result != VerifyResult.FILE_MISSING && apkFile != null && apkFile.exists()) {
            FileLog.e("ApkDownloader: Deleting invalid update APK (" + result + "): " + apkFile.getAbsolutePath());
            try {
                if (!apkFile.delete()) {
                    apkFile.deleteOnExit();
                }
            } catch (Exception e) {
                FileLog.e(e);
            }
        }
        return result;
    }

    /**
     * Verifies that the downloaded APK has the matching package name, matching signing certificates,
     * and non-downgrading versionCode compared to the currently running application.
     */
    public static boolean verifyApkSignature(Context context, File apkFile) {
        return verifyApkForSelfUpdate(context, apkFile) == VerifyResult.VALID;
    }

    private static boolean matchSignatures(Signature[] sigs1, Signature[] sigs2) {
        if (sigs1 == null || sigs2 == null || sigs1.length == 0 || sigs2.length == 0) {
            return false;
        }
        HashSet<Signature> set1 = new HashSet<>(Arrays.asList(sigs1));
        HashSet<Signature> set2 = new HashSet<>(Arrays.asList(sigs2));
        return set1.equals(set2);
    }

    private static boolean verifyFileSha256(File file, String expectedSha256) {
        try (InputStream in = new FileInputStream(file)) {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[BUFFER_SIZE];
            int n;
            while ((n = in.read(buf)) != -1) {
                md.update(buf, 0, n);
            }
            return expectedSha256.equals(toHex(md.digest()));
        } catch (Exception e) {
            FileLog.e(e);
            return false;
        }
    }

    private static String toHex(byte[] bytes) {
        char[] hexChars = new char[bytes.length * 2];
        final char[] digits = "0123456789abcdef".toCharArray();
        for (int i = 0; i < bytes.length; i++) {
            int v = bytes[i] & 0xFF;
            hexChars[i * 2] = digits[v >>> 4];
            hexChars[i * 2 + 1] = digits[v & 0x0F];
        }
        return new String(hexChars);
    }

    public static void download(String url, Callback callback) {
        AssetMeta meta = getAssetMeta(url);
        download(url, meta != null ? meta.sha256 : null, callback);
    }

    public static void download(String url, @Nullable String expectedSha256, Callback callback) {
        if (!isUrlAllowed(url)) {
            AndroidUtilities.runOnUIThread(() -> callback.onError("Refusing download URL outside project releases"));
            return;
        }

        final String normalizedSha256 = normalizeSha256(expectedSha256);
        final File dest = getDestFile(url);
        final File tmp = new File(dest.getPath() + ".tmp");

        executor.submit(() -> {
            // Reuse finalized cached APK if it passes full verification (and SHA-256 if known)
            if (dest.exists()) {
                VerifyResult cachedResult = verifyAndDeleteIfInvalid(ApplicationLoader.applicationContext, dest);
                if (cachedResult == VerifyResult.VALID) {
                    if (normalizedSha256 == null || verifyFileSha256(dest, normalizedSha256)) {
                        AndroidUtilities.runOnUIThread(() -> callback.onSuccess(dest));
                        return;
                    } else {
                        FileLog.e("ApkDownloader: Cached APK SHA-256 mismatch, deleting and re-downloading");
                        dest.delete();
                    }
                }
            }

            // Clean up stale downloads before starting a fresh one
            cleanStaleFiles(dest);

            Response response = null;
            try {
                File parent = dest.getParentFile();
                if (parent != null && !parent.exists()) {
                    parent.mkdirs();
                }

                Request request = new Request.Builder()
                        .url(url)
                        .header("User-Agent", "Niagram")
                        .build();
                response = getClient().newCall(request).execute();
                ResponseBody body = response.body();
                if (!response.isSuccessful() || body == null) {
                    throw new RuntimeException("HTTP " + response.code());
                }
                long total = body.contentLength();
                MessageDigest digest = normalizedSha256 != null ? MessageDigest.getInstance("SHA-256") : null;

                try (InputStream in = body.byteStream();
                     FileOutputStream out = new FileOutputStream(tmp)) {
                    byte[] buf = new byte[BUFFER_SIZE];
                    long read = 0;
                    int n;
                    long lastReport = 0;
                    while ((n = in.read(buf)) != -1) {
                        out.write(buf, 0, n);
                        if (digest != null) {
                            digest.update(buf, 0, n);
                        }
                        read += n;
                        long now = System.currentTimeMillis();
                        if (total > 0 && now - lastReport > PROGRESS_THROTTLE_MS) {
                            final float p = Math.min(1f, read / (float) total);
                            lastReport = now;
                            AndroidUtilities.runOnUIThread(() -> callback.onProgress(p));
                        }
                    }

                    // Content-Length integrity check
                    if (total > 0 && read != total) {
                        throw new RuntimeException("Incomplete download: received " + read + " of " + total + " bytes");
                    }
                    out.getFD().sync();
                }

                if (digest != null) {
                    String actualSha256 = toHex(digest.digest());
                    if (!normalizedSha256.equals(actualSha256)) {
                        throw new RuntimeException("Downloaded APK SHA-256 checksum mismatch");
                    }
                }

                // Finalize atomically: dest only appears once the full file is written
                if (dest.exists() && !dest.delete()) {
                    throw new RuntimeException("Failed to replace previous update file");
                }
                if (!tmp.renameTo(dest)) {
                    throw new RuntimeException("Failed to finalize download file");
                }

                // Security check: verify APK package name, signature, and non-downgrading versionCode
                VerifyResult verifyResult = verifyAndDeleteIfInvalid(ApplicationLoader.applicationContext, dest);
                if (verifyResult != VerifyResult.VALID) {
                    throw new RuntimeException("Downloaded APK failed verification: " + verifyResult);
                }

                File done = dest;
                AndroidUtilities.runOnUIThread(() -> callback.onSuccess(done));
            } catch (Exception e) {
                FileLog.e(e);
                try {
                    if (tmp.exists()) {
                        tmp.delete();
                    }
                } catch (Exception ignored) {
                }
                String message = e.getMessage();
                AndroidUtilities.runOnUIThread(() -> callback.onError(message));
            } finally {
                if (response != null) {
                    response.close();
                }
            }
        });
    }
}
