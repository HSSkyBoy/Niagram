package org.telegram.ui.iv;

import android.text.SpannableStringBuilder;
import android.text.Spanned;

import org.telegram.messenger.FileLog;
import org.telegram.tgnet.SerializedData;
import org.telegram.utils.code.highlight.CodeHighlighting;
import org.telegram.tgnet.tl.TL_iv;
import org.telegram.tgnet.tl.TL_keyboard;
import org.telegram.tlgen.*;
import org.telegram.ui.Components.QuoteSpan;
import org.telegram.ui.Components.TextStyleSpan;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

public class RichMessageConvert {

    public static TLGen_RichMessage fromCharSequence(CharSequence text) {
        final TLGen_RichMessage msg = new TLGen_RichMessage();
        msg.blocks = blocksFromCharSequence(text);
        return msg;
    }

    public static ArrayList<TL_iv.PageBlock> blocksFromCharSequence(CharSequence text) {
        final ArrayList<TL_iv.PageBlock> blocks = new ArrayList<>();
        if (text == null) {
            blocks.add(emptyParagraph());
            return blocks;
        }
        final Spanned sp = text instanceof Spanned ? (Spanned) text : null;
        final int[] lineStarts = lineStarts(text);
        final int n = text.length();

        int i = 0;
        while (i < lineStarts.length) {
            final int lineStart = lineStarts[i];
            final int lineEnd = i + 1 < lineStarts.length ? lineStarts[i + 1] - 1 : n;

            final CodeHighlighting.Span code = sp == null ? null : blockSpan(sp, lineStart, lineEnd, CodeHighlighting.Span.class);
            final QuoteSpan quote = sp == null || code != null ? null : blockSpan(sp, lineStart, lineEnd, QuoteSpan.class);

            if (code == null && quote == null) {
                blocks.add(paragraph(text.subSequence(lineStart, lineEnd)));
                i++;
                continue;
            }

            final Object owner = code != null ? code : quote;
            int blockEnd = lineEnd;
            int j = i + 1;
            while (j < lineStarts.length) {
                final int ns = lineStarts[j];
                final int ne = j + 1 < lineStarts.length ? lineStarts[j + 1] - 1 : n;
                final Object here = code != null
                    ? blockSpan(sp, ns, ne, CodeHighlighting.Span.class)
                    : blockSpan(sp, ns, ne, QuoteSpan.class);
                if (here != owner) break;
                blockEnd = ne;
                j++;
            }

            final CharSequence content = text.subSequence(lineStart, blockEnd);
            if (code != null) {
                final TL_iv.pageBlockPreformatted pre = new TL_iv.pageBlockPreformatted();
                pre.text = RichTextStyle.fromSpannable(content);
                pre.language = code.lng == null ? "" : code.lng;
                blocks.add(pre);
            } else {
                final TL_iv.pageBlockBlockquote bq = new TL_iv.pageBlockBlockquote();
                bq.text = RichTextStyle.fromSpannable(content);
                bq.caption = new TL_iv.textEmpty();
                bq.collapsed = quote != null && quote.isCollapsing;
                blocks.add(bq);
            }
            i = j;
        }

        if (blocks.isEmpty()) blocks.add(emptyParagraph());
        return blocks;
    }

    private static TL_iv.pageBlockParagraph paragraph(CharSequence line) {
        final TL_iv.pageBlockParagraph p = new TL_iv.pageBlockParagraph();
        p.text = RichTextStyle.fromSpannable(line);
        return p;
    }

    private static TL_iv.pageBlockParagraph emptyParagraph() {
        final TL_iv.pageBlockParagraph p = new TL_iv.pageBlockParagraph();
        p.text = new TL_iv.textEmpty();
        return p;
    }

    private static int[] lineStarts(CharSequence text) {
        final ArrayList<Integer> starts = new ArrayList<>();
        starts.add(0);
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) == '\n') starts.add(i + 1);
        }
        final int[] out = new int[starts.size()];
        for (int i = 0; i < out.length; i++) out[i] = starts.get(i);
        return out;
    }

    private static <T> T blockSpan(Spanned sp, int start, int end, Class<T> type) {
        final T[] spans = sp.getSpans(start, Math.max(start, end), type);
        for (T span : spans) {
            final int s = sp.getSpanStart(span);
            final int e = sp.getSpanEnd(span);
            if (s <= start && e >= end) return span;
        }
        return null;
    }

    public static CharSequence toCharSequence(TLGen_RichMessage msg) {
        return blocksToCharSequence(msg == null ? null : msg.blocks);
    }

    public static CharSequence blocksToCharSequence(List<TL_iv.PageBlock> blocks) {
        final ArrayList<CharSequence> parts = new ArrayList<>();
        collectBlocks(parts, blocks);
        return join(parts);
    }

    private static void collectBlocks(ArrayList<CharSequence> out, List<TL_iv.PageBlock> blocks) {
        if (blocks == null) return;
        for (TL_iv.PageBlock block : blocks) {
            final CharSequence cs = renderBlock(block);
            if (cs != null) out.add(cs);
        }
    }

    private static CharSequence renderBlock(TL_iv.PageBlock block) {
        if (block == null) return null;

        if (block instanceof TL_iv.pageBlockPreformatted) {
            final SpannableStringBuilder sb = new SpannableStringBuilder(RichTextStyle.toSpannable(block.text, block));
            final String lng = ((TL_iv.pageBlockPreformatted) block).language;
            sb.setSpan(new CodeHighlighting.Span(true, 0, null, lng, sb.toString()), 0, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            return sb;
        }

        if (block instanceof TL_iv.pageBlockBlockquote || block instanceof TL_iv.pageBlockPullquote) {
            final TL_iv.RichText caption = block instanceof TL_iv.pageBlockBlockquote
                ? ((TL_iv.pageBlockBlockquote) block).caption
                : ((TL_iv.pageBlockPullquote) block).caption;
            return quoted(RichTextStyle.toSpannable(block.text, block), caption);
        }

        if (block instanceof TL_iv.pageBlockBlockquoteBlocks) {
            final TL_iv.pageBlockBlockquoteBlocks q = (TL_iv.pageBlockBlockquoteBlocks) block;
            final ArrayList<CharSequence> inner = new ArrayList<>();
            collectBlocks(inner, q.blocks);
            return quoted(join(inner), q.caption);
        }

        if (block instanceof TL_iv.pageBlockDetails) {
            final TL_iv.pageBlockDetails d = (TL_iv.pageBlockDetails) block;
            final ArrayList<CharSequence> parts = new ArrayList<>();
            final CharSequence title = RichTextStyle.toSpannable(d.title);
            if (!isEmpty(title)) parts.add(title);
            collectBlocks(parts, d.blocks);
            return parts.isEmpty() ? null : join(parts);
        }

        if (block instanceof TL_iv.pageBlockList) {
            return renderList(((TL_iv.pageBlockList) block).items);
        }
        if (block instanceof TL_iv.pageBlockOrderedList) {
            return renderOrderedList(((TL_iv.pageBlockOrderedList) block).items);
        }

        if (block instanceof TL_iv.pageBlockTable) {
            return renderTable((TL_iv.pageBlockTable) block, false, ANDROID_OPS);
        }

        if (block instanceof TL_iv.pageBlockMath) {
            final String source = ((TL_iv.pageBlockMath) block).source;
            if (isEmpty(source)) return null;
            return mono(new SpannableStringBuilder(source));
        }

        if (block instanceof TL_iv.pageBlockDivider) {
            return "——————————";
        }

        if (isHeading(block)) {
            final CharSequence t = bold(RichTextStyle.toSpannable(block.text, block));
            return isEmpty(t) ? null : t;
        }

        if (block instanceof TL_iv.pageBlockAuthorDate) {
            return RichTextStyle.toSpannable(((TL_iv.pageBlockAuthorDate) block).author);
        }

        if (block instanceof TL_iv.pageBlockParagraph
                || block instanceof TL_iv.pageBlockFooter
                || block instanceof TL_iv.pageBlockKicker
                || block instanceof TL_iv.pageBlockThinking) {
            return RichTextStyle.toSpannable(block.text, block);
        }

        return captionText(block);
    }

    private static CharSequence renderList(ArrayList<TLGen_PageListItem> items) {
        if (items == null || items.isEmpty()) return null;
        final ArrayList<CharSequence> lines = new ArrayList<>();
        for (TLGen_PageListItem item : items) {
            final CharSequence text = listItemText(item);
            if (text == null) continue;
            final String prefix = item.checkbox ? (item.checked ? "☑  " : "☐  ") : "•  ";
            lines.add(prefixed(prefix, text));
        }
        return lines.isEmpty() ? null : join(lines);
    }

    private static CharSequence renderOrderedList(ArrayList<TLGen_PageListOrderedItem> items) {
        if (items == null || items.isEmpty()) return null;
        final ArrayList<CharSequence> lines = new ArrayList<>();
        int counter = 1;
        for (TLGen_PageListOrderedItem item : items) {
            final CharSequence text = orderedItemText(item);
            if (text == null) { counter++; continue; }
            final String num = !isEmpty(item.num) ? item.num : String.valueOf(counter);
            lines.add(prefixed(num + ".  ", text));
            counter++;
        }
        return lines.isEmpty() ? null : join(lines);
    }

    private static CharSequence renderTable(TL_iv.pageBlockTable table, boolean simple, RenderOps ops) {
        if (table == null) return null;
        final ArrayList<CharSequence> lines = new ArrayList<>();
        final CharSequence title = ops.richText(table.title, table, simple);
        if (!isEmpty(title)) lines.add(title);
        if (table.rows != null) {
            for (TLGen_PageTableRow row : table.rows) {
                if (row.cells == null || row.cells.isEmpty()) continue;
                final ArrayList<CharSequence> cells = new ArrayList<>(row.cells.size());
                for (int c = 0; c < row.cells.size(); c++) {
                    final TLGen_PageTableCell cell = row.cells.get(c);
                    CharSequence cellCs = ops.richText(cell.text, table, simple);
                    if (cell.header && !isEmpty(cellCs)) {
                        cellCs = ops.bold(cellCs);
                    }
                    cells.add(nullToEmpty(cellCs));
                }
                lines.add(ops.joinTableRow(cells));
            }
        }
        return lines.isEmpty() ? null : ops.join(lines);
    }

    private static CharSequence listItemText(TLGen_PageListItem item) {
        if (item instanceof TLGen_PageListItem_pageListItemText) {
            return RichTextStyle.toSpannable(((TLGen_PageListItem_pageListItemText) item).text);
        }
        if (item instanceof TLGen_PageListItem_pageListItemBlocks) {
            return blocksToCharSequence(((TLGen_PageListItem_pageListItemBlocks) item).blocks);
        }
        return null;
    }

    private static CharSequence orderedItemText(TLGen_PageListOrderedItem item) {
        if (item instanceof TLGen_PageListOrderedItem_pageListOrderedItemText) {
            return RichTextStyle.toSpannable(((TLGen_PageListOrderedItem_pageListOrderedItemText) item).text);
        }
        if (item instanceof TLGen_PageListOrderedItem_pageListOrderedItemBlocks) {
            return blocksToCharSequence(((TLGen_PageListOrderedItem_pageListOrderedItemBlocks) item).blocks);
        }
        return null;
    }

    private static CharSequence captionText(TL_iv.PageBlock block) {
        if (block.caption == null) return null;
        final SpannableStringBuilder sb = new SpannableStringBuilder();
        final CharSequence text = RichTextStyle.toSpannable(block.caption.text);
        if (!isEmpty(text)) sb.append(text);
        final CharSequence credit = RichTextStyle.toSpannable(block.caption.credit);
        if (!isEmpty(credit)) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(credit);
        }
        return sb.length() > 0 ? sb : null;
    }

    private static CharSequence quoted(CharSequence text, TL_iv.RichText caption) {
        final SpannableStringBuilder sb = new SpannableStringBuilder(text == null ? "" : text);
        final CharSequence author = RichTextStyle.toSpannable(caption);
        if (!isEmpty(author)) {
            if (sb.length() > 0) sb.append('\n');
            sb.append("— ").append(author);
        }
        if (sb.length() == 0) return null;
        QuoteSpan.putQuote(sb, 0, sb.length(), false);
        return sb;
    }

    private static CharSequence prefixed(String prefix, CharSequence text) {
        final SpannableStringBuilder sb = new SpannableStringBuilder(prefix);
        sb.append(text == null ? "" : text);
        return sb;
    }

    private static CharSequence bold(CharSequence text) {
        return styled(text, TextStyleSpan.FLAG_STYLE_BOLD);
    }

    private static CharSequence mono(CharSequence text) {
        return styled(text, TextStyleSpan.FLAG_STYLE_MONO);
    }

    private static CharSequence styled(CharSequence text, int flags) {
        if (isEmpty(text)) return text;
        final SpannableStringBuilder sb = new SpannableStringBuilder(text);
        final TextStyleSpan.TextStyleRun run = new TextStyleSpan.TextStyleRun();
        run.flags = flags;
        sb.setSpan(new TextStyleSpan(run), 0, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return sb;
    }

    private static CharSequence join(ArrayList<CharSequence> parts) {
        final SpannableStringBuilder sb = new SpannableStringBuilder();
        for (int i = 0; i < parts.size(); i++) {
            if (i > 0) sb.append('\n');
            sb.append(parts.get(i));
        }
        return sb;
    }

    public static boolean isLossy(List<BlockRow> rows) {
        return isLossy(rows, null);
    }

    public static boolean isLossy(List<BlockRow> rows, Map<Long, TL_iv.RichText> quoteAuthors) {
        if (rows == null) return false;
        for (BlockRow r : rows) {
            if (rowLossy(r, quoteAuthors)) return true;
        }
        return false;
    }

    private static boolean rowLossy(BlockRow r, Map<Long, TL_iv.RichText> quoteAuthors) {
        if (r == null) return false;
        if (r.detailsEnd) return true;
        if (r.level > 0) return true;
        final TL_iv.PageBlock b = r.block;
        if (b instanceof TL_iv.pageBlockPullquote) return true;
        final boolean quoteLeaf = b instanceof TL_iv.pageBlockBlockquote;
        if (r.quoteIds.size() + (quoteLeaf ? 1 : 0) > 1) return true;
        if (quoteLeaf && hasText(captionOf(b))) return true;
        if (quoteAuthors != null && !r.quoteIds.isEmpty()) {
            for (Long qid : r.quoteIds) {
                if (hasText(quoteAuthors.get(qid))) return true;
            }
        }
        final boolean simple = b instanceof TL_iv.pageBlockParagraph
            || b instanceof TL_iv.pageBlockPreformatted
            || quoteLeaf;
        if (!simple) return true;
        return inlineLossy(b.text);
    }

    private static TL_iv.RichText captionOf(TL_iv.PageBlock b) {
        if (b instanceof TL_iv.pageBlockBlockquote) return ((TL_iv.pageBlockBlockquote) b).caption;
        if (b instanceof TL_iv.pageBlockPullquote) return ((TL_iv.pageBlockPullquote) b).caption;
        return null;
    }

    private static boolean hasText(TL_iv.RichText rt) {
        return rt != null && !(rt instanceof TL_iv.textEmpty) && !RichTextStyle.plainOf(rt).isEmpty();
    }

    private static boolean isEmpty(CharSequence cs) {
        return cs == null || cs.length() == 0;
    }

    interface RenderOps {
        CharSequence richText(TL_iv.RichText rt, TL_iv.PageBlock block, boolean simple);
        CharSequence bold(CharSequence text);
        CharSequence mono(String source);
        CharSequence preformatted(TL_iv.RichText rt, TL_iv.PageBlock block, String language, boolean simple);
        CharSequence prefixed(String prefix, CharSequence text);
        CharSequence quotedLines(ArrayList<CharSequence> lines, boolean collapsed);
        CharSequence joinTableRow(ArrayList<CharSequence> cells);
        CharSequence join(ArrayList<CharSequence> parts);
        CharSequence captionText(TL_iv.PageBlock block);
    }

    private static final RenderOps ANDROID_OPS = new RenderOps() {
        @Override
        public CharSequence richText(TL_iv.RichText rt, TL_iv.PageBlock block, boolean simple) {
            return simple ? RichTextStyle.toSimpleSpannable(rt, block) : RichTextStyle.toSpannable(rt, block);
        }

        @Override
        public CharSequence bold(CharSequence text) {
            return RichMessageConvert.bold(text);
        }

        @Override
        public CharSequence mono(String source) {
            return RichMessageConvert.mono(new SpannableStringBuilder(source));
        }

        @Override
        public CharSequence preformatted(TL_iv.RichText rt, TL_iv.PageBlock block, String language, boolean simple) {
            final SpannableStringBuilder sb = new SpannableStringBuilder(richText(rt, block, simple));
            sb.setSpan(new CodeHighlighting.Span(true, 0, null, language, sb.toString()), 0, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            return sb;
        }

        @Override
        public CharSequence prefixed(String prefix, CharSequence text) {
            return RichMessageConvert.prefixed(prefix, text);
        }

        @Override
        public CharSequence quotedLines(ArrayList<CharSequence> lines, boolean collapsed) {
            final SpannableStringBuilder q = new SpannableStringBuilder();
            for (int i = 0; i < lines.size(); i++) {
                if (i > 0) q.append('\n');
                q.append(lines.get(i));
            }
            if (q.length() > 0) QuoteSpan.putQuote(q, 0, q.length(), collapsed);
            return q;
        }

        @Override
        public CharSequence joinTableRow(ArrayList<CharSequence> cells) {
            final SpannableStringBuilder line = new SpannableStringBuilder();
            for (int i = 0; i < cells.size(); i++) {
                if (i > 0) line.append("  |  ");
                line.append(cells.get(i));
            }
            return line;
        }

        @Override
        public CharSequence join(ArrayList<CharSequence> parts) {
            return RichMessageConvert.join(parts);
        }

        @Override
        public CharSequence captionText(TL_iv.PageBlock block) {
            return RichMessageConvert.captionText(block);
        }
    };

    private static final RenderOps PLAIN_OPS = new RenderOps() {
        @Override
        public CharSequence richText(TL_iv.RichText rt, TL_iv.PageBlock block, boolean simple) {
            return RichTextStyle.plainOf(rt);
        }

        @Override
        public CharSequence bold(CharSequence text) {
            return text;
        }

        @Override
        public CharSequence mono(String source) {
            return source;
        }

        @Override
        public CharSequence preformatted(TL_iv.RichText rt, TL_iv.PageBlock block, String language, boolean simple) {
            return RichTextStyle.plainOf(rt);
        }

        @Override
        public CharSequence prefixed(String prefix, CharSequence text) {
            return (prefix == null ? "" : prefix) + (text == null ? "" : text);
        }

        @Override
        public CharSequence quotedLines(ArrayList<CharSequence> lines, boolean collapsed) {
            return join(lines);
        }

        @Override
        public CharSequence joinTableRow(ArrayList<CharSequence> cells) {
            final StringBuilder line = new StringBuilder();
            for (int i = 0; i < cells.size(); i++) {
                if (i > 0) line.append("  |  ");
                line.append(cells.get(i));
            }
            return line.toString();
        }

        @Override
        public CharSequence join(ArrayList<CharSequence> parts) {
            final StringBuilder sb = new StringBuilder();
            for (int i = 0; i < parts.size(); i++) {
                if (i > 0) sb.append('\n');
                sb.append(parts.get(i));
            }
            return sb.toString();
        }

        @Override
        public CharSequence captionText(TL_iv.PageBlock block) {
            if (block.caption == null) return null;
            final String text = RichTextStyle.plainOf(block.caption.text);
            final String credit = RichTextStyle.plainOf(block.caption.credit);
            if (!isEmpty(text) && !isEmpty(credit)) return text + "\n" + credit;
            if (!isEmpty(text)) return text;
            return !isEmpty(credit) ? credit : null;
        }
    };

    public static CharSequence rowsToCharSequence(List<BlockRow> rows) {
        return rowsToCharSequence(rows, false, ANDROID_OPS);
    }

    private static CharSequence rowsToCharSequence(List<BlockRow> rows, boolean simple, RenderOps ops) {
        final ArrayList<CharSequence> units = new ArrayList<>();
        final int[] orderedCounters = new int[16];
        int prevLevel = 0;
        int i = 0;
        while (rows != null && i < rows.size()) {
            final BlockRow r = rows.get(i);
            if (r == null || r.detailsEnd) {
                i++;
                continue;
            }
            if (r.level < prevLevel) {
                for (int lv = r.level + 1; lv < orderedCounters.length; lv++) {
                    orderedCounters[lv] = 0;
                }
            }
            if (!r.quoteIds.isEmpty()) {
                final long qid = r.quoteIds.get(0);
                final ArrayList<CharSequence> qLines = new ArrayList<>();
                int j = i;
                while (j < rows.size() && !rows.get(j).quoteIds.isEmpty() && rows.get(j).quoteIds.get(0) == qid) {
                    qLines.add(renderLeaf(rows.get(j), simple, ops));
                    j++;
                }
                units.add(ops.quotedLines(qLines, false));
                prevLevel = r.level;
                i = j;
            } else if (isQuoteLeaf(r.block)) {
                final ArrayList<CharSequence> qLines = new ArrayList<>(1);
                qLines.add(nullToEmpty(ops.richText(r.block.text, r.block, simple)));
                final boolean collapsed = r.block instanceof TL_iv.pageBlockBlockquote
                        && ((TL_iv.pageBlockBlockquote) r.block).collapsed;
                units.add(ops.quotedLines(qLines, collapsed));
                prevLevel = r.level;
                i++;
            } else {
                CharSequence leaf = renderLeaf(r, simple, ops);
                if (r.level > 0) {
                    final String prefix;
                    if (r.checkbox) {
                        prefix = r.checked ? "☑  " : "☐  ";
                    } else if (r.num > 0) {
                        final int idx = Math.min(r.level, orderedCounters.length - 1);
                        orderedCounters[idx]++;
                        prefix = orderedCounters[idx] + ".  ";
                    } else {
                        prefix = "•  ";
                    }
                    leaf = ops.prefixed(prefix, leaf);
                } else {
                    for (int lv = 0; lv < orderedCounters.length; lv++) orderedCounters[lv] = 0;
                }
                if (!isEmpty(leaf)) {
                    units.add(leaf);
                }
                prevLevel = r.level;
                i++;
            }
        }
        return ops.join(units);
    }

    static String rowsToPlainSimpleMessage(List<BlockRow> rows) {
        return rowsToCharSequence(rows, true, PLAIN_OPS).toString();
    }

    public static CharSequence rowsToSimpleMessage(List<BlockRow> rows) {
        final SpannableStringBuilder sb = new SpannableStringBuilder(rowsToCharSequence(rows, true, ANDROID_OPS));
        final int n = sb.length();
        RichTextStyle.setStyle(sb, 0, n, RichTextStyle.MARKED, false);
        RichTextStyle.setStyle(sb, 0, n, RichTextStyle.SUBSCRIPT, false);
        RichTextStyle.setStyle(sb, 0, n, RichTextStyle.SUPERSCRIPT, false);
        for (MathSpan m : sb.getSpans(0, n, MathSpan.class)) {
            sb.removeSpan(m);
        }
        return sb;
    }

    private static boolean inlineLossy(TL_iv.RichText rt) {
        if (rt == null
                || rt instanceof TL_iv.textEmpty
                || rt instanceof TL_iv.textPlain
                || rt instanceof TL_iv.textCustomEmoji) {
            return false;
        }
        if (rt instanceof TL_iv.textConcat) {
            for (TL_iv.RichText child : ((TL_iv.textConcat) rt).texts) {
                if (inlineLossy(child)) return true;
            }
            return false;
        }
        if (rt instanceof TL_iv.textMarked
                || rt instanceof TL_iv.textSubscript
                || rt instanceof TL_iv.textSuperscript
                || rt instanceof TL_iv.textMath
                || rt instanceof TL_iv.textButton) {
            return true;
        }
        return inlineLossy(rt.text);
    }

    private static boolean isQuoteLeaf(TL_iv.PageBlock b) {
        return b instanceof TL_iv.pageBlockBlockquote || b instanceof TL_iv.pageBlockPullquote;
    }

    private static CharSequence nullToEmpty(CharSequence cs) {
        return cs == null ? "" : cs;
    }

    private static CharSequence renderLeaf(BlockRow r, boolean simple, RenderOps ops) {
        if (r == null || r.block == null) return "";
        final TL_iv.PageBlock block = r.block;
        if (block instanceof TL_iv.pageBlockTable) {
            return nullToEmpty(renderTable((TL_iv.pageBlockTable) block, simple, ops));
        }
        if (block instanceof TL_iv.pageBlockDetails) {
            final TL_iv.pageBlockDetails d = (TL_iv.pageBlockDetails) block;
            return nullToEmpty(ops.richText(d.title, d, simple));
        }
        if (block instanceof TL_iv.pageBlockMath) {
            final String src = ((TL_iv.pageBlockMath) block).source;
            return isEmpty(src) ? "" : ops.mono(src);
        }
        if (block instanceof TL_iv.pageBlockDivider) {
            return "——————————";
        }
        if (isHeading(block)) {
            return nullToEmpty(ops.bold(ops.richText(block.text, block, simple)));
        }
        if (block instanceof TL_iv.pageBlockAuthorDate) {
            final TL_iv.pageBlockAuthorDate ad = (TL_iv.pageBlockAuthorDate) block;
            return nullToEmpty(ops.richText(ad.author, ad, simple));
        }
        if (block instanceof TL_iv.pageBlockPreformatted) {
            final String lng = ((TL_iv.pageBlockPreformatted) block).language;
            return ops.preformatted(block.text, block, lng, simple);
        }
        if (block instanceof TL_iv.pageBlockParagraph
                || block instanceof TL_iv.pageBlockFooter
                || block instanceof TL_iv.pageBlockKicker
                || block instanceof TL_iv.pageBlockThinking) {
            return nullToEmpty(ops.richText(block.text, block, simple));
        }
        return nullToEmpty(ops.captionText(block));
    }

    public static TLGen_RichMessage cloneRichMessage(TLGen_RichMessage src) {
        if (src == null) return null;
        SerializedData write = null;
        SerializedData read = null;
        try {
            write = new SerializedData(src.getObjectSize());
            src.serializeToStream(write);
            final byte[] bytes = write.toByteArray();
            read = new SerializedData(bytes);
            final int constructor = read.readInt32(true);
            final TLGen_RichMessage copy = TLGen_RichMessage.TLdeserialize(read, constructor, true);
            return copy != null ? copy : src;
        } catch (Throwable e) {
            FileLog.e(e);
            return src;
        } finally {
            if (write != null) write.cleanup();
            if (read != null) read.cleanup();
        }
    }

    private static boolean isHeading(TL_iv.PageBlock b) {
        return b instanceof TL_iv.pageBlockTitle
            || b instanceof TL_iv.pageBlockSubtitle
            || b instanceof TL_iv.pageBlockHeader
            || b instanceof TL_iv.pageBlockSubheader
            || b instanceof TL_iv.pageBlockHeading1
            || b instanceof TL_iv.pageBlockHeading2
            || b instanceof TL_iv.pageBlockHeading3
            || b instanceof TL_iv.pageBlockHeading4
            || b instanceof TL_iv.pageBlockHeading5
            || b instanceof TL_iv.pageBlockHeading6;
    }

    private static void clearRichTextParents(TL_iv.RichText t) {
        if (t == null) return;
        t.parentRichText = null;
        if (t.text != null) clearRichTextParents(t.text);
        if (t.texts != null) {
            for (TL_iv.RichText c : t.texts) clearRichTextParents(c);
        }
    }

    public static void clearRichTextParentsInBlock(TL_iv.PageBlock b, IdentityHashMap<Object, Boolean> seen) {
        if (b == null || seen.put(b, Boolean.TRUE) != null) return;
        for (java.lang.reflect.Field f : b.getClass().getFields()) {
            if (java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
            try {
                Object v = f.get(b);
                if (v instanceof TL_iv.RichText) {
                    clearRichTextParents((TL_iv.RichText) v);
                } else if (v instanceof TL_iv.PageBlock) {
                    clearRichTextParentsInBlock((TL_iv.PageBlock) v, seen);
                } else if (v instanceof TLGen_PageCaption) {
                    clearRichTextParents(((TLGen_PageCaption) v).text);
                    clearRichTextParents(((TLGen_PageCaption) v).credit);
                } else if (v instanceof List) {
                    for (Object item : (List<?>) v) {
                        if (item instanceof TL_iv.PageBlock) clearRichTextParentsInBlock((TL_iv.PageBlock) item, seen);
                        else if (item instanceof TL_iv.RichText) clearRichTextParents((TL_iv.RichText) item);
                        else if (item instanceof TLGen_PageListItem || item instanceof TLGen_PageListOrderedItem) {
                            for (java.lang.reflect.Field f2 : item.getClass().getFields()) {
                                if (java.lang.reflect.Modifier.isStatic(f2.getModifiers())) continue;
                                try {
                                    Object v2 = f2.get(item);
                                    if (v2 instanceof TL_iv.RichText) clearRichTextParents((TL_iv.RichText) v2);
                                    else if (v2 instanceof List) {
                                        for (Object it2 : (List<?>) v2) {
                                            if (it2 instanceof TL_iv.PageBlock) clearRichTextParentsInBlock((TL_iv.PageBlock) it2, seen);
                                        }
                                    }
                                } catch (IllegalAccessException ignored2) {}
                            }
                        } else if (item instanceof TLGen_PageTableRow) {
                            final TLGen_PageTableRow tr = (TLGen_PageTableRow) item;
                            if (tr.cells != null) {
                                for (TLGen_PageTableCell tc : tr.cells) {
                                    if (tc != null) clearRichTextParents(tc.text);
                                }
                            }
                        } else if (item instanceof TL_keyboard.PageButton) {
                            clearRichTextParents(((TL_keyboard.PageButton) item).text);
                        }
                    }
                }
            } catch (IllegalAccessException ignored) {}
        }
    }
}
