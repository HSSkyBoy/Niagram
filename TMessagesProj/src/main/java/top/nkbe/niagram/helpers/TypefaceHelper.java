package top.nkbe.niagram.helpers;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.Build;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.LeadingMarginSpan;

import androidx.annotation.RequiresApi;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.UserConfig;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.TypefaceSpan;

import java.util.List;

import top.nkbe.niagram.config.NyaConfig;

public class TypefaceHelper {

    private static final String TEST_TEXT;
    private static final int CANVAS_SIZE = 40;
    private static final Paint PAINT = new Paint() {{
        setTextSize(20);
        setAntiAlias(false);
        setSubpixelText(false);
        setFakeBoldText(false);
    }};

    private static Boolean mediumWeightSupported = null;
    private static Boolean italicSupported = null;

    static {
        var lang = LocaleController.getInstance().getCurrentLocale().getLanguage();
        if (List.of("zh", "ja", "ko").contains(lang)) {
            TEST_TEXT = "你好";
        } else if (List.of("ar", "fa").contains(lang)) {
            TEST_TEXT = "مرحبا";
        } else if ("iw".equals(lang)) {
            TEST_TEXT = "שלום";
        } else if ("th".equals(lang)) {
            TEST_TEXT = "สวัสดี";
        } else if ("hi".equals(lang)) {
            TEST_TEXT = "नमस्ते";
        } else if (List.of("ru", "uk", "ky", "be", "sr").contains(lang)) {
            TEST_TEXT = "Привет";
        } else {
            TEST_TEXT = "R";
        }
    }

    public static Typeface createTypeface(String assetPath) {
        Typeface custom = getCustomTypefaceByPath(assetPath);
        if (custom != null) {
            return custom;
        }
        if (!NyaConfig.typeface.Bool()) {
            if (NyaConfig.disableBoldFont.Bool() && (assetPath.contains("medium") || assetPath.contains("bold"))) {
                return Typeface.DEFAULT;
            }
            return createTypefaceFromAsset(assetPath);
        }
        return switch (assetPath) {
            case AndroidUtilities.TYPEFACE_ROBOTO_MEDIUM -> {
                if (NyaConfig.disableBoldFont.Bool()) {
                    yield Typeface.DEFAULT;
                }
                if (NyaConfig.forceFontWeightFallback.Bool()) {
                    yield createTypeface(700, false);
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    yield Typeface.create(Typeface.DEFAULT, 700, false);
                }
                yield isMediumWeightSupported() ? Typeface.create("sans-serif-medium", Typeface.NORMAL) : Typeface.create("sans-serif", Typeface.BOLD);
            }
            case AndroidUtilities.TYPEFACE_ROBOTO_MEDIUM_ITALIC -> {
                if (NyaConfig.disableBoldFont.Bool()) {
                    yield Build.VERSION.SDK_INT >= Build.VERSION_CODES.P ? Typeface.create(Typeface.DEFAULT, 400, true) : Typeface.create("sans-serif", Typeface.ITALIC);
                }
                if (NyaConfig.forceFontWeightFallback.Bool()) {
                    yield createTypeface(700, true);
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    yield Typeface.create(Typeface.DEFAULT, 700, true);
                }
                yield isMediumWeightSupported() ? Typeface.create("sans-serif-medium", Typeface.ITALIC) : Typeface.create("sans-serif", Typeface.BOLD_ITALIC);
            }
            case AndroidUtilities.TYPEFACE_RCONDENSED_BOLD ->
                    NyaConfig.disableBoldFont.Bool() ? Typeface.create("sans-serif-condensed", Typeface.NORMAL) : Typeface.create("sans-serif-condensed", Typeface.BOLD);
            case AndroidUtilities.TYPEFACE_ROBOTO_EXTRA_BOLD ->
                    NyaConfig.disableBoldFont.Bool() ? Typeface.DEFAULT : createTypeface(800, false);
            case AndroidUtilities.TYPEFACE_RITALIC ->
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.P ? Typeface.create(Typeface.SANS_SERIF, 400, true) : Typeface.create("sans-serif", Typeface.ITALIC);
            case AndroidUtilities.TYPEFACE_ROBOTO_MONO ->
                    Typeface.MONOSPACE;
            default -> {
                if (assetPath != null && (assetPath.contains("medium") || assetPath.contains("bold"))) {
                    if (NyaConfig.disableBoldFont.Bool()) {
                        yield Typeface.DEFAULT;
                    }
                    yield Build.VERSION.SDK_INT >= Build.VERSION_CODES.P ? Typeface.create(Typeface.DEFAULT, 700, false) : Typeface.create("sans-serif", Typeface.BOLD);
                } else if (assetPath != null && assetPath.contains("italic")) {
                    yield Build.VERSION.SDK_INT >= Build.VERSION_CODES.P ? Typeface.create(Typeface.DEFAULT, 400, true) : Typeface.create("sans-serif", Typeface.ITALIC);
                }
                yield Typeface.DEFAULT;
            }
        };
    }

    private static Typeface getCustomTypefaceByPath(String assetPath) {
        if (assetPath == null) return FontHelper.getCustomTypeface(FontHelper.CATEGORY_REGULAR);
        if (assetPath.equals(AndroidUtilities.TYPEFACE_ROBOTO_MONO)) {
            Typeface tf = FontHelper.getCustomTypeface(FontHelper.CATEGORY_MONO);
            if (tf != null) return tf;
        } else if (assetPath.contains("italic")) {
            Typeface tf = FontHelper.getCustomTypeface(FontHelper.CATEGORY_ITALIC);
            if (tf != null) return tf;
            Typeface reg = FontHelper.getCustomTypeface(FontHelper.CATEGORY_REGULAR);
            if (reg != null) return Typeface.create(reg, Typeface.ITALIC);
        } else if (assetPath.contains("medium") || assetPath.contains("bold") || assetPath.contains("num")) {
            if (NyaConfig.disableBoldFont.Bool()) {
                Typeface reg = FontHelper.getCustomTypeface(FontHelper.CATEGORY_REGULAR);
                if (reg != null) return reg;
                return Typeface.DEFAULT;
            }
            Typeface tf = FontHelper.getCustomTypeface(FontHelper.CATEGORY_BOLD);
            if (tf != null) return tf;
            Typeface reg = FontHelper.getCustomTypeface(FontHelper.CATEGORY_REGULAR);
            if (reg != null) return Typeface.create(reg, Typeface.BOLD);
        } else {
            Typeface tf = FontHelper.getCustomTypeface(FontHelper.CATEGORY_REGULAR);
            if (tf != null) return tf;
        }
        return null;
    }

    public static Typeface getRegularTypeface() {
        Typeface custom = FontHelper.getCustomTypeface(FontHelper.CATEGORY_REGULAR);
        if (custom != null) {
            return custom;
        }
        if (NyaConfig.typeface.Bool()) {
            return Typeface.DEFAULT;
        }
        return null;
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private static final class Api26TypefaceHelper {
        static Typeface create(String assetPath) {
            Typeface.Builder builder = new Typeface.Builder(ApplicationLoader.applicationContext.getAssets(), assetPath);
            if (assetPath.contains("rextrabold")) {
                builder.setWeight(800);
            }
            if (assetPath.contains("medium") || assetPath.contains("rbold")) {
                builder.setWeight(700);
            }
            if (assetPath.contains("italic")) {
                builder.setItalic(true);
            }
            return builder.build();
        }
    }

    public static Typeface createTypefaceFromAsset(String assetPath) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            // Typeface.Builder is API 26+. The asset file itself already carries its weight/style.
            return Typeface.createFromAsset(ApplicationLoader.applicationContext.getAssets(), assetPath);
        }
        try {
            Typeface typeface = Api26TypefaceHelper.create(assetPath);
            if (typeface != null) {
                return typeface;
            }
        } catch (NoClassDefFoundError | Exception e) {
            FileLog.e(e);
        }
        return Typeface.createFromAsset(ApplicationLoader.applicationContext.getAssets(), assetPath);
    }

    public static boolean isMediumWeightSupported() {
        if (mediumWeightSupported == null) {
            mediumWeightSupported = testTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            FileLog.d("mediumWeightSupported = " + mediumWeightSupported);
        }
        return mediumWeightSupported;
    }

    public static boolean isItalicSupported() {
        if (italicSupported == null) {
            italicSupported = testTypeface(Typeface.create("sans-serif", Typeface.ITALIC));
            FileLog.d("italicSupported = " + italicSupported);
        }
        return italicSupported;
    }

    private static boolean testTypeface(Typeface typeface) {
        Canvas canvas = new Canvas();

        Bitmap bitmap1 = Bitmap.createBitmap(CANVAS_SIZE * 2, CANVAS_SIZE, Bitmap.Config.ARGB_8888);
        canvas.setBitmap(bitmap1);
        PAINT.setTypeface(null);
        canvas.drawText(TEST_TEXT, 0, CANVAS_SIZE, PAINT);

        Bitmap bitmap2 = Bitmap.createBitmap(CANVAS_SIZE * 2, CANVAS_SIZE, Bitmap.Config.ARGB_8888);
        canvas.setBitmap(bitmap2);
        PAINT.setTypeface(typeface);
        canvas.drawText(TEST_TEXT, 0, CANVAS_SIZE, PAINT);

        boolean supported = !bitmap1.sameAs(bitmap2);
        AndroidUtilities.recycleBitmaps(List.of(bitmap1, bitmap2));
        return supported;
    }

    public static Typeface createTypeface(int weight, boolean italic) {
        if (NyaConfig.disableBoldFont.Bool() && weight >= 600) {
            weight = 400;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            return Typeface.create(null, weight, italic);
        }
        if (weight == 700) {
            return Typeface.create("sans-serif", italic ? Typeface.BOLD_ITALIC : Typeface.BOLD);
        }
        var family = switch (weight) {
            case 800 -> "sans-serif-black";
            case 500 -> "sans-serif-medium";
            default -> "sans-serif";
        };
        return Typeface.create(family, italic ? Typeface.ITALIC : Typeface.NORMAL);
    }

    public static boolean isCustomTitleEnabled() {
        return NyaConfig.INSTANCE.getCustomTitleUserName().Bool() || !TextUtils.isEmpty(NyaConfig.INSTANCE.getCustomTitle().String());
    }

    public static SpannableStringBuilder getTitleText(int currentAccount) {
        String title = NyaConfig.INSTANCE.getCustomTitle().String();
        if (NyaConfig.INSTANCE.getCustomTitleUserName().Bool()) {
            TLRPC.User self = UserConfig.getInstance(currentAccount).getCurrentUser();
            if (self != null && self.first_name != null) {
                title = self.first_name;
            }
        }
        var builder = new SpannableStringBuilder(title);
        builder.setSpan(new LeadingMarginSpan.Standard(dp(2), 0), 0, builder.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        Typeface titleTypeface = NyaConfig.disableBoldFont.Bool() ? createTypeface(400, false) : (NyaConfig.typeface.Bool() && NyaConfig.forceFontWeightFallback.Bool() ? createTypeface(700, false) : createTypeface(600, false));
        builder.setSpan(new TypefaceSpan(titleTypeface, 0, Theme.key_telegram_color_dialogsLogo, null), 0, builder.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return builder;
    }

}
