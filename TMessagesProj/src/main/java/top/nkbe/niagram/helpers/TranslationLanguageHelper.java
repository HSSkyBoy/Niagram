package top.nkbe.niagram.helpers;

import java.util.Collection;
import java.util.Locale;

/**
 * Pure language-tag matching and translation-attempt key helpers to avoid translating
 * restricted languages (such as zh vs zh-CN / zh-TW) and prevent failed translation loops.
 */
public final class TranslationLanguageHelper {

    public static final String UNKNOWN_LANGUAGE = "und";

    private TranslationLanguageHelper() {
    }

    /**
     * Normalizes a BCP-47 / locale tag for consistent comparison across MLKit, Telegram server,
     * and Android UI preferences.
     */
    public static String normalizeLanguageCode(String code) {
        if (code == null) {
            return null;
        }
        String normalized = code.trim().replace('_', '-').toLowerCase(Locale.ROOT);
        if (normalized.isEmpty()) {
            return null;
        }
        if ("iw".equals(normalized) || normalized.startsWith("iw-")) {
            normalized = "he" + normalized.substring(2);
        } else if ("in".equals(normalized) || normalized.startsWith("in-")) {
            normalized = "id" + normalized.substring(2);
        } else if ("ji".equals(normalized) || normalized.startsWith("ji-")) {
            normalized = "yi" + normalized.substring(2);
        } else if ("nb".equals(normalized) || "nn".equals(normalized)) {
            normalized = "no";
        } else if ("zh-hans".equals(normalized) || normalized.startsWith("zh-hans-") || "zh-sg".equals(normalized)) {
            normalized = "zh-cn";
        } else if ("zh-hant".equals(normalized) || normalized.startsWith("zh-hant-") || "zh-hk".equals(normalized) || "zh-mo".equals(normalized)) {
            normalized = "zh-tw";
        }
        return normalized;
    }

    /**
     * Returns the base ISO language subtag (for example "zh" from "zh-cn").
     */
    public static String getBaseLanguage(String normalizedCode) {
        if (normalizedCode == null) {
            return null;
        }
        int dash = normalizedCode.indexOf('-');
        return dash >= 0 ? normalizedCode.substring(0, dash) : normalizedCode;
    }

    /**
     * Checks whether two language tags represent the same language, treating unqualified base tags
     * (e.g. MLKit's "zh") as matching regional variants ("zh-cn", "zh-tw") while keeping distinct
     * qualified variants ("zh-cn" vs "zh-tw") separate.
     */
    public static boolean areLanguagesEquivalent(String sourceCode, String targetCode) {
        String source = normalizeLanguageCode(sourceCode);
        String target = normalizeLanguageCode(targetCode);
        if (source == null || target == null || UNKNOWN_LANGUAGE.equals(source) || UNKNOWN_LANGUAGE.equals(target)) {
            return false;
        }
        if (source.equals(target)) {
            return true;
        }
        boolean sourceIsBase = source.indexOf('-') < 0;
        boolean targetIsBase = target.indexOf('-') < 0;
        return (sourceIsBase || targetIsBase) && getBaseLanguage(source).equals(getBaseLanguage(target));
    }

    /**
     * Checks whether the given source language is in the user's "Do Not Translate" list.
     */
    public static boolean isLanguageRestricted(String sourceCode, Collection<String> restrictedCodes) {
        if (restrictedCodes == null || restrictedCodes.isEmpty()) {
            return false;
        }
        String source = normalizeLanguageCode(sourceCode);
        if (source == null || UNKNOWN_LANGUAGE.equals(source)) {
            return false;
        }
        for (String entry : restrictedCodes) {
            if (areLanguagesEquivalent(source, entry)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Returns true if any Chinese variant ("zh", "zh-cn", "zh-tw", ...) is present in restrictedCodes.
     */
    public static boolean isAnyChineseRestricted(Collection<String> restrictedCodes) {
        if (restrictedCodes == null || restrictedCodes.isEmpty()) {
            return false;
        }
        for (String entry : restrictedCodes) {
            String normalized = normalizeLanguageCode(entry);
            if ("zh".equals(getBaseLanguage(normalized))) {
                return true;
            }
        }
        return false;
    }

    /**
     * Heuristic fallback when language detection returns "und" or is unavailable: returns true
     * if text contains Han ideographs without Japanese Kana or Korean Hangul.
     */
    public static boolean containsHanWithoutKanaOrHangul(CharSequence text) {
        if (text == null || text.length() == 0) {
            return false;
        }
        boolean hasHan = false;
        final int length = text.length();
        for (int i = 0; i < length; ) {
            int cp = Character.codePointAt(text, i);
            i += Character.charCount(cp);
            Character.UnicodeScript script = Character.UnicodeScript.of(cp);
            if (script == Character.UnicodeScript.HIRAGANA
                || script == Character.UnicodeScript.KATAKANA
                || script == Character.UnicodeScript.HANGUL) {
                return false;
            }
            if (script == Character.UnicodeScript.HAN) {
                hasHan = true;
            }
        }
        return hasHan;
    }

    /**
     * Determines whether a message should be skipped from translation based on its detected
     * language (and Han-script fallback when detection is unknown/unavailable).
     */
    public static boolean shouldSkipByLanguage(
        String detectedLanguage,
        String targetLanguage,
        CharSequence text,
        Collection<String> restrictedCodes
    ) {
        if (isLanguageRestricted(detectedLanguage, restrictedCodes)) {
            return true;
        }
        if (areLanguagesEquivalent(detectedLanguage, targetLanguage)) {
            return true;
        }
        String normalizedDetected = normalizeLanguageCode(detectedLanguage);
        if (normalizedDetected == null || UNKNOWN_LANGUAGE.equals(normalizedDetected)) {
            return isAnyChineseRestricted(restrictedCodes) && containsHanWithoutKanaOrHangul(text);
        }
        return false;
    }

    /**
     * Builds a collision-free session key for tracking failed auto-translation attempts so that
     * edited messages or target-language changes can still be translated later.
     */
    public static String buildAttemptKey(long dialogId, int msgId, int editDate, String language, String kind) {
        String normalizedLang = normalizeLanguageCode(language);
        return dialogId + ":" + msgId + ":" + editDate + ":" + (normalizedLang != null ? normalizedLang : "") + ":" + (kind != null ? kind : "text");
    }
}
