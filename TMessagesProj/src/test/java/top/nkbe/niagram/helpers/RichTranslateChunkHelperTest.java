package top.nkbe.niagram.helpers;

import org.junit.Test;

import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class RichTranslateChunkHelperTest {

    @Test
    public void splitTextIntoChunks_handlesNullEmptyAndShortInputs() {
        assertTrue(RichTranslateChunkHelper.splitTextIntoChunks(null, 100).isEmpty());
        assertTrue(RichTranslateChunkHelper.splitTextIntoChunks("", 100).isEmpty());
        assertEquals(Collections.singletonList("Hello"), RichTranslateChunkHelper.splitTextIntoChunks("Hello", 100));
        assertEquals("", RichTranslateChunkHelper.joinTranslatedChunks(Collections.emptyList()));
    }

    @Test
    public void splitTextIntoChunks_prefersParagraphAndLineBoundariesAndPreservesContent() {
        StringBuilder sb = new StringBuilder();
        sb.append("First paragraph with release notes about build 1.2.3 and bug fixes.\n\n");
        sb.append("Second paragraph continues with platform details for Windows, Linux, and macOS.\n");
        sb.append("Third line ends cleanly. Fourth sentence adds extra notes before wrapping around.");
        String original = sb.toString();

        List<String> chunks = RichTranslateChunkHelper.splitTextIntoChunks(original, 72);
        assertTrue(chunks.size() >= 3);
        for (String chunk : chunks) {
            assertFalse(chunk.isEmpty());
            assertTrue("Chunk exceeded limit: " + chunk.length(), chunk.length() <= 72);
        }
        assertTrue(chunks.get(0).endsWith("\n\n"));
        assertEquals(original, RichTranslateChunkHelper.joinTranslatedChunks(chunks));
    }

    @Test
    public void splitTextIntoChunks_neverSplitsSurrogatePairsWithOddLimit() {
        StringBuilder emojis = new StringBuilder();
        for (int i = 0; i < 30; i++) {
            emojis.append("\uD83D\uDE80");
        }
        String input = emojis.toString();

        // 17 is odd and >= min limit 16, forcing surrogate boundary adjustment (2 chars per code point)
        List<String> chunks = RichTranslateChunkHelper.splitTextIntoChunks(input, 17);
        assertTrue(chunks.size() >= 3);
        for (String chunk : chunks) {
            assertTrue(chunk.length() <= 17);
            assertFalse("Chunk starts with orphaned low surrogate", Character.isLowSurrogate(chunk.charAt(0)));
            assertFalse("Chunk ends with orphaned high surrogate", Character.isHighSurrogate(chunk.charAt(chunk.length() - 1)));
        }
        assertEquals(input, RichTranslateChunkHelper.joinTranslatedChunks(chunks));
    }
}
