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
     * Checks whether a mixed-script text whose primary detected language is restricted still contains
     * substantial foreign-language words/scripts worth offering manual translation for (e.g. English
     * changelogs mixed with a few Chinese labels), while keeping single-language messages hidden.
     */
    public static boolean hasTranslatableForeignScript(
        String detectedLanguage,
        CharSequence text,
        Collection<String> restrictedCodes
    ) {
        if (text == null || text.length() == 0 || !isLanguageRestricted(detectedLanguage, restrictedCodes)) {
            return false;
        }
        String normalized = normalizeLanguageCode(detectedLanguage);
        String base = getBaseLanguage(normalized);
        String cleaned = stripUrlsAndMentions(text.toString());

        int latinOrCyrillicLetters = 0;
        int latinOrCyrillicWords = 0;
        int currentWordLetters = 0;
        int cjkOrNonLatinScripts = 0;

        for (int i = 0; i < cleaned.length(); ) {
            int cp = Character.codePointAt(cleaned, i);
            i += Character.charCount(cp);
            Character.UnicodeScript script = Character.UnicodeScript.of(cp);
            boolean isLatinOrCyrillic = script == Character.UnicodeScript.LATIN
                || script == Character.UnicodeScript.CYRILLIC
                || script == Character.UnicodeScript.GREEK;
            if (isLatinOrCyrillic && Character.isLetter(cp)) {
                latinOrCyrillicLetters++;
                currentWordLetters++;
            } else {
                if (currentWordLetters >= 2) {
                    latinOrCyrillicWords++;
                }
                currentWordLetters = 0;
                if (script == Character.UnicodeScript.HAN
                    || script == Character.UnicodeScript.HIRAGANA
                    || script == Character.UnicodeScript.KATAKANA
                    || script == Character.UnicodeScript.HANGUL
                    || script == Character.UnicodeScript.ARABIC) {
                    cjkOrNonLatinScripts++;
                }
            }
        }
        if (currentWordLetters >= 2) {
            latinOrCyrillicWords++;
        }

        if ("zh".equals(base) || "ja".equals(base) || "ko".equals(base)) {
            return latinOrCyrillicWords >= 3 || latinOrCyrillicLetters >= 12;
        }
        return cjkOrNonLatinScripts >= 4;
    }

    /**
     * Determines whether the manual Translate item in a message menu should be offered.
     */
    public static boolean shouldShowManualTranslate(
        String detectedLanguage,
        CharSequence text,
        Collection<String> restrictedCodes
    ) {
        if (!isLanguageRestricted(detectedLanguage, restrictedCodes)) {
            return true;
        }
        return hasTranslatableForeignScript(detectedLanguage, text, restrictedCodes);
    }

    private static String stripUrlsAndMentions(String raw) {
        if (raw.isEmpty()) {
            return raw;
        }
        StringBuilder sb = new StringBuilder(raw.length());
        int i = 0;
        int n = raw.length();
        while (i < n) {
            boolean isUrl = startsWithIgnoreCase(raw, i, "https://")
                || startsWithIgnoreCase(raw, i, "http://")
                || startsWithIgnoreCase(raw, i, "t.me/");
            boolean isMention = raw.charAt(i) == '@' && (i == 0 || Character.isWhitespace(raw.charAt(i - 1)));
            if (isUrl || isMention) {
                while (i < n && !Character.isWhitespace(raw.charAt(i))) {
                    i++;
                }
                sb.append(' ');
            } else {
                sb.append(raw.charAt(i));
                i++;
            }
        }
        return sb.toString();
    }

    private static boolean startsWithIgnoreCase(String s, int offset, String prefix) {
        return s.regionMatches(true, offset, prefix, 0, prefix.length());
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
