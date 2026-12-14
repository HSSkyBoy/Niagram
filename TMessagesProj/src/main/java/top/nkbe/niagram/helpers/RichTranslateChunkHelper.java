package top.nkbe.niagram.helpers;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Pure JVM-testable helper for safely chunking large rich-message text blocks before sending them
 * to HTTP/API translators, avoiding URL-length failures on oversized posts.
 */
public final class RichTranslateChunkHelper {

    public static final int DEFAULT_MAX_CHUNK_LENGTH = 1400;

    private RichTranslateChunkHelper() {
    }

    /**
     * Splits {@code text} into chunks of at most {@code maxChunkLength} UTF-16 chars, preferring
     * paragraph, newline, sentence, and whitespace boundaries and never splitting surrogate pairs.
     */
    public static List<String> splitTextIntoChunks(String text, int maxChunkLength) {
        if (text == null || text.isEmpty()) {
            return Collections.emptyList();
        }
        int limit = Math.max(16, maxChunkLength);
        if (text.length() <= limit) {
            return Collections.singletonList(text);
        }

        ArrayList<String> chunks = new ArrayList<>();
        int length = text.length();
        int start = 0;

        while (start < length) {
            if (length - start <= limit) {
                chunks.add(text.substring(start));
                break;
            }
            int hardEnd = adjustSurrogateBoundary(text, start, start + limit);
            int splitPos = findBestSplitPoint(text, start, hardEnd);
            if (splitPos <= start) {
                splitPos = hardEnd;
            }
            chunks.add(text.substring(start, splitPos));
            start = splitPos;
        }
        return chunks;
    }

    /**
     * Joins translated chunks back in order. Since {@link #splitTextIntoChunks(String, int)} preserves
     * exact trailing delimiters on each chunk, simple concatenation restores separators accurately.
     */
    public static String joinTranslatedChunks(List<String> chunks) {
        if (chunks == null || chunks.isEmpty()) {
            return "";
        }
        if (chunks.size() == 1) {
            return chunks.get(0) != null ? chunks.get(0) : "";
        }
        StringBuilder sb = new StringBuilder();
        for (String chunk : chunks) {
            if (chunk != null) {
                sb.append(chunk);
            }
        }
        return sb.toString();
    }

    private static int findBestSplitPoint(String text, int start, int end) {
        int minPreferred = start + (end - start) / 3;

        // 1. Paragraph break (\n\n)
        for (int i = end - 1; i >= minPreferred + 1; i--) {
            if (text.charAt(i) == '\n' && text.charAt(i - 1) == '\n') {
                return i + 1;
            }
        }

        // 2. Single line break (\n)
        for (int i = end - 1; i >= minPreferred; i--) {
            if (text.charAt(i) == '\n') {
                return i + 1;
            }
        }

        // 3. Sentence punctuation followed by space or directly CJK punctuation
        for (int i = end - 1; i >= minPreferred; i--) {
            char c = text.charAt(i);
            if (c == '。' || c == '！' || c == '？' || c == '；') {
                return i + 1;
            }
            if ((c == '.' || c == '!' || c == '?' || c == ';') && i + 1 < end && Character.isWhitespace(text.charAt(i + 1))) {
                return i + 2;
            }
        }

        // 4. Word whitespace
        for (int i = end - 1; i >= minPreferred; i--) {
            if (Character.isWhitespace(text.charAt(i))) {
                return i + 1;
            }
        }

        return end;
    }

    private static int adjustSurrogateBoundary(String text, int start, int proposedEnd) {
        int end = proposedEnd;
        if (end > start && end < text.length()) {
            char before = text.charAt(end - 1);
            char at = text.charAt(end);
            if (Character.isHighSurrogate(before) && Character.isLowSurrogate(at)) {
                if (end - 1 > start) {
                    end--;
                } else {
                    end++;
                }
            }
        }
        return end;
    }
}
