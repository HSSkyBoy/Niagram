package top.nkbe.niagram.helpers;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class LinkPreviewStateHelperTest {

    @Test
    public void shouldEnableWebPageSearchByDefault_respectsChatStatusAndGlobalDefault() {
        assertFalse(LinkPreviewStateHelper.shouldEnableWebPageSearchByDefault(
            LinkPreviewStateHelper.STATUS_DISABLED, false));
        assertFalse(LinkPreviewStateHelper.shouldEnableWebPageSearchByDefault(
            LinkPreviewStateHelper.STATUS_DISABLED, true));

        assertTrue(LinkPreviewStateHelper.shouldEnableWebPageSearchByDefault(
            LinkPreviewStateHelper.STATUS_ENABLED, false));
        assertTrue(LinkPreviewStateHelper.shouldEnableWebPageSearchByDefault(
            LinkPreviewStateHelper.STATUS_ENABLED, true));

        assertTrue(LinkPreviewStateHelper.shouldEnableWebPageSearchByDefault(
            LinkPreviewStateHelper.STATUS_UNSUPPORTED, false));
        assertFalse(LinkPreviewStateHelper.shouldEnableWebPageSearchByDefault(
            LinkPreviewStateHelper.STATUS_UNSUPPORTED, true));
    }

    @Test
    public void shouldSearchWebPagesOnEdit_preservesExistingWebPageAndHonorsDefaultOtherwise() {
        assertFalse(LinkPreviewStateHelper.shouldSearchWebPagesOnEdit(
            false, false, false, LinkPreviewStateHelper.STATUS_ENABLED, false));

        // Existing active link preview keeps searching unless manually removed.
        assertTrue(LinkPreviewStateHelper.shouldSearchWebPagesOnEdit(
            true, false, true, LinkPreviewStateHelper.STATUS_DISABLED, true));
        assertFalse(LinkPreviewStateHelper.shouldSearchWebPagesOnEdit(
            true, true, true, LinkPreviewStateHelper.STATUS_ENABLED, false));

        // Message without an active webpage must obey DisableLinkPreviewByDefault when edited.
        assertFalse(LinkPreviewStateHelper.shouldSearchWebPagesOnEdit(
            false, false, true, LinkPreviewStateHelper.STATUS_DISABLED, true));
        assertTrue(LinkPreviewStateHelper.shouldSearchWebPagesOnEdit(
            false, false, true, LinkPreviewStateHelper.STATUS_ENABLED, true));
    }

    @Test
    public void shouldSearchWebPagesFromDraft_doesNotOverrideDisableSetting() {
        assertFalse(LinkPreviewStateHelper.shouldSearchWebPagesFromDraft(
            false, LinkPreviewStateHelper.STATUS_DISABLED, true));
        assertFalse(LinkPreviewStateHelper.shouldSearchWebPagesFromDraft(
            true, LinkPreviewStateHelper.STATUS_ENABLED, false));
        assertTrue(LinkPreviewStateHelper.shouldSearchWebPagesFromDraft(
            false, LinkPreviewStateHelper.STATUS_ENABLED, false));
    }
}
