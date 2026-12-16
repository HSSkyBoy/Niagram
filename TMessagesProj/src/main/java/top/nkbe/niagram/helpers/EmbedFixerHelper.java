/*
 * This is the source code of Niagram for Android.
 * It is licensed under GNU GPL v2 or later.
 * You should have received a copy of the license in this archive (see LICENSE).
 */

package top.nkbe.niagram.helpers;

import android.text.Spanned;
import android.text.TextUtils;

import org.telegram.tgnet.TLRPC;
import org.telegram.ui.Components.TextStyleSpan;
import org.telegram.ui.Components.URLSpanReplacement;
import org.telegram.utils.code.highlight.CodeHighlighting;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import top.nkbe.niagram.config.NyaConfig;

public final class EmbedFixerHelper {

    private EmbedFixerHelper() {
    }

    public static final class PreviewFixerPlan {
        public final String originalUrl;
        public final String fixerUrl;

        public PreviewFixerPlan(String originalUrl, String fixerUrl) {
            this.originalUrl = originalUrl;
            this.fixerUrl = fixerUrl;
        }
    }

    public static boolean isEnabled() {
        return NyaConfig.INSTANCE.getEmbedFixerEnabled().Bool() && getEnabledPlatformFlags() != 0;
    }

    public static int getEnabledPlatformFlags() {
        int flags = 0;
        if (NyaConfig.INSTANCE.getEmbedFixerX().Bool()) {
            flags |= EmbedFixerCore.FLAG_X;
        }
        if (NyaConfig.INSTANCE.getEmbedFixerInstagram().Bool()) {
            flags |= EmbedFixerCore.FLAG_INSTAGRAM;
        }
        if (NyaConfig.INSTANCE.getEmbedFixerPixiv().Bool()) {
            flags |= EmbedFixerCore.FLAG_PIXIV;
        }
        if (NyaConfig.INSTANCE.getEmbedFixerReddit().Bool()) {
            flags |= EmbedFixerCore.FLAG_REDDIT;
        }
        return flags;
    }

    public static PreviewFixerPlan resolvePreviewFixer(ArrayList<CharSequence> urls, CharSequence composerText) {
        if (!isEnabled() || urls == null || urls.isEmpty()) {
            return null;
        }
        if (composerText != null && composerText.length() > 0 && composerText.charAt(0) == '/') {
            return null;
        }
        int flags = getEnabledPlatformFlags();
        if (flags == 0) {
            return null;
        }

        String nonCodeCorpus = (composerText != null && composerText.length() > 0)
                ? buildNonCodeComposerCorpus(composerText)
                : null;

        String firstUrl = null;
        for (int i = 0; i < urls.size(); i++) {
            CharSequence cs = urls.get(i);
            if (TextUtils.isEmpty(cs)) {
                continue;
            }
            String candidate = cs.toString();
            if (nonCodeCorpus == null || containsWholeUrlToken(nonCodeCorpus, candidate)) {
                firstUrl = candidate;
                break;
            }
        }
        if (TextUtils.isEmpty(firstUrl)) {
            return null;
        }

        String fixed = EmbedFixerCore.rewriteSingleUrl(firstUrl, flags);
        if (fixed != null && !fixed.equals(firstUrl)) {
            return new PreviewFixerPlan(firstUrl, fixed);
        }
        return null;
    }

    public static String resolveFastSendFixerUrl(String text, ArrayList<TLRPC.MessageEntity> entities) {
        if (!isEnabled() || TextUtils.isEmpty(text) || text.startsWith("/")) {
            return null;
        }
        int flags = getEnabledPlatformFlags();
        if (flags == 0) {
            return null;
        }

        List<EmbedFixerCore.Range> entityCodeRanges = collectEntityCodeRanges(entities);
        List<EmbedFixerCore.Range> allCodeRanges = combineCodeRanges(text, entityCodeRanges);

        EmbedFixerCore.UrlMatch plainMatch = EmbedFixerCore.findFirstNonCodeUrl(text, entityCodeRanges, true);

        TLRPC.TL_messageEntityTextUrl earliestTextUrl = null;
        if (entities != null) {
            for (TLRPC.MessageEntity entity : entities) {
                if (entity instanceof TLRPC.TL_messageEntityTextUrl
                        && !TextUtils.isEmpty(entity.url)
                        && !EmbedFixerCore.overlapsAny(entity.offset, entity.offset + entity.length, allCodeRanges)) {
                    if (earliestTextUrl == null || entity.offset < earliestTextUrl.offset) {
                        earliestTextUrl = (TLRPC.TL_messageEntityTextUrl) entity;
                    }
                }
            }
        }

        String targetUrl;
        if (plainMatch != null && earliestTextUrl != null) {
            targetUrl = plainMatch.start <= earliestTextUrl.offset ? plainMatch.url : earliestTextUrl.url;
        } else if (plainMatch != null) {
            targetUrl = plainMatch.url;
        } else if (earliestTextUrl != null) {
            targetUrl = earliestTextUrl.url;
        } else {
            return null;
        }

        if (TextUtils.isEmpty(targetUrl)) {
            return null;
        }
        String fixed = EmbedFixerCore.rewriteSingleUrl(targetUrl, flags);
        return (fixed != null && !fixed.equals(targetUrl)) ? fixed : null;
    }

    public static boolean isFixerEquivalentUrl(String originalUrl, String candidateFixerUrl) {
        return EmbedFixerCore.isFixerEquivalentUrl(originalUrl, candidateFixerUrl);
    }

    private static boolean containsWholeUrlToken(String corpus, String candidate) {
        int searchFrom = 0;
        int len = candidate.length();
        while (searchFrom <= corpus.length() - len) {
            int idx = corpus.indexOf(candidate, searchFrom);
            if (idx == -1) {
                return false;
            }
            int afterIdx = idx + len;
            boolean tailBoundaryOk = afterIdx >= corpus.length() || !isUrlBodyTailChar(corpus.charAt(afterIdx));
            if (tailBoundaryOk) {
                return true;
            }
            searchFrom = idx + 1;
        }
        return false;
    }

    private static boolean isUrlBodyTailChar(char c) {
        return (c >= 'a' && c <= 'z')
                || (c >= 'A' && c <= 'Z')
                || (c >= '0' && c <= '9')
                || c == '_' || c == '/' || c == '?' || c == '#' || c == '&' || c == '=' || c == '-';
    }

    private static List<EmbedFixerCore.Range> collectEntityCodeRanges(ArrayList<TLRPC.MessageEntity> entities) {
        if (entities == null || entities.isEmpty()) {
            return Collections.emptyList();
        }
        ArrayList<EmbedFixerCore.Range> ranges = null;
        for (TLRPC.MessageEntity entity : entities) {
            if (entity instanceof TLRPC.TL_messageEntityCode || entity instanceof TLRPC.TL_messageEntityPre) {
                if (ranges == null) {
                    ranges = new ArrayList<>();
                }
                ranges.add(new EmbedFixerCore.Range(entity.offset, entity.offset + entity.length));
            }
        }
        return ranges == null ? Collections.emptyList() : ranges;
    }

    private static List<EmbedFixerCore.Range> collectComposerCodeRanges(CharSequence composerText) {
        if (!(composerText instanceof Spanned spanned)) {
            return Collections.emptyList();
        }
        ArrayList<EmbedFixerCore.Range> ranges = null;
        TextStyleSpan[] styleSpans = spanned.getSpans(0, spanned.length(), TextStyleSpan.class);
        if (styleSpans != null) {
            for (TextStyleSpan span : styleSpans) {
                if (span != null && span.isMono()) {
                    if (ranges == null) {
                        ranges = new ArrayList<>();
                    }
                    ranges.add(new EmbedFixerCore.Range(spanned.getSpanStart(span), spanned.getSpanEnd(span)));
                }
            }
        }
        CodeHighlighting.Span[] highlightSpans = spanned.getSpans(0, spanned.length(), CodeHighlighting.Span.class);
        if (highlightSpans != null) {
            for (CodeHighlighting.Span span : highlightSpans) {
                if (span != null) {
                    if (ranges == null) {
                        ranges = new ArrayList<>();
                    }
                    ranges.add(new EmbedFixerCore.Range(spanned.getSpanStart(span), spanned.getSpanEnd(span)));
                }
            }
        }
        return ranges == null ? Collections.emptyList() : ranges;
    }

    private static List<EmbedFixerCore.Range> combineCodeRanges(String text, List<EmbedFixerCore.Range> spanRanges) {
        List<EmbedFixerCore.Range> backticks = EmbedFixerCore.findBacktickCodeRanges(text);
        if (spanRanges.isEmpty()) {
            return backticks;
        }
        if (backticks.isEmpty()) {
            return spanRanges;
        }
        ArrayList<EmbedFixerCore.Range> combined = new ArrayList<>(spanRanges.size() + backticks.size());
        combined.addAll(spanRanges);
        combined.addAll(backticks);
        return combined;
    }

    private static String buildNonCodeComposerCorpus(CharSequence composerText) {
        String str = composerText.toString();
        List<EmbedFixerCore.Range> allExcluded = combineCodeRanges(str, collectComposerCodeRanges(composerText));
        StringBuilder sb = new StringBuilder(str.length());
        if (allExcluded.isEmpty()) {
            sb.append(str);
        } else {
            char[] chars = str.toCharArray();
            for (EmbedFixerCore.Range r : allExcluded) {
                int s = Math.max(0, r.start);
                int e = Math.min(chars.length, r.end);
                for (int i = s; i < e; i++) {
                    chars[i] = ' ';
                }
            }
            sb.append(chars);
        }
        if (composerText instanceof Spanned spanned) {
            URLSpanReplacement[] spans = spanned.getSpans(0, spanned.length(), URLSpanReplacement.class);
            if (spans != null) {
                for (URLSpanReplacement span : spans) {
                    int start = spanned.getSpanStart(span);
                    int end = spanned.getSpanEnd(span);
                    if (!EmbedFixerCore.overlapsAny(start, end, allExcluded) && !TextUtils.isEmpty(span.getURL())) {
                        sb.append(' ').append(span.getURL());
                    }
                }
            }
        }
        return sb.toString();
    }
}
