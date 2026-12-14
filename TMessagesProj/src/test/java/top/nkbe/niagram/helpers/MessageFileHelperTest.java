package top.nkbe.niagram.helpers;

import org.junit.Test;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_iv;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class MessageFileHelperTest {

    @Test
    public void collectDocuments_deduplicatesMediaAltWebpageAndRichDocuments() {
        TLRPC.TL_message message = new TLRPC.TL_message();
        message.media = new TLRPC.TL_messageMediaDocument();

        TLRPC.TL_document primaryDoc = new TLRPC.TL_document();
        primaryDoc.id = 1001L;
        message.media.document = primaryDoc;

        TLRPC.TL_document duplicateById = new TLRPC.TL_document();
        duplicateById.id = 1001L;

        TLRPC.TL_document altDoc = new TLRPC.TL_document();
        altDoc.id = 1002L;
        message.media.alt_documents.add(primaryDoc);
        message.media.alt_documents.add(duplicateById);
        message.media.alt_documents.add(altDoc);

        TLRPC.TL_webPage webPage = new TLRPC.TL_webPage();
        TLRPC.TL_document webDoc = new TLRPC.TL_document();
        webDoc.id = 1003L;
        webPage.document = webDoc;
        message.media.webpage = webPage;

        TL_iv.RichMessage rich = new TL_iv.RichMessage();
        TLRPC.TL_document richDoc1 = new TLRPC.TL_document();
        richDoc1.id = 1004L;
        TLRPC.TL_document richDocDuplicate = new TLRPC.TL_document();
        richDocDuplicate.id = 1002L;
        rich.documents.add(richDoc1);
        rich.documents.add(richDocDuplicate);
        message.rich_message = rich;

        List<TLRPC.Document> collected = MessageFileHelper.collectDocuments(message);
        assertEquals(4, collected.size());
        assertEquals(1001L, collected.get(0).id);
        assertEquals(1002L, collected.get(1).id);
        assertEquals(1003L, collected.get(2).id);
        assertEquals(1004L, collected.get(3).id);
    }

    @Test
    public void collectPhotos_deduplicatesMediaWebpageAndRichPhotos() {
        TLRPC.TL_message message = new TLRPC.TL_message();
        message.media = new TLRPC.TL_messageMediaPhoto();

        TLRPC.TL_photo photo1 = new TLRPC.TL_photo();
        photo1.id = 2001L;
        message.media.photo = photo1;

        TLRPC.TL_webPage webPage = new TLRPC.TL_webPage();
        TLRPC.TL_photo webPhotoDup = new TLRPC.TL_photo();
        webPhotoDup.id = 2001L;
        webPage.photo = webPhotoDup;
        message.media.webpage = webPage;

        TL_iv.RichMessage rich = new TL_iv.RichMessage();
        TLRPC.TL_photo richPhoto = new TLRPC.TL_photo();
        richPhoto.id = 2002L;
        rich.photos.add(richPhoto);
        rich.photos.add(photo1);
        message.rich_message = rich;

        List<TLRPC.Photo> collected = MessageFileHelper.collectPhotos(message);
        assertEquals(2, collected.size());
        assertEquals(2001L, collected.get(0).id);
        assertEquals(2002L, collected.get(1).id);
    }

    @Test
    public void collectDocumentTempFiles_addsExpectedSiblingsAndSkipsInvalidDocs() {
        File tempDir = new File("tmp-cache");
        TLRPC.TL_document doc = new TLRPC.TL_document();
        doc.dc_id = 2;
        doc.id = 987654321L;

        List<File> out = new ArrayList<>();
        MessageFileHelper.collectDocumentTempFiles(tempDir, doc, out);

        assertEquals(7, out.size());
        assertTrue(out.contains(new File(tempDir, "2_987654321.temp")));
        assertTrue(out.contains(new File(tempDir, "2_987654321.temp.gz")));
        assertTrue(out.contains(new File(tempDir, "2_987654321.temp.enc")));
        assertTrue(out.contains(new File(tempDir, "2_987654321_64.iv")));
        assertTrue(out.contains(new File(tempDir, "2_987654321_64.iv.enc")));
        assertTrue(out.contains(new File(tempDir, "2_987654321_64.pt")));
        assertTrue(out.contains(new File(tempDir, "2_987654321_64.preload")));

        List<File> emptyOut = new ArrayList<>();
        TLRPC.TL_document invalidDoc = new TLRPC.TL_document();
        MessageFileHelper.collectDocumentTempFiles(tempDir, invalidDoc, emptyOut);
        assertTrue(emptyOut.isEmpty());
    }

    @Test
    public void hasClearableFile_handlesRichPostsPartialDownloadsFontsAndPlainText() {
        TLRPC.TL_message plainMessage = new TLRPC.TL_message();
        assertFalse(MessageFileHelper.hasClearableFile(0, plainMessage, false, 0, false, false));

        assertTrue(MessageFileHelper.hasClearableFile(0, plainMessage, false, 4096, false, false));
        assertTrue(MessageFileHelper.hasClearableFile(0, plainMessage, false, 0, true, false));
        assertTrue(MessageFileHelper.hasClearableFile(0, plainMessage, false, 0, false, true));

        assertTrue(MessageFileHelper.hasClearableFile(MessageFileHelper.MESSAGE_TYPE_FONT, plainMessage, false, 0, false, false));
        assertFalse(MessageFileHelper.hasClearableFile(MessageFileHelper.MESSAGE_TYPE_FILE, plainMessage, false, 0, false, false));
        assertTrue(MessageFileHelper.hasClearableFile(MessageFileHelper.MESSAGE_TYPE_FILE, plainMessage, true, 0, false, false));

        TLRPC.TL_message richMessage = new TLRPC.TL_message();
        richMessage.rich_message = new TL_iv.RichMessage();
        TLRPC.TL_document richDoc = new TLRPC.TL_document();
        richDoc.id = 55L;
        richMessage.rich_message.documents.add(richDoc);
        assertTrue(MessageFileHelper.hasClearableFile(0, richMessage, false, 0, false, false));
    }
}
