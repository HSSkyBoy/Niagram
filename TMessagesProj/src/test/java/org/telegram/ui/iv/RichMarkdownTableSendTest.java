package org.telegram.ui.iv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.telegram.tgnet.SerializedData;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_iv;
import org.telegram.tlgen.*;
import org.telegram.ui.Components.MarkdownParser;

import java.util.ArrayList;
import java.util.IdentityHashMap;

import kotlin.Pair;
import top.nkbe.niagram.utils.StringUtils;

public class RichMarkdownTableSendTest {

    private static final String USER_MD_TABLE =
        "| 模型 | 主编码能力 | UI开发表现 | 代码重构能力 | 代码研究能力 | 实际速度表现 |\n" +
        "|---|---|---|---|---|---|\n" +
        "| Hydrogen 氢 | 主打轻量快速编码，Terminal-Bench 4.1得分57%，写小脚本、补单元测试、改接口这类短平快任务零卡顿，完全不搞冗余推理 | 改样式、调组件、快速出UI原型手速拉满，迭代速度比老Gemini 3.8 Flash快2.5倍，改完直接就能预览 | 只能搞定小模块局部重构，大工程跨文件重构容易漏逻辑，不适合复杂项目 | 快速查代码片段、定位简单bug、批量提取代码特征完全够用，深度分析就拉胯 | 四款里最快，单任务平均耗时15.2分钟，low档下几乎秒出结果，高并发场景下延迟最低 |\n" +
        "| Neon 氖 | 官方认证的编程综合天花板，Coding Agent指数直接拿了第一，接手陌生代码库、跨文件开发核心功能、日常改bug全是主力，是绝大多数开发者的首选 | 能直接输出完整高保真UI方案，自动适配多端样式，连交互细节、动效逻辑都能给你写得明明白白，不用反复改需求 | 重构能力拉满，多文件工程级重构、模块拆分、老项目技术栈迁移都能一次跑通，很少出逻辑冲突 | 读百万行级代码库、梳理全链路调用关系、排查中等难度隐蔽bug的能力比Carbon还顺手，上下文压缩做得特别好，不会乱读冗余文件 | 速度是Carbon的3倍，单任务平均耗时21.5分钟，比老旗舰Argon还快，兼顾深度和效率，完全不会像Carbon那样磨磨唧唧半天出不来结果 |\n" +
        "| Carbon 碳 | 谷歌定义的最强旗舰，专门啃最难的长周期编码硬骨头，底层架构从零搭建、高并发死锁排查、安全漏洞深度审计这类极限任务全靠它 | UI方面不是它的长项，只能输出基础框架，细节打磨远不如Neon，没必要用它做UI开发 | 重型全量重构的天花板，超大型项目全链路重构、底层核心模块重写、跨多依赖包的大版本迁移，它能花大量时间反复推演验证，几乎不会出致命逻辑错误 | 开放式代码研究、前沿算法复现、极端复杂漏洞溯源的能力是四款里的天花板，愿意投入最多的推理token去深挖细节，连藏在代码最深处的暗坑都能给你揪出来 | 四款里最慢，单任务平均耗时36.6分钟，思考深度拉满所以出结果特别磨叽，非极限任务完全没必要用它 |\n" +
        "| Argon 氩（即将下架） | 初代前沿工程模型，编码能力中规中矩，现在已经被Neon全方位吊打，谷歌已经把它从官方推荐列表里撤下来了 | UI表现平平，输出的样式经常有兼容性问题，远不如新出的两款模型顺手 | 重构能力比Hydrogen强，但完全打不过Neon，token消耗还比Carbon更省，只有老存量流程还在继续用 | 它的最大亮点是幻觉率只有4%，是四款里最低的，查代码事实几乎不会瞎编，适合对准确率要求极高的合规类代码审计 | 单任务平均耗时29.5分钟，速度卡在Carbon和Neon中间，现在12月之后价格直接翻倍，性价比彻底没了 |";

    private static final String[][] EXPECTED_CELLS = new String[][]{
        {"模型", "主编码能力", "UI开发表现", "代码重构能力", "代码研究能力", "实际速度表现"},
        {"Hydrogen 氢", "主打轻量快速编码，Terminal-Bench 4.1得分57%，写小脚本、补单元测试、改接口这类短平快任务零卡顿，完全不搞冗余推理", "改样式、调组件、快速出UI原型手速拉满，迭代速度比老Gemini 3.8 Flash快2.5倍，改完直接就能预览", "只能搞定小模块局部重构，大工程跨文件重构容易漏逻辑，不适合复杂项目", "快速查代码片段、定位简单bug、批量提取代码特征完全够用，深度分析就拉胯", "四款里最快，单任务平均耗时15.2分钟，low档下几乎秒出结果，高并发场景下延迟最低"},
        {"Neon 氖", "官方认证的编程综合天花板，Coding Agent指数直接拿了第一，接手陌生代码库、跨文件开发核心功能、日常改bug全是主力，是绝大多数开发者的首选", "能直接输出完整高保真UI方案，自动适配多端样式，连交互细节、动效逻辑都能给你写得明明白白，不用反复改需求", "重构能力拉满，多文件工程级重构、模块拆分、老项目技术栈迁移都能一次跑通，很少出逻辑冲突", "读百万行级代码库、梳理全链路调用关系、排查中等难度隐蔽bug的能力比Carbon还顺手，上下文压缩做得特别好，不会乱读冗余文件", "速度是Carbon的3倍，单任务平均耗时21.5分钟，比老旗舰Argon还快，兼顾深度和效率，完全不会像Carbon那样磨磨唧唧半天出不来结果"},
        {"Carbon 碳", "谷歌定义的最强旗舰，专门啃最难的长周期编码硬骨头，底层架构从零搭建、高并发死锁排查、安全漏洞深度审计这类极限任务全靠它", "UI方面不是它的长项，只能输出基础框架，细节打磨远不如Neon，没必要用它做UI开发", "重型全量重构的天花板，超大型项目全链路重构、底层核心模块重写、跨多依赖包的大版本迁移，它能花大量时间反复推演验证，几乎不会出致命逻辑错误", "开放式代码研究、前沿算法复现、极端复杂漏洞溯源的能力是四款里的天花板，愿意投入最多的推理token去深挖细节，连藏在代码最深处的暗坑都能给你揪出来", "四款里最慢，单任务平均耗时36.6分钟，思考深度拉满所以出结果特别磨叽，非极限任务完全没必要用它"},
        {"Argon 氩（即将下架）", "初代前沿工程模型，编码能力中规中矩，现在已经被Neon全方位吊打，谷歌已经把它从官方推荐列表里撤下来了", "UI表现平平，输出的样式经常有兼容性问题，远不如新出的两款模型顺手", "重构能力比Hydrogen强，但完全打不过Neon，token消耗还比Carbon更省，只有老存量流程还在继续用", "它的最大亮点是幻觉率只有4%，是四款里最低的，查代码事实几乎不会瞎编，适合对准确率要求极高的合规类代码审计", "单任务平均耗时29.5分钟，速度卡在Carbon和Neon中间，现在12月之后价格直接翻倍，性价比彻底没了"}
    };

    @Test
    public void parsesUserMarkdownComparisonTableWithoutLoss() {
        assertTrue(MarkdownParser.containsMarkdownTable(USER_MD_TABLE));

        final TLGen_RichMessage rich = MarkdownParser.parseRichMessage(USER_MD_TABLE);
        assertNotNull(rich);
        assertEquals(1, rich.blocks.size());
        assertTrue(rich.blocks.get(0) instanceof TL_iv.pageBlockTable);

        final TL_iv.pageBlockTable table = (TL_iv.pageBlockTable) rich.blocks.get(0);
        assertEquals(5, table.rows.size());
        for (int r = 0; r < table.rows.size(); r++) {
            final TLGen_PageTableRow row = table.rows.get(r);
            assertEquals(6, row.cells.size());
            for (int c = 0; c < row.cells.size(); c++) {
                final TLGen_PageTableCell cell = row.cells.get(c);
                assertEquals(r == 0, cell.header);
                if (r == 0) {
                    assertTrue(cell.text instanceof TL_iv.textBold);
                }
                assertEquals(EXPECTED_CELLS[r][c], TableModel.readPlainText(cell));
            }
        }

        // Verify clearing parentRichText cycle pointers traverses inside pageTableRow/pageTableCell.
        final TL_iv.textPlain dummyParent = new TL_iv.textPlain();
        dummyParent.text = "parent";
        table.rows.get(1).cells.get(2).text.parentRichText = dummyParent;
        RichMessageConvert.clearRichTextParentsInBlock(table, new IdentityHashMap<>());
        for (int r = 0; r < table.rows.size(); r++) {
            for (int c = 0; c < table.rows.get(r).cells.size(); c++) {
                assertNull(table.rows.get(r).cells.get(c).text.parentRichText);
            }
        }

        final TableModel model = new TableModel(table);
        assertEquals(5, model.rowCount);
        assertEquals(6, model.colCount);

        TableModel.normalizeForSend(table);
        final RichEditorLimits limits = RichEditorLimits.measure(rich.blocks, 0);
        assertEquals(6, limits.tableCols);
        assertEquals(6, limits.blocks);
        assertTrue(limits.length > 800 && limits.length < 32768);

        final TLGen_InputRichMessage_inputRichMessage input = new TLGen_InputRichMessage_inputRichMessage();
        input.rtl = false;
        input.blocks = rich.blocks;
        final SerializedData writeData = new SerializedData();
        input.serializeToStream(writeData);
        final byte[] serialized = writeData.toByteArray();
        writeData.cleanup();
        assertTrue(serialized.length > 0);

        final SerializedData readData = new SerializedData(serialized);
        final TLGen_InputRichMessage_inputRichMessage decoded = (TLGen_InputRichMessage_inputRichMessage) TLGen_InputRichMessage.TLdeserialize(readData, readData.readInt32(true), true);
        readData.cleanup();
        assertNotNull(decoded);
        assertEquals(1, decoded.blocks.size());
        assertTrue(decoded.blocks.get(0) instanceof TL_iv.pageBlockTable);
        final TL_iv.pageBlockTable decodedTable = (TL_iv.pageBlockTable) decoded.blocks.get(0);
        assertEquals(5, decodedTable.rows.size());
        for (int r = 0; r < decodedTable.rows.size(); r++) {
            assertEquals(6, decodedTable.rows.get(r).cells.size());
            for (int c = 0; c < 6; c++) {
                assertEquals(EXPECTED_CELLS[r][c], TableModel.readPlainText(decodedTable.rows.get(r).cells.get(c)));
            }
        }

        // Also verify TL_messages_sendMessage encodes FLAG_23 and non-empty TL_inputRichMessage payload.
        final TLRPC.TL_messages_sendMessage reqSend = new TLRPC.TL_messages_sendMessage();
        reqSend.peer = new TLGen_InputPeer_inputPeerSelf();
        reqSend.message = "";
        reqSend.random_id = 42L;
        reqSend.rich_message = input;
        final SerializedData reqData = new SerializedData();
        reqSend.serializeToStream(reqData);
        final byte[] reqBytes = reqData.toByteArray();
        reqData.cleanup();
        assertTrue((reqSend.flags & TLObject.FLAG_23) != 0);
        assertTrue(reqBytes.length > serialized.length);
    }

    @Test
    public void simpleMessageConversionPreservesTableCells() {
        final TLGen_RichMessage rich = MarkdownParser.parseRichMessage(USER_MD_TABLE);
        assertNotNull(rich);

        final ArrayList<BlockRow> rows = new ArrayList<>();
        RichEditorListView.flattenBlocks(rows, rich.blocks);
        assertEquals(1, rows.size());
        assertTrue(RichMessageConvert.isLossy(rows));

        final String text = RichMessageConvert.rowsToPlainSimpleMessage(rows);
        assertNotNull(text);
        assertFalse(text.isEmpty());
        assertTrue(text.contains("  |  "));
        assertEquals(5, text.split("\n").length);
        for (String header : EXPECTED_CELLS[0]) {
            assertTrue("Missing header: " + header, text.contains(header));
        }
        assertTrue(text.contains("Hydrogen 氢"));
        assertTrue(text.contains("Terminal-Bench 4.1得分57%"));
        assertTrue(text.contains("Neon 氖"));
        assertTrue(text.contains("Coding Agent指数"));
        assertTrue(text.contains("Carbon 碳"));
        assertTrue(text.contains("36.6分钟"));
        assertTrue(text.contains("Argon 氩（即将下架）"));
        assertTrue(text.contains("幻觉率只有4%"));
    }

    @Test
    public void surroundingTextAndCodeFenceTableDetection() {
        assertFalse(MarkdownParser.containsMarkdownTable("```\n| a | b |\n|---|---|\n| 1 | 2 |\n```"));

        final TLGen_RichMessage rich = MarkdownParser.parseRichMessage(null, "我想發下面的內容\n\n" + USER_MD_TABLE, null);
        assertNotNull(rich);
        assertEquals(2, rich.blocks.size());
        assertTrue(rich.blocks.get(0) instanceof TL_iv.pageBlockParagraph);
        assertTrue(rich.blocks.get(1) instanceof TL_iv.pageBlockTable);
        assertEquals("我想發下面的內容", RichTextStyle.plainOf(rich.blocks.get(0).text));
    }

    @Test
    public void panguSpacingHandlesNullAndMixedChineseEnglishSafely() {
        final Pair<String, ArrayList<TLRPC.MessageEntity>> nullPair = StringUtils.spacingText(null, null);
        assertEquals("", nullPair.getFirst());
        assertFalse(StringUtils.canUsePangu(null));

        final Pair<String, ArrayList<TLRPC.MessageEntity>> spaced = StringUtils.spacingText("Terminal-Bench 4.1得分57%", null);
        assertEquals("Terminal-Bench 4.1\u2009得分\u200957%", spaced.getFirst());
    }

    @Test
    public void cloneRichMessageDeepCopiesWithoutMutatingOriginal() {
        assertNull(RichMessageConvert.cloneRichMessage(null));

        final TLGen_RichMessage original = MarkdownParser.parseRichMessage(USER_MD_TABLE);
        assertNotNull(original);

        final TL_iv.pageBlockParagraph para = new TL_iv.pageBlockParagraph();
        final TL_iv.textPlain plain = new TL_iv.textPlain();
        plain.text = "original paragraph";
        para.text = plain;
        original.blocks.add(0, para);

        final TLGen_RichMessage cloned = RichMessageConvert.cloneRichMessage(original);
        assertNotNull(cloned);
        assertNotSame(original, cloned);
        assertEquals(original.blocks.size(), cloned.blocks.size());
        assertTrue(cloned.blocks.get(0) instanceof TL_iv.pageBlockParagraph);
        assertTrue(cloned.blocks.get(1) instanceof TL_iv.pageBlockTable);

        final TL_iv.pageBlockParagraph clonedPara = (TL_iv.pageBlockParagraph) cloned.blocks.get(0);
        final TL_iv.textPlain mutatedPlain = new TL_iv.textPlain();
        mutatedPlain.text = "edited paragraph";
        clonedPara.text = mutatedPlain;

        final TL_iv.pageBlockTable clonedTable = (TL_iv.pageBlockTable) cloned.blocks.get(1);
        final TL_iv.textPlain mutatedCell = new TL_iv.textPlain();
        mutatedCell.text = "edited cell";
        clonedTable.rows.get(1).cells.get(0).text = mutatedCell;

        assertEquals("original paragraph", RichTextStyle.plainOf(original.blocks.get(0).text));
        assertEquals(EXPECTED_CELLS[1][0], TableModel.readPlainText(((TL_iv.pageBlockTable) original.blocks.get(1)).rows.get(1).cells.get(0)));
    }

    @Test
    public void editMessageSerializesInputRichMessageWithFlag23() {
        final TLGen_RichMessage rich = MarkdownParser.parseRichMessage(USER_MD_TABLE);
        assertNotNull(rich);

        final TLGen_InputRichMessage_inputRichMessage input = new TLGen_InputRichMessage_inputRichMessage();
        input.rtl = false;
        input.blocks = rich.blocks;

        final TLMethod_messages_editMessage req = new TLMethod_messages_editMessage();
        req.peer = new TLGen_InputPeer_inputPeerSelf();
        req.id = 42;
        req.rich_message = input;

        final SerializedData reqData = new SerializedData();
        req.serializeToStream(reqData);
        final byte[] reqBytes = reqData.toByteArray();
        reqData.cleanup();

        assertTrue((req.flags & TLObject.FLAG_23) != 0);
        assertTrue(reqBytes.length > 0);
    }
}
