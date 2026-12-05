package org.telegram.localization;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.util.Locale;

public class LocalizationUtilsTest {

    @Test
    public void getLocalizationAsset_resolvesAllBundledNonEnglishLocales() {
        assertEquals("localization_ar.bin", LocalizationUtils.getLocalizationAsset(new Locale("ar")));
        assertEquals("localization_de.bin", LocalizationUtils.getLocalizationAsset(new Locale("de")));
        assertEquals("localization_es.bin", LocalizationUtils.getLocalizationAsset(new Locale("es")));
        assertEquals("localization_es_es.bin", LocalizationUtils.getLocalizationAsset(new Locale("es", "ES")));
        assertEquals("localization_es.bin", LocalizationUtils.getLocalizationAsset(new Locale("es", "MX")));
        assertEquals("localization_fa_ir.bin", LocalizationUtils.getLocalizationAsset(new Locale("fa")));
        assertEquals("localization_fa_ir.bin", LocalizationUtils.getLocalizationAsset(new Locale("fa", "IR")));
        assertEquals("localization_fr.bin", LocalizationUtils.getLocalizationAsset(new Locale("fr")));
        assertEquals("localization_in_id.bin", LocalizationUtils.getLocalizationAsset(new Locale("id")));
        assertEquals("localization_in_id.bin", LocalizationUtils.getLocalizationAsset(new Locale("in")));
        assertEquals("localization_in_id.bin", LocalizationUtils.getLocalizationAsset(new Locale("id", "ID")));
        assertEquals("localization_in_id.bin", LocalizationUtils.getLocalizationAsset(new Locale("in", "ID")));
        assertEquals("localization_it.bin", LocalizationUtils.getLocalizationAsset(new Locale("it")));
        assertEquals("localization_it_it.bin", LocalizationUtils.getLocalizationAsset(new Locale("it", "IT")));
        assertEquals("localization_ja.bin", LocalizationUtils.getLocalizationAsset(new Locale("ja")));
        assertEquals("localization_ko.bin", LocalizationUtils.getLocalizationAsset(new Locale("ko")));
        assertEquals("localization_nl.bin", LocalizationUtils.getLocalizationAsset(new Locale("nl")));
        assertEquals("localization_pl_pl.bin", LocalizationUtils.getLocalizationAsset(new Locale("pl")));
        assertEquals("localization_pl_pl.bin", LocalizationUtils.getLocalizationAsset(new Locale("pl", "PL")));
        assertEquals("localization_pt_br.bin", LocalizationUtils.getLocalizationAsset(new Locale("pt", "BR")));
        assertEquals("localization_pt_br.bin", LocalizationUtils.getLocalizationAsset(new Locale("pt")));
        assertEquals("localization_ru.bin", LocalizationUtils.getLocalizationAsset(new Locale("ru")));
        assertEquals("localization_tr_tr.bin", LocalizationUtils.getLocalizationAsset(new Locale("tr")));
        assertEquals("localization_tr_tr.bin", LocalizationUtils.getLocalizationAsset(new Locale("tr", "TR")));
        assertEquals("localization_uk.bin", LocalizationUtils.getLocalizationAsset(new Locale("uk")));
        assertEquals("localization_vi_vn.bin", LocalizationUtils.getLocalizationAsset(new Locale("vi")));
        assertEquals("localization_vi_vn.bin", LocalizationUtils.getLocalizationAsset(new Locale("vi", "VN")));
    }

    @Test
    public void getLocalizationAsset_preservesEnglishChineseAndNullFallbacks() {
        assertEquals(LocalizationUtils.DEFAULT_LOCALIZATION, LocalizationUtils.getLocalizationAsset(Locale.ENGLISH));
        assertEquals(LocalizationUtils.DEFAULT_LOCALIZATION, LocalizationUtils.getLocalizationAsset(Locale.UK));
        assertEquals("localization_zh_cn.bin", LocalizationUtils.getLocalizationAsset(Locale.SIMPLIFIED_CHINESE));
        assertEquals("localization_zh_cn.bin", LocalizationUtils.getLocalizationAsset(Locale.forLanguageTag("zh-Hans")));
        assertEquals("localization_zh_tw.bin", LocalizationUtils.getLocalizationAsset(Locale.TRADITIONAL_CHINESE));
        assertEquals("localization_zh_tw.bin", LocalizationUtils.getLocalizationAsset(Locale.forLanguageTag("zh-HK")));
        assertEquals("localization_zh_tw.bin", LocalizationUtils.getLocalizationAsset(Locale.forLanguageTag("zh-Hant-TW")));
        assertNull(LocalizationUtils.getLocalizationAsset(new Locale("cs")));
        assertNull(LocalizationUtils.getLocalizationAsset(null));
    }
}
