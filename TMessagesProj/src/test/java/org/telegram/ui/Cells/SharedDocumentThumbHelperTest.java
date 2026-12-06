package org.telegram.ui.Cells;

import org.junit.Test;
import org.telegram.tgnet.TLRPC;

import java.util.ArrayList;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

public class SharedDocumentThumbHelperTest {

    private static TLRPC.TL_photoStrippedSize strippedSize() {
        TLRPC.TL_photoStrippedSize s = new TLRPC.TL_photoStrippedSize();
        s.type = "i";
        s.bytes = new byte[]{1, 20, 20};
        return s;
    }

    private static TLRPC.TL_photoSize photoSize(String type, int w, int h) {
        TLRPC.TL_photoSize s = new TLRPC.TL_photoSize();
        s.type = type;
        s.w = w;
        s.h = h;
        s.size = w * h;
        s.location = new TLRPC.TL_fileLocationToBeDeprecated();
        return s;
    }

    private static TLRPC.TL_photoSizeEmpty emptySize() {
        TLRPC.TL_photoSizeEmpty s = new TLRPC.TL_photoSizeEmpty();
        s.type = "";
        return s;
    }

    @Test
    public void altDocumentEmptyThumbs_fallsBackToOriginalDocumentThumbs() {
        TLRPC.TL_document altDoc = new TLRPC.TL_document();
        TLRPC.TL_document originalDoc = new TLRPC.TL_document();
        TLRPC.PhotoSize stripped = strippedSize();
        TLRPC.PhotoSize medium = photoSize("m", 320, 180);
        originalDoc.thumbs.add(stripped);
        originalDoc.thumbs.add(medium);

        SharedDocumentThumbHelper.ThumbPlan plan = SharedDocumentThumbHelper.resolveThumbPlan(
                true,
                null,
                originalDoc.thumbs,
                originalDoc,
                originalDoc,
                altDoc,
                true,
                "/storage/video.mp4",
                null,
                null
        );

        assertTrue(plan.showThumb);
        assertFalse(plan.needsQualityThumb);
        assertSame(medium, plan.bigThumb);
        assertSame(stripped, plan.smallThumb);
        assertSame(originalDoc, plan.thumbOwner);
        assertNull(plan.directImagePath);
        assertTrue(plan.useMessageStrippedThumb);
    }

    @Test
    public void videoCoverPhoto_takesPriorityOverDocumentThumbs() {
        TLRPC.TL_document doc = new TLRPC.TL_document();
        doc.thumbs.add(photoSize("m", 320, 180));

        TLRPC.TL_photo cover = new TLRPC.TL_photo();
        TLRPC.PhotoSize coverStripped = strippedSize();
        TLRPC.PhotoSize coverBig = photoSize("m", 320, 180);
        cover.sizes.add(coverStripped);
        cover.sizes.add(coverBig);

        SharedDocumentThumbHelper.ThumbPlan plan = SharedDocumentThumbHelper.resolveThumbPlan(
                true,
                cover,
                cover.sizes,
                cover,
                doc,
                doc,
                true,
                "/storage/video.mp4",
                null,
                null
        );

        assertTrue(plan.showThumb);
        assertSame(cover, plan.thumbOwner);
        assertSame(coverBig, plan.bigThumb);
        assertSame(coverStripped, plan.smallThumb);
        assertNull(plan.directImagePath);
        assertTrue(plan.useMessageStrippedThumb);
    }

    @Test
    public void videoCoverWithSingleLargeSize_preservesBigThumb() {
        TLRPC.TL_photo cover = new TLRPC.TL_photo();
        TLRPC.PhotoSize coverBig = photoSize("m", 320, 180);
        cover.sizes.add(coverBig);

        SharedDocumentThumbHelper.ThumbPlan plan = SharedDocumentThumbHelper.resolveThumbPlan(
                true,
                cover,
                cover.sizes,
                cover,
                null,
                new TLRPC.TL_document(),
                false,
                "/storage/video.mp4",
                null,
                null
        );

        assertTrue(plan.showThumb);
        assertFalse(plan.needsQualityThumb);
        assertSame(cover, plan.thumbOwner);
        assertSame(coverBig, plan.bigThumb);
        assertNull(plan.smallThumb);
        assertNull(plan.directImagePath);
    }

    @Test
    public void strippedOnlyThumbWithLocalVideo_usesVthumbFallback() {
        TLRPC.TL_document doc = new TLRPC.TL_document();
        TLRPC.PhotoSize stripped = strippedSize();
        doc.thumbs.add(stripped);

        SharedDocumentThumbHelper.ThumbPlan plan = SharedDocumentThumbHelper.resolveThumbPlan(
                true,
                null,
                doc.thumbs,
                doc,
                doc,
                doc,
                true,
                "/data/Telegram/Video/clip.mp4",
                null,
                null
        );

        assertTrue(plan.showThumb);
        assertFalse(plan.needsQualityThumb);
        assertNull(plan.bigThumb);
        assertSame(stripped, plan.smallThumb);
        assertSame(doc, plan.thumbOwner);
        assertEquals("vthumb://0:/data/Telegram/Video/clip.mp4", plan.directImagePath);
        assertTrue(plan.useMessageStrippedThumb);
    }

    @Test
    public void strippedOnlyThumbWithoutLocalVideo_requestsQualityThumbWithSmallThumb() {
        TLRPC.TL_document doc = new TLRPC.TL_document();
        TLRPC.PhotoSize stripped = strippedSize();
        doc.thumbs.add(stripped);

        SharedDocumentThumbHelper.ThumbPlan plan = SharedDocumentThumbHelper.resolveThumbPlan(
                true,
                null,
                doc.thumbs,
                doc,
                doc,
                doc,
                true,
                null,
                null,
                null
        );

        assertTrue(plan.showThumb);
        assertTrue(plan.needsQualityThumb);
        assertTrue(plan.shouldGenerateQualityThumb);
        assertNull(plan.bigThumb);
        assertSame(stripped, plan.smallThumb);
        assertNull(plan.directImagePath);
        assertTrue(plan.useMessageStrippedThumb);
    }

    @Test
    public void noServerThumbsWithLocalVideo_showsVthumbInsteadOfFileIcon() {
        TLRPC.TL_document doc = new TLRPC.TL_document();
        doc.thumbs.add(emptySize());

        SharedDocumentThumbHelper.ThumbPlan plan = SharedDocumentThumbHelper.resolveThumbPlan(
                true,
                null,
                null,
                null,
                doc,
                doc,
                false,
                "/data/Telegram/Video/281mb.mkv",
                null,
                null
        );

        assertTrue(plan.showThumb);
        assertFalse(plan.needsQualityThumb);
        assertNull(plan.bigThumb);
        assertNull(plan.smallThumb);
        assertEquals("vthumb://0:/data/Telegram/Video/281mb.mkv", plan.directImagePath);
        assertFalse(plan.useMessageStrippedThumb);
    }

    @Test
    public void noServerThumbsWithCachedQualityThumb_usesCachedQualityThumb() {
        TLRPC.TL_document doc = new TLRPC.TL_document();

        SharedDocumentThumbHelper.ThumbPlan plan = SharedDocumentThumbHelper.resolveThumbPlan(
                true,
                null,
                null,
                null,
                doc,
                doc,
                false,
                null,
                "/data/cache/q_2_12345.jpg",
                null
        );

        assertTrue(plan.showThumb);
        assertEquals("/data/cache/q_2_12345.jpg", plan.directImagePath);
    }

    @Test
    public void nonVideoDocumentWithoutThumbs_keepsDocumentIconPlaceholder() {
        TLRPC.TL_document doc = new TLRPC.TL_document();
        doc.mime_type = "application/pdf";

        SharedDocumentThumbHelper.ThumbPlan plan = SharedDocumentThumbHelper.resolveThumbPlan(
                false,
                null,
                null,
                null,
                doc,
                doc,
                false,
                "/data/Telegram/Documents/report.pdf",
                null,
                null
        );

        assertFalse(plan.showThumb);
        assertNull(plan.directImagePath);
    }

    @Test
    public void ignoresEmptySizeEntriesWhenSelectingClosestThumbs() {
        TLRPC.TL_document doc = new TLRPC.TL_document();
        TLRPC.PhotoSize stripped = strippedSize();
        TLRPC.PhotoSize medium = photoSize("m", 320, 180);
        doc.thumbs.add(emptySize());
        doc.thumbs.add(stripped);
        doc.thumbs.add(medium);

        ArrayList<TLRPC.PhotoSize> photoThumbs = new ArrayList<>();
        photoThumbs.add(emptySize());

        SharedDocumentThumbHelper.ThumbPlan plan = SharedDocumentThumbHelper.resolveThumbPlan(
                true,
                null,
                photoThumbs,
                doc,
                doc,
                doc,
                false,
                null,
                null,
                null
        );

        assertTrue(plan.showThumb);
        assertSame(medium, plan.bigThumb);
        assertSame(stripped, plan.smallThumb);
        assertSame(doc, plan.thumbOwner);
    }

    @Test
    public void videoWithoutThumbsOrLocalFiles_fallsBackToPlaceholder() {
        TLRPC.TL_document doc = new TLRPC.TL_document();
        SharedDocumentThumbHelper.ThumbPlan plan = SharedDocumentThumbHelper.resolveThumbPlan(
                true,
                null,
                null,
                null,
                doc,
                doc,
                false,
                null,
                null,
                null
        );

        assertFalse(plan.showThumb);
        assertNull(plan.directImagePath);
    }
}
