/*
 * This is the source code of Niagram for Android.
 * It is licensed under GNU GPL v2 or later.
 * You should have received a copy of the license in this archive (see LICENSE).
 */

package top.nkbe.niagram.helpers;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure Java URL preview-fixer engine for classic social platforms.
 */
public final class EmbedFixerCore {

    public static final int FLAG_X = 1 << 0;
    public static final int FLAG_INSTAGRAM = 1 << 1;
    public static final int FLAG_PIXIV = 1 << 2;
    public static final int FLAG_REDDIT = 1 << 3;

    public static final int DEFAULT_PLATFORM_FLAGS = FLAG_X | FLAG_INSTAGRAM | FLAG_PIXIV;
    public static final int ALL_PLATFORM_FLAGS = FLAG_X | FLAG_INSTAGRAM | FLAG_PIXIV | FLAG_REDDIT;

    private static final String CJK_BOUNDARY = "\\u3000-\\u303F\\uFF00-\\uFFEF\\u4E00-\\u9FFF\\u3040-\\u30FF\\uAC00-\\uD7AF";

    private static final Pattern X_PATH_PATTERN = Pattern.compile(
            "^/(?:i/(?:web/)?status|[^/]+/(?:status|statuses|article))/\\d+(?:/.*)?$",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern INSTAGRAM_PATH_PATTERN = Pattern.compile(
            "^/(?:(?:[^/?#]+/)?(?:p|reel|reels|tv)/[^/?#]+|stories/[^/?#]+/\\d+|share/[^/?#]+)(?:/.*)?$",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern PIXIV_ARTWORK_PATH_PATTERN = Pattern.compile(
            "^/(?:[a-z]{2}/)?artworks/\\d+(?:/.*)?$",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern PIXIV_MEMBER_ILLUST_PATH_PATTERN = Pattern.compile(
            "^/member_illust\\.php$",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern PIXIV_ILLUST_ID_QUERY_PATTERN = Pattern.compile(
            "(?:^|&)illust_id=[^&#]+",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern REDDIT_PATH_PATTERN = Pattern.compile(
            "^/(?:(?:r|u|user)/[^/?#]+/(?:comments/[^/?#]+|s/[^/?#]+)|comments/[^/?#]+|gallery/[^/?#]+)(?:/.*)?$",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern TEXT_URL_PATTERN = Pattern.compile(
            "(?i)https?://[^\\s<>\"'" + CJK_BOUNDARY + "]+"
                    + "|(?<![A-Za-z0-9._%+/@:/?&=-])(?:[A-Za-z0-9-]+\\.)+[A-Za-z]{2,24}(?![A-Za-z0-9_])(?:[:/?#][^\\s<>\"'" + CJK_BOUNDARY + "]*)?"
    );

    private static final Set<String> WEB_TLDS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "com", "net", "org", "io", "co", "me", "tv", "gg", "ai", "app", "dev", "top", "xyz",
            "info", "biz", "cc", "cn", "tw", "jp", "kr", "hk", "uk", "de", "fr", "ru", "es",
            "it", "nl", "pl", "br", "au", "ca", "in", "eu", "us", "edu", "gov", "mil", "pro",
            "site", "online", "link", "live", "news", "blog", "wiki", "moe", "ly", "be", "to",
            "sh", "so", "fm", "im", "ch", "se", "at", "sg", "id", "vn", "th", "my", "ph", "tr",
            "ir", "ua", "cz", "fi", "no", "dk", "pt", "mx", "ar", "cl", "za", "nz", "il", "ae",
            "sa", "page", "cloud", "tech", "space", "store", "shop", "club", "fun", "vip", "icu",
            "one", "run", "chat", "bot", "art", "red", "blue", "lol", "wtf"
    )));

    private static final Map<String, PlatformRule> HOST_TO_PLATFORM;

    static {
        Map<String, PlatformRule> map = new HashMap<>();

        PlatformRule xRule = new PlatformRule(FLAG_X, "fxtwitter.com", (path, query) ->
                X_PATH_PATTERN.matcher(path).matches()
        );
        for (String h : new String[]{"x.com", "www.x.com", "mobile.x.com", "twitter.com", "www.twitter.com", "mobile.twitter.com"}) {
            map.put(h, xRule);
        }

        PlatformRule igRule = new PlatformRule(FLAG_INSTAGRAM, "oginstagram.com", (path, query) ->
                INSTAGRAM_PATH_PATTERN.matcher(path).matches()
        );
        for (String h : new String[]{"instagram.com", "www.instagram.com", "m.instagram.com"}) {
            map.put(h, igRule);
        }

        PlatformRule pixivRule = new PlatformRule(FLAG_PIXIV, "phixiv.net", (path, query) ->
                PIXIV_ARTWORK_PATH_PATTERN.matcher(path).matches()
                        || (PIXIV_MEMBER_ILLUST_PATH_PATTERN.matcher(path).matches()
                        && query != null && PIXIV_ILLUST_ID_QUERY_PATTERN.matcher(query).find())
        );
        for (String h : new String[]{"pixiv.net", "www.pixiv.net"}) {
            map.put(h, pixivRule);
        }

        PlatformRule redditRule = new PlatformRule(FLAG_REDDIT, "vxreddit.com", (path, query) ->
                REDDIT_PATH_PATTERN.matcher(path).matches()
        );
        for (String h : new String[]{"reddit.com", "www.reddit.com", "old.reddit.com", "new.reddit.com", "np.reddit.com", "m.reddit.com"}) {
            map.put(h, redditRule);
        }

        HOST_TO_PLATFORM = Collections.unmodifiableMap(map);
    }

    private EmbedFixerCore() {
    }

    private interface PathMatcher {
        boolean matches(String path, String query);
    }

    private static final class PlatformRule {
        final int flag;
        final String targetHost;
        final PathMatcher pathMatcher;

        PlatformRule(int flag, String targetHost, PathMatcher pathMatcher) {
            this.flag = flag;
            this.targetHost = targetHost;
            this.pathMatcher = pathMatcher;
        }
    }

    public static final class Range {
        public final int start;
        public final int end;

        public Range(int start, int end) {
            this.start = start;
            this.end = end;
        }
    }

    public static final class UrlMatch {
        public final int start;
        public final int end;
        public final String url;

        public UrlMatch(int start, int end, String url) {
            this.start = start;
            this.end = end;
            this.url = url;
        }
    }

    private static final class ParsedUrl {
        final String host;
        final int explicitPort;
        final int effectivePort;
        final String normalizedPath;
        final String query;

        ParsedUrl(String host, int explicitPort, int effectivePort, String normalizedPath, String query) {
            this.host = host;
            this.explicitPort = explicitPort;
            this.effectivePort = effectivePort;
            this.normalizedPath = normalizedPath;
            this.query = query;
        }
    }

    public static String rewriteSingleUrl(String url, int enabledFlags) {
        if (url == null || url.isEmpty() || enabledFlags == 0) {
            return url;
        }
        int trimStart = 0;
        int trimEnd = url.length();
        while (trimStart < trimEnd && Character.isWhitespace(url.charAt(trimStart))) {
            trimStart++;
        }
        while (trimEnd > trimStart && Character.isWhitespace(url.charAt(trimEnd - 1))) {
            trimEnd--;
        }
        if (trimStart >= trimEnd) {
            return url;
        }

        int schemeLen = matchSchemeLength(url, trimStart, trimEnd);
        int authStart = trimStart + schemeLen;
        if (authStart >= trimEnd) {
            return url;
        }

        int authEnd = authStart;
        while (authEnd < trimEnd) {
            char c = url.charAt(authEnd);
            if (c == '/' || c == '?' || c == '#') {
                break;
            }
            if (c == '@' || c == ':') {
                return url;
            }
            authEnd++;
        }
        if (authEnd <= authStart) {
            return url;
        }

        String hostLower = url.substring(authStart, authEnd).toLowerCase(Locale.ROOT);
        PlatformRule rule = HOST_TO_PLATFORM.get(hostLower);
        if (rule == null || (rule.flag & enabledFlags) == 0) {
            return url;
        }

        int suffixStart = authEnd;
        int fragPos = indexOfChar(url, '#', suffixStart, trimEnd);
        int beforeFragEnd = fragPos != -1 ? fragPos : trimEnd;
        int queryPos = indexOfChar(url, '?', suffixStart, beforeFragEnd);
        int pathEnd = queryPos != -1 ? queryPos : beforeFragEnd;

        String path = pathEnd > suffixStart ? url.substring(suffixStart, pathEnd) : "";
        String query = (queryPos != -1 && queryPos + 1 < beforeFragEnd) ? url.substring(queryPos + 1, beforeFragEnd) : "";
        if (!rule.pathMatcher.matches(path, query)) {
            return url;
        }

        String scheme = schemeLen > 0
                ? url.substring(trimStart, trimStart + schemeLen).toLowerCase(Locale.ROOT)
                : "https://";
        return scheme + rule.targetHost + url.substring(authEnd, trimEnd);
    }

    public static UrlMatch findFirstNonCodeUrl(
            String text,
            List<Range> excludedRanges,
            boolean skipMarkdownBackticks
    ) {
        if (text == null || text.isEmpty() || text.startsWith("/")) {
            return null;
        }
        List<Range> allExcluded = collectExcludedRanges(text, excludedRanges, skipMarkdownBackticks);
        Matcher matcher = TEXT_URL_PATTERN.matcher(text);
        while (matcher.find()) {
            int urlStart = matcher.start();
            if (urlStart > 0 && text.charAt(urlStart - 1) == '@') {
                continue;
            }
            int urlEnd = trimUrlEnd(text, urlStart, matcher.end());
            if (urlEnd <= urlStart) {
                continue;
            }
            if (overlapsAny(urlStart, urlEnd, allExcluded)) {
                continue;
            }
            int schemeLen = matchSchemeLength(text, urlStart, urlEnd);
            if (schemeLen == 0) {
                String bareHost = extractAuthority(text, urlStart, urlEnd);
                if (bareHost == null || !hasAllowedWebTld(bareHost)) {
                    continue;
                }
            }
            return new UrlMatch(urlStart, urlEnd, text.substring(urlStart, urlEnd));
        }
        return null;
    }

    public static String resolveFirstFixerUrl(
            String text,
            int enabledFlags,
            List<Range> excludedRanges,
            boolean skipMarkdownBackticks
    ) {
        if (enabledFlags == 0) {
            return null;
        }
        UrlMatch match = findFirstNonCodeUrl(text, excludedRanges, skipMarkdownBackticks);
        if (match == null) {
            return null;
        }
        String fixed = rewriteSingleUrl(match.url, enabledFlags);
        return !fixed.equals(match.url) ? fixed : null;
    }

    public static boolean isFixerEquivalentUrl(String originalUrl, String candidateFixerUrl) {
        if (originalUrl == null || candidateFixerUrl == null
                || originalUrl.isEmpty() || candidateFixerUrl.isEmpty()) {
            return false;
        }
        String rewritten = rewriteSingleUrl(originalUrl, ALL_PLATFORM_FLAGS);
        if (rewritten == null || rewritten.equals(originalUrl)) {
            return false;
        }
        ParsedUrl fixed = parseHttpUrl(rewritten);
        ParsedUrl candidate = parseHttpUrl(candidateFixerUrl);
        if (fixed == null || candidate == null) {
            return false;
        }
        if (!fixed.host.equalsIgnoreCase(candidate.host)) {
            return false;
        }
        if ((fixed.explicitPort != -1 || candidate.explicitPort != -1)
                && fixed.effectivePort != candidate.effectivePort) {
            return false;
        }
        if (!fixed.normalizedPath.equals(candidate.normalizedPath)) {
            return false;
        }
        if (!candidate.query.isEmpty()) {
            return fixed.query.equals(candidate.query);
        }
        return !"/member_illust.php/".equalsIgnoreCase(fixed.normalizedPath);
    }

    public static List<Range> findBacktickCodeRanges(String text) {
        if (text == null || text.isEmpty()) {
            return Collections.emptyList();
        }
        List<Range> ranges = null;
        int n = text.length();
        int i = 0;
        while (i < n) {
            if (text.startsWith("```", i)) {
                int close = text.indexOf("```", i + 3);
                if (close != -1) {
                    if (ranges == null) {
                        ranges = new ArrayList<>();
                    }
                    ranges.add(new Range(i, close + 3));
                    i = close + 3;
                } else {
                    i += 3;
                }
            } else if (text.charAt(i) == '`') {
                int lineEnd = i + 1;
                while (lineEnd < n && text.charAt(lineEnd) != '\n' && text.charAt(lineEnd) != '\r') {
                    lineEnd++;
                }
                int close = text.indexOf('`', i + 1);
                if (close != -1 && close < lineEnd) {
                    if (close > i + 1) {
                        if (ranges == null) {
                            ranges = new ArrayList<>();
                        }
                        ranges.add(new Range(i, close + 1));
                    }
                    i = close + 1;
                } else {
                    i++;
                }
            } else {
                i++;
            }
        }
        return ranges == null ? Collections.emptyList() : ranges;
    }

    public static boolean overlapsAny(int start, int end, List<Range> ranges) {
        if (ranges == null || ranges.isEmpty()) {
            return false;
        }
        for (Range r : ranges) {
            if (r != null && start < r.end && end > r.start) {
                return true;
            }
        }
        return false;
    }

    private static List<Range> collectExcludedRanges(String text, List<Range> excludedRanges, boolean skipMarkdownBackticks) {
        List<Range> backticks = skipMarkdownBackticks ? findBacktickCodeRanges(text) : Collections.emptyList();
        boolean hasExplicit = excludedRanges != null && !excludedRanges.isEmpty();
        if (!hasExplicit && backticks.isEmpty()) {
            return Collections.emptyList();
        }
        if (!hasExplicit) {
            return backticks;
        }
        if (backticks.isEmpty()) {
            return excludedRanges;
        }
        List<Range> combined = new ArrayList<>(excludedRanges.size() + backticks.size());
        combined.addAll(excludedRanges);
        combined.addAll(backticks);
        return combined;
    }

    private static int matchSchemeLength(String text, int start, int end) {
        if (end - start >= 8 && text.regionMatches(true, start, "https://", 0, 8)) {
            return 8;
        }
        if (end - start >= 7 && text.regionMatches(true, start, "http://", 0, 7)) {
            return 7;
        }
        return 0;
    }

    private static String extractAuthority(String text, int start, int end) {
        int authEnd = start;
        while (authEnd < end) {
            char c = text.charAt(authEnd);
            if (c == '/' || c == '?' || c == '#') {
                break;
            }
            if (c == '@' || c == ':') {
                break;
            }
            authEnd++;
        }
        return authEnd > start ? text.substring(start, authEnd) : null;
    }

    private static boolean hasAllowedWebTld(String host) {
        int lastDot = host.lastIndexOf('.');
        if (lastDot <= 0 || lastDot >= host.length() - 1) {
            return false;
        }
        String tld = host.substring(lastDot + 1).toLowerCase(Locale.ROOT);
        return WEB_TLDS.contains(tld);
    }

    private static ParsedUrl parseHttpUrl(String rawUrl) {
        String s = rawUrl.trim();
        int len = s.length();
        if (len == 0) {
            return null;
        }
        int schemeLen = matchSchemeLength(s, 0, len);
        String scheme;
        if (schemeLen == 8) {
            scheme = "https";
        } else if (schemeLen == 7) {
            scheme = "http";
        } else {
            return null;
        }

        int authStart = schemeLen;
        int authEnd = authStart;
        while (authEnd < len) {
            char c = s.charAt(authEnd);
            if (c == '/' || c == '?' || c == '#') {
                break;
            }
            authEnd++;
        }
        if (authEnd <= authStart) {
            return null;
        }
        String authority = s.substring(authStart, authEnd);
        int atPos = authority.lastIndexOf('@');
        if (atPos != -1) {
            authority = authority.substring(atPos + 1);
        }
        String host;
        int explicitPort = -1;
        int port = "https".equals(scheme) ? 443 : 80;
        int colonPos = authority.indexOf(':');
        if (colonPos != -1) {
            host = authority.substring(0, colonPos);
            String portStr = authority.substring(colonPos + 1);
            if (portStr.isEmpty()) {
                return null;
            }
            try {
                explicitPort = Integer.parseInt(portStr);
                port = explicitPort;
            } catch (NumberFormatException e) {
                return null;
            }
        } else {
            host = authority;
        }
        if (host.isEmpty()) {
            return null;
        }

        int fragPos = indexOfChar(s, '#', authEnd, len);
        int beforeFrag = fragPos != -1 ? fragPos : len;
        int queryPos = indexOfChar(s, '?', authEnd, beforeFrag);
        int pathEnd = queryPos != -1 ? queryPos : beforeFrag;
        String path = pathEnd > authEnd ? s.substring(authEnd, pathEnd) : "";
        String normalizedPath = normalizePath(path);
        String query = (queryPos != -1 && queryPos + 1 < beforeFrag)
                ? s.substring(queryPos + 1, beforeFrag)
                : "";
        return new ParsedUrl(host, explicitPort, port, normalizedPath, query);
    }

    private static String normalizePath(String path) {
        if (path == null || path.isEmpty()) {
            return "/";
        }
        return path.endsWith("/") ? path : path + "/";
    }

    private static int indexOfChar(String text, char target, int from, int to) {
        for (int i = from; i < to; i++) {
            if (text.charAt(i) == target) {
                return i;
            }
        }
        return -1;
    }

    private static int trimUrlEnd(String text, int start, int end) {
        while (end > start) {
            char c = text.charAt(end - 1);
            if (c == '.' || c == ',' || c == ';' || c == ':' || c == '!' || c == '?'
                    || c == '\'' || c == '"'
                    || c == '）' || c == '】' || c == '」' || c == '』' || c == '》' || c == '。' || c == '、') {
                end--;
                continue;
            }
            if (c == ')' || c == ']' || c == '}' || c == '>') {
                char open = c == ')' ? '(' : c == ']' ? '[' : c == '}' ? '{' : '<';
                if (countChar(text, start, end, c) > countChar(text, start, end, open)) {
                    end--;
                    continue;
                }
            }
            break;
        }
        return end;
    }

    private static int countChar(String text, int start, int end, char target) {
        int count = 0;
        for (int i = start; i < end; i++) {
            if (text.charAt(i) == target) {
                count++;
            }
        }
        return count;
    }
}
