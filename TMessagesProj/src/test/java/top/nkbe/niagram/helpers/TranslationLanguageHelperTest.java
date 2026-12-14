package top.nkbe.niagram.helpers;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class TranslationLanguageHelperTest {

    @Test
    public void normalizeLanguageCode_handlesSeparatorsAndChineseAndLegacyCodes() {
        assertNull(TranslationLanguageHelper.normalizeLanguageCode(null));
        assertNull(TranslationLanguageHelper.normalizeLanguageCode("   "));
        assertEquals("zh-cn", TranslationLanguageHelper.normalizeLanguageCode("zh_CN"));
        assertEquals("zh-cn", TranslationLanguageHelper.normalizeLanguageCode("zh-Hans"));
        assertEquals("zh-tw", TranslationLanguageHelper.normalizeLanguageCode("zh-Hant-TW"));
        assertEquals("zh-tw", TranslationLanguageHelper.normalizeLanguageCode("zh_HK"));
        assertEquals("he", TranslationLanguageHelper.normalizeLanguageCode("iw"));
        assertEquals("no", TranslationLanguageHelper.normalizeLanguageCode("nb"));
    }

    @Test
    public void areLanguagesEquivalent_matchesGenericBaseWithVariantButSeparatesSubtags() {
        assertTrue(TranslationLanguageHelper.areLanguagesEquivalent("zh", "zh-cn"));
        assertTrue(TranslationLanguageHelper.areLanguagesEquivalent("zh-TW", "zh"));
        assertTrue(TranslationLanguageHelper.areLanguagesEquivalent("zh-Hans", "zh-cn"));
        assertTrue(TranslationLanguageHelper.areLanguagesEquivalent("en", "en-US"));
        assertFalse(TranslationLanguageHelper.areLanguagesEquivalent("zh-cn", "zh-tw"));
        assertFalse(TranslationLanguageHelper.areLanguagesEquivalent("und", "zh"));
        assertFalse(TranslationLanguageHelper.areLanguagesEquivalent("en", "zh"));
    }

    @Test
    public void isLanguageRestricted_blocksChineseRegardlessOfSimplifiedTraditionalOrBaseTag() {
        List<String> restrictedZh = Collections.singletonList("zh");
        assertTrue(TranslationLanguageHelper.isLanguageRestricted("zh", restrictedZh));
        assertTrue(TranslationLanguageHelper.isLanguageRestricted("zh-cn", restrictedZh));
        assertTrue(TranslationLanguageHelper.isLanguageRestricted("zh-TW", restrictedZh));
        assertTrue(TranslationLanguageHelper.isLanguageRestricted("zh-Hans", restrictedZh));
        assertFalse(TranslationLanguageHelper.isLanguageRestricted("en", restrictedZh));

        List<String> restrictedZhCn = Collections.singletonList("zh-cn");
        assertTrue(TranslationLanguageHelper.isLanguageRestricted("zh", restrictedZhCn));
        assertFalse(TranslationLanguageHelper.isLanguageRestricted("zh-tw", restrictedZhCn));
    }

    @Test
    public void shouldSkipByLanguage_handlesUnknownShortChineseWithoutSkippingJapaneseOrEnglishWithHan() {
        List<String> restricted = Arrays.asList("zh-cn", "zh-tw");
        assertTrue(TranslationLanguageHelper.containsHanWithoutKanaOrHangul("好的"));
        assertTrue(TranslationLanguageHelper.containsHanWithoutKanaOrHangul("測試 123"));
        assertFalse(TranslationLanguageHelper.containsHanWithoutKanaOrHangul("日本語のテスト"));
        assertFalse(TranslationLanguageHelper.containsHanWithoutKanaOrHangul("한국어 테스트"));
        assertFalse(TranslationLanguageHelper.containsHanWithoutKanaOrHangul("Hello 123!"));

        assertTrue(TranslationLanguageHelper.shouldSkipByLanguage("und", "en", "好的，明白了", restricted));
        assertFalse(TranslationLanguageHelper.shouldSkipByLanguage("ja", "zh-cn", "日本語の漢字", restricted));
        assertFalse(TranslationLanguageHelper.shouldSkipByLanguage("en", "zh-cn", "Word: 蘋果", restricted));
        assertFalse(TranslationLanguageHelper.shouldSkipByLanguage("en", "zh-cn", "Hello world", restricted));
    }

    @Test
    public void buildAttemptKey_separatesEditsDialogsKindsAndLanguages() {
        String base = TranslationLanguageHelper.buildAttemptKey(100L, 42, 0, "zh_CN", "text");
        assertEquals(base, TranslationLanguageHelper.buildAttemptKey(100L, 42, 0, "zh-cn", "text"));
        assertNotEquals(base, TranslationLanguageHelper.buildAttemptKey(100L, 42, 1700, "zh-cn", "text"));
        assertNotEquals(base, TranslationLanguageHelper.buildAttemptKey(100L, 42, 0, "en", "text"));
        assertNotEquals(base, TranslationLanguageHelper.buildAttemptKey(100L, 42, 0, "zh-cn", "poll"));
        assertNotEquals(base, TranslationLanguageHelper.buildAttemptKey(200L, 42, 0, "zh-cn", "text"));
    }

    @Test
    public void shouldShowManualTranslate_blocksPureRestrictedLanguageButAllowsMixedPosts() {
        List<String> restrictedZh = Arrays.asList("zh", "zh-cn", "zh-tw");

        // Pure Chinese stays suppressed (#156)
        assertFalse(TranslationLanguageHelper.shouldShowManualTranslate("zh", "這是一則純中文訊息，不應出現手動翻譯選單。", restrictedZh));
        assertFalse(TranslationLanguageHelper.shouldShowManualTranslate("zh-CN", "下載連結 https://example.com/release @niagramx_chat", restrictedZh));

        // Mixed-language release notes misclassified as Chinese still allow manual Translate (#152)
        assertTrue(TranslationLanguageHelper.hasTranslatableForeignScript(
            "zh",
            "Release v2.0 includes performance improvements and bug fixes.\n#更新 #軟體",
            restrictedZh
        ));
        assertTrue(TranslationLanguageHelper.shouldShowManualTranslate(
            "zh",
            "Release v2.0 includes performance improvements and bug fixes.\n#更新 #軟體",
            restrictedZh
        ));

        // Restricted English containing meaningful CJK content remains manually translatable
        List<String> restrictedEn = Collections.singletonList("en");
        assertTrue(TranslationLanguageHelper.shouldShowManualTranslate("en", "Note: 完整更新日誌與修復說明", restrictedEn));
        assertFalse(TranslationLanguageHelper.shouldShowManualTranslate("en", "Plain English release note without foreign script.", restrictedEn));

        // Unrestricted language is always eligible
        assertTrue(TranslationLanguageHelper.shouldShowManualTranslate("fr", "Bonjour", restrictedZh));
    }
}
