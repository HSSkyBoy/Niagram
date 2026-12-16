package top.nkbe.niagram.helpers;

import org.junit.Test;

import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class EmbedFixerCoreTest {

    private static final int ALL_PLATFORMS = EmbedFixerCore.ALL_PLATFORM_FLAGS;

    @Test
    public void defaultFlags_enableXInstagramPixivAndKeepRedditOff() {
        int expectedDefault = EmbedFixerCore.FLAG_X
                | EmbedFixerCore.FLAG_INSTAGRAM
                | EmbedFixerCore.FLAG_PIXIV;
        assertEquals(expectedDefault, EmbedFixerCore.DEFAULT_PLATFORM_FLAGS);
        assertEquals(0, EmbedFixerCore.DEFAULT_PLATFORM_FLAGS & EmbedFixerCore.FLAG_REDDIT);
        assertEquals(expectedDefault | EmbedFixerCore.FLAG_REDDIT, ALL_PLATFORMS);
    }

    @Test
    public void rewriteSingleUrl_handlesFourVeteranProvidersAndSchemeLessUrls() {
        // X / Twitter variants
        assertEquals(
                "https://fxtwitter.com/elonmusk/status/1234567890?s=20",
                EmbedFixerCore.rewriteSingleUrl("https://x.com/elonmusk/status/1234567890?s=20", ALL_PLATFORMS)
        );
        assertEquals(
                "https://fxtwitter.com/elonmusk/status/1234567890",
                EmbedFixerCore.rewriteSingleUrl("https://www.x.com/elonmusk/status/1234567890", ALL_PLATFORMS)
        );
        assertEquals(
                "https://fxtwitter.com/i/web/status/1234567890",
                EmbedFixerCore.rewriteSingleUrl("https://mobile.x.com/i/web/status/1234567890", ALL_PLATFORMS)
        );
        assertEquals(
                "http://fxtwitter.com/user/statuses/987654#top",
                EmbedFixerCore.rewriteSingleUrl("http://twitter.com/user/statuses/987654#top", ALL_PLATFORMS)
        );
        assertEquals(
                "https://fxtwitter.com/user/article/555666",
                EmbedFixerCore.rewriteSingleUrl("https://mobile.twitter.com/user/article/555666", ALL_PLATFORMS)
        );
        assertEquals(
                "https://fxtwitter.com/user/status/123",
                EmbedFixerCore.rewriteSingleUrl("x.com/user/status/123", ALL_PLATFORMS)
        );

        // Instagram
        assertEquals(
                "https://oginstagram.com/p/C9abcXYZ/",
                EmbedFixerCore.rewriteSingleUrl("https://www.instagram.com/p/C9abcXYZ/", ALL_PLATFORMS)
        );
        assertEquals(
                "https://oginstagram.com/reel/C9abcXYZ/?igsh=abc",
                EmbedFixerCore.rewriteSingleUrl("https://instagram.com/reel/C9abcXYZ/?igsh=abc", ALL_PLATFORMS)
        );
        assertEquals(
                "https://oginstagram.com/someuser/reel/C9abcXYZ",
                EmbedFixerCore.rewriteSingleUrl("https://m.instagram.com/someuser/reel/C9abcXYZ", ALL_PLATFORMS)
        );
        assertEquals(
                "https://oginstagram.com/tv/C9abcXYZ/",
                EmbedFixerCore.rewriteSingleUrl("https://instagram.com/tv/C9abcXYZ/", ALL_PLATFORMS)
        );
        assertEquals(
                "https://oginstagram.com/stories/someuser/123456789012345/",
                EmbedFixerCore.rewriteSingleUrl("https://instagram.com/stories/someuser/123456789012345/", ALL_PLATFORMS)
        );
        assertEquals(
                "https://oginstagram.com/share/BA12345",
                EmbedFixerCore.rewriteSingleUrl("https://instagram.com/share/BA12345", ALL_PLATFORMS)
        );

        // Pixiv
        assertEquals(
                "https://phixiv.net/artworks/112233445",
                EmbedFixerCore.rewriteSingleUrl("https://www.pixiv.net/artworks/112233445", ALL_PLATFORMS)
        );
        assertEquals(
                "https://phixiv.net/en/artworks/112233445",
                EmbedFixerCore.rewriteSingleUrl("https://pixiv.net/en/artworks/112233445", ALL_PLATFORMS)
        );
        assertEquals(
                "https://phixiv.net/member_illust.php?mode=medium&illust_id=112233445",
                EmbedFixerCore.rewriteSingleUrl("https://www.pixiv.net/member_illust.php?mode=medium&illust_id=112233445", ALL_PLATFORMS)
        );

        // Reddit
        assertEquals(
                "https://vxreddit.com/r/Android/comments/1abcde/cool_post/",
                EmbedFixerCore.rewriteSingleUrl("https://www.reddit.com/r/Android/comments/1abcde/cool_post/", ALL_PLATFORMS)
        );
        assertEquals(
                "https://vxreddit.com/r/Android/s/XyZ987654",
                EmbedFixerCore.rewriteSingleUrl("https://old.reddit.com/r/Android/s/XyZ987654", ALL_PLATFORMS)
        );
        assertEquals(
                "https://vxreddit.com/u/someone/comments/1abcde/post_title",
                EmbedFixerCore.rewriteSingleUrl("https://new.reddit.com/u/someone/comments/1abcde/post_title", ALL_PLATFORMS)
        );
        assertEquals(
                "https://vxreddit.com/user/someone/comments/1abcde/post_title",
                EmbedFixerCore.rewriteSingleUrl("https://m.reddit.com/user/someone/comments/1abcde/post_title", ALL_PLATFORMS)
        );
        assertEquals(
                "https://vxreddit.com/gallery/1abcde",
                EmbedFixerCore.rewriteSingleUrl("https://np.reddit.com/gallery/1abcde", ALL_PLATFORMS)
        );
    }

    @Test
    public void rewriteSingleUrl_skipsExclusionsShortlinksHomepagesAndFixerHosts() {
        String[] unchanged = {
                // Homepages & profiles
                "https://x.com/",
                "https://x.com/home",
                "https://x.com/elonmusk",
                "https://instagram.com/explore/",
                "https://pixiv.net/",
                "https://www.pixiv.net/member_illust.php?mode=medium",
                "https://www.reddit.com/r/Android/",
                // Excluded platforms
                "https://www.tiktok.com/@creator/video/7123456789012345678",
                "https://vm.tiktok.com/ZM12345/",
                "https://www.bilibili.com/video/BV1xx411c7mD",
                "https://b23.tv/abcdef",
                "https://www.threads.net/@user/post/C123",
                "https://www.threads.com/@user/post/C123",
                // Shortlinks intentionally skipped
                "https://redd.it/1abcde",
                "https://t.co/xyz123",
                // Existing fixer domains never rewritten
                "https://fxtwitter.com/u/status/123",
                "https://vxtwitter.com/u/status/123",
                "https://fixupx.com/u/status/123",
                "https://oginstagram.com/p/C9abcXYZ/",
                "https://phixiv.net/artworks/112233445",
                "https://vxreddit.com/r/Android/comments/1abcde/cool_post/",
                "https://rxddit.com/r/Android/comments/1abcde/cool_post/",
                // Userinfo or explicit port skipped
                "https://user@x.com/u/status/123",
                "https://x.com:8443/u/status/123",
                "x.com:8443/u/status/123",
                // Non-http schemes skipped
                "ftp://x.com/u/status/123",
                "tg://resolve?domain=x.com/u/status/123"
        };
        for (String url : unchanged) {
            assertEquals("Should remain unchanged: " + url, url, EmbedFixerCore.rewriteSingleUrl(url, ALL_PLATFORMS));
        }
    }

    @Test
    public void rewriteSingleUrl_respectsPlatformFlags() {
        String redditUrl = "https://www.reddit.com/r/Android/comments/1abcde/cool_post/";
        assertEquals(redditUrl, EmbedFixerCore.rewriteSingleUrl(redditUrl, EmbedFixerCore.DEFAULT_PLATFORM_FLAGS));
        assertEquals("https://vxreddit.com/r/Android/comments/1abcde/cool_post/", EmbedFixerCore.rewriteSingleUrl(redditUrl, ALL_PLATFORMS));

        String xUrl = "https://x.com/a/status/1";
        assertEquals(xUrl, EmbedFixerCore.rewriteSingleUrl(xUrl, 0));
        assertEquals(xUrl, EmbedFixerCore.rewriteSingleUrl(xUrl, EmbedFixerCore.FLAG_INSTAGRAM));
        assertEquals("https://fxtwitter.com/a/status/1", EmbedFixerCore.rewriteSingleUrl(xUrl, EmbedFixerCore.DEFAULT_PLATFORM_FLAGS));
    }

    @Test
    public void findFirstNonCodeUrlAndResolveFirstFixerUrl_followFirstUrlPrecedenceAndExclusions() {
        // First URL non-eligible -> must not hijack second URL
        assertNull(EmbedFixerCore.resolveFirstFixerUrl(
                "https://github.com/foo https://x.com/a/status/1",
                ALL_PLATFORMS,
                null,
                true
        ));
        assertNull(EmbedFixerCore.resolveFirstFixerUrl(
                "github.com/foo https://x.com/a/status/1",
                ALL_PLATFORMS,
                null,
                true
        ));

        // Code filenames and version numbers must NOT block later real URL
        assertEquals(
                "https://fxtwitter.com/a/status/1",
                EmbedFixerCore.resolveFirstFixerUrl(
                        "fix Main.java config.json v1.2 https://x.com/a/status/1",
                        ALL_PLATFORMS,
                        null,
                        true
                )
        );

        // Non-http scheme query param must NOT match bare-domain fallback
        assertNull(EmbedFixerCore.resolveFirstFixerUrl(
                "tg://resolve?domain=x.com/u/status/1",
                ALL_PLATFORMS,
                null,
                true
        ));

        // Code blocks, inline backticks, and explicit entity excluded ranges skipped
        String mixed = "```\nhttps://github.com/foo\n``` inline `https://instagram.com/p/C1/` live https://x.com/b/status/2";
        assertEquals(
                "https://fxtwitter.com/b/status/2",
                EmbedFixerCore.resolveFirstFixerUrl(mixed, ALL_PLATFORMS, null, true)
        );

        String entityCode = "code https://x.com/a/status/1 real https://pixiv.net/artworks/42";
        int codeStart = entityCode.indexOf("https://x.com");
        int codeEnd = codeStart + "https://x.com/a/status/1".length();
        List<EmbedFixerCore.Range> excluded = Collections.singletonList(new EmbedFixerCore.Range(codeStart, codeEnd));
        assertEquals(
                "https://phixiv.net/artworks/42",
                EmbedFixerCore.resolveFirstFixerUrl(entityCode, ALL_PLATFORMS, excluded, true)
        );

        // Bot commands & @ mentions skipped
        assertNull(EmbedFixerCore.resolveFirstFixerUrl(
                "/start https://x.com/a/status/1",
                ALL_PLATFORMS,
                null,
                true
        ));
        assertNull(EmbedFixerCore.resolveFirstFixerUrl(
                "mail foo@x.com/u/status/1",
                ALL_PLATFORMS,
                null,
                true
        ));

        // Trailing punctuation and CJK neighbors cleanly stripped & bare URL upgraded
        EmbedFixerCore.UrlMatch cjkMatch = EmbedFixerCore.findFirstNonCodeUrl(
                "看https://x.com/u/status/123。",
                null,
                true
        );
        assertNotNull(cjkMatch);
        assertEquals("https://x.com/u/status/123", cjkMatch.url);
        assertEquals(
                "https://fxtwitter.com/u/status/123",
                EmbedFixerCore.resolveFirstFixerUrl("看https://x.com/u/status/123。", ALL_PLATFORMS, null, true)
        );
        assertEquals(
                "https://fxtwitter.com/user/status/456",
                EmbedFixerCore.resolveFirstFixerUrl("(x.com/user/status/456)!", ALL_PLATFORMS, null, true)
        );
    }

    @Test
    public void isFixerEquivalentUrl_handlesCanonicalUrlsSlashesPortsAndPixivQuery() {
        // Exact match
        assertTrue(EmbedFixerCore.isFixerEquivalentUrl(
                "https://x.com/u/status/1",
                "https://fxtwitter.com/u/status/1"
        ));

        // Scheme-less / Linkify http:// span vs https:// canonical webpage
        assertTrue(EmbedFixerCore.isFixerEquivalentUrl(
                "http://x.com/u/status/1",
                "https://fxtwitter.com/u/status/1"
        ));
        assertTrue(EmbedFixerCore.isFixerEquivalentUrl(
                "x.com/u/status/1",
                "https://fxtwitter.com/u/status/1"
        ));

        // Trailing slash difference
        assertTrue(EmbedFixerCore.isFixerEquivalentUrl(
                "https://instagram.com/p/ABC/",
                "https://oginstagram.com/p/ABC"
        ));

        // Canonicalized query stripped by server OG
        assertTrue(EmbedFixerCore.isFixerEquivalentUrl(
                "https://x.com/u/status/1?s=20&t=abc",
                "https://fxtwitter.com/u/status/1"
        ));

        // Mismatched non-empty query on candidate rejected
        assertFalse(EmbedFixerCore.isFixerEquivalentUrl(
                "https://x.com/u/status/1?s=20",
                "https://fxtwitter.com/u/status/1?s=99"
        ));
        assertFalse(EmbedFixerCore.isFixerEquivalentUrl(
                "https://x.com/u/status/1",
                "https://fxtwitter.com/u/status/1?s=99"
        ));

        // Pixiv legacy member_illust.php query identity check
        assertTrue(EmbedFixerCore.isFixerEquivalentUrl(
                "https://www.pixiv.net/member_illust.php?mode=medium&illust_id=123",
                "https://phixiv.net/member_illust.php?mode=medium&illust_id=123"
        ));
        assertFalse(EmbedFixerCore.isFixerEquivalentUrl(
                "https://www.pixiv.net/member_illust.php?mode=medium&illust_id=123",
                "https://phixiv.net/member_illust.php"
        ));
        assertFalse(EmbedFixerCore.isFixerEquivalentUrl(
                "https://www.pixiv.net/member_illust.php?mode=medium&illust_id=123",
                "https://phixiv.net/member_illust.php?mode=medium&illust_id=456"
        ));

        // Explicit port mismatch rejected
        assertFalse(EmbedFixerCore.isFixerEquivalentUrl(
                "https://x.com/u/status/1",
                "https://fxtwitter.com:8443/u/status/1"
        ));
        assertTrue(EmbedFixerCore.isFixerEquivalentUrl(
                "https://x.com/u/status/1",
                "https://fxtwitter.com:443/u/status/1"
        ));

        // Backup/unrelated/already-fixer URLs rejected
        assertFalse(EmbedFixerCore.isFixerEquivalentUrl(
                "https://x.com/u/status/1",
                "https://vxtwitter.com/u/status/1"
        ));
        assertFalse(EmbedFixerCore.isFixerEquivalentUrl(
                "https://fxtwitter.com/u/status/1",
                "https://fxtwitter.com/u/status/1"
        ));
        assertFalse(EmbedFixerCore.isFixerEquivalentUrl(
                "https://github.com/foo/bar",
                "https://fxtwitter.com/foo/bar"
        ));
    }
}
