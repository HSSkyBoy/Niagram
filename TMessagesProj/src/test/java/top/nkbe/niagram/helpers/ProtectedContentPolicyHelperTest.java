package top.nkbe.niagram.helpers;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ProtectedContentPolicyHelperTest {

    @Test
    public void shouldBlockNoForwards_respectsAllowCopyProtectedContentSetting() {
        assertFalse(ProtectedContentPolicyHelper.shouldBlockNoForwards(false, false));
        assertFalse(ProtectedContentPolicyHelper.shouldBlockNoForwards(false, true));
        assertTrue(ProtectedContentPolicyHelper.shouldBlockNoForwards(true, false));
        assertFalse(ProtectedContentPolicyHelper.shouldBlockNoForwards(true, true));
    }

    @Test
    public void canSaveSelectedMessage_allowsProtectedDocumentsWhenSettingEnabled() {
        // Peer-level noforwards (protected group/channel)
        assertTrue(ProtectedContentPolicyHelper.canSaveSelectedMessage(true, false, false, false, true));
        assertFalse(ProtectedContentPolicyHelper.canSaveSelectedMessage(true, false, false, false, false));

        // Message-level noforwards (single restricted file message)
        assertTrue(ProtectedContentPolicyHelper.canSaveSelectedMessage(false, true, false, false, true));
        assertFalse(ProtectedContentPolicyHelper.canSaveSelectedMessage(false, true, false, false, false));

        // Both peer and message noforwards
        assertTrue(ProtectedContentPolicyHelper.canSaveSelectedMessage(true, true, false, false, true));
        assertFalse(ProtectedContentPolicyHelper.canSaveSelectedMessage(true, true, false, false, false));

        // Normal unprotected message always saveable
        assertTrue(ProtectedContentPolicyHelper.canSaveSelectedMessage(false, false, false, false, false));
        assertTrue(ProtectedContentPolicyHelper.canSaveSelectedMessage(false, false, false, false, true));
    }

    @Test
    public void canSaveSelectedMessage_stillExcludesViewOnceAudioAndRoundVideo() {
        assertFalse(ProtectedContentPolicyHelper.canSaveSelectedMessage(false, false, true, false, true));
        assertFalse(ProtectedContentPolicyHelper.canSaveSelectedMessage(false, false, false, true, true));
        assertFalse(ProtectedContentPolicyHelper.canSaveSelectedMessage(true, true, true, false, true));
        assertFalse(ProtectedContentPolicyHelper.canSaveSelectedMessage(true, true, false, true, true));
    }

    @Test
    public void canSaveRichDocument_allowsProtectedContentWhenEnabledAndPreservesOtherGuards() {
        // Protected chat/message rich document
        assertTrue(ProtectedContentPolicyHelper.canSaveRichDocument(true, false, true, false, false, true));
        assertTrue(ProtectedContentPolicyHelper.canSaveRichDocument(true, false, false, true, false, true));
        assertFalse(ProtectedContentPolicyHelper.canSaveRichDocument(true, false, true, false, false, false));
        assertFalse(ProtectedContentPolicyHelper.canSaveRichDocument(true, false, false, true, false, false));

        // Normal rich document
        assertTrue(ProtectedContentPolicyHelper.canSaveRichDocument(true, false, false, false, false, false));

        // Missing owner, scheduled mode, or paid media always rejected
        assertFalse(ProtectedContentPolicyHelper.canSaveRichDocument(false, false, false, false, false, true));
        assertFalse(ProtectedContentPolicyHelper.canSaveRichDocument(true, true, false, false, false, true));
        assertFalse(ProtectedContentPolicyHelper.canSaveRichDocument(true, false, false, false, true, true));
    }

    @Test
    public void shouldForceOpenInPhotoViewer_preservesPreviewAndRespectsSetting() {
        // Previewable documents always open in PhotoViewer
        assertTrue(ProtectedContentPolicyHelper.shouldForceOpenInPhotoViewer(true, false, false, true));
        assertTrue(ProtectedContentPolicyHelper.shouldForceOpenInPhotoViewer(true, true, true, true));

        // Non-previewable protected files only forced into PhotoViewer when override is disabled
        assertFalse(ProtectedContentPolicyHelper.shouldForceOpenInPhotoViewer(false, true, false, true));
        assertFalse(ProtectedContentPolicyHelper.shouldForceOpenInPhotoViewer(false, false, true, true));
        assertTrue(ProtectedContentPolicyHelper.shouldForceOpenInPhotoViewer(false, true, false, false));
        assertTrue(ProtectedContentPolicyHelper.shouldForceOpenInPhotoViewer(false, false, true, false));

        // Non-previewable normal files open externally
        assertFalse(ProtectedContentPolicyHelper.shouldForceOpenInPhotoViewer(false, false, false, false));
        assertFalse(ProtectedContentPolicyHelper.shouldForceOpenInPhotoViewer(false, false, false, true));
    }
}
