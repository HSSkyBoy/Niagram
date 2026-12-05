package org.telegram.ui;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class PhotoViewerGeometryTest {

    @Test
    public void resolveDrawRegion_preservesValidAspectFitLetterbox() {
        float[] out = new float[4];
        PhotoViewerGeometry.resolveDrawRegion(
                true,
                true,
                25f, 10f, 175f, 190f,
                0f, 10f, 200f, 180f,
                300f, 360f,
                out
        );
        assertEquals(25f, out[0], 0.001f);
        assertEquals(10f, out[1], 0.001f);
        assertEquals(175f, out[2], 0.001f);
        assertEquals(190f, out[3], 0.001f);
    }

    @Test
    public void resolveDrawRegion_computesAspectFitFallbackWhenEmpty() {
        float[] out = new float[4];
        PhotoViewerGeometry.resolveDrawRegion(
                true,
                false,
                0f, 0f, 0f, 0f,
                10f, 20f, 200f, 100f,
                100f, 100f,
                out
        );
        assertEquals(60f, out[0], 0.001f);
        assertEquals(20f, out[1], 0.001f);
        assertEquals(160f, out[2], 0.001f);
        assertEquals(120f, out[3], 0.001f);
    }

    @Test
    public void resolveDrawRegion_computesCenterCropFallbackWhenStale() {
        float[] out = new float[4];
        PhotoViewerGeometry.resolveDrawRegion(
                false,
                true,
                0f, 0f, 0f, 0f,
                100f, 50f, 200f, 200f,
                400f, 200f,
                out
        );
        assertEquals(0f, out[0], 0.001f);
        assertEquals(50f, out[1], 0.001f);
        assertEquals(400f, out[2], 0.001f);
        assertEquals(250f, out[3], 0.001f);
    }

    @Test
    public void containerBottomPaddingAndZoomResetGuards() {
        assertEquals(0, PhotoViewerGeometry.computeContainerBottomPadding(84, 84));
        assertEquals(720, PhotoViewerGeometry.computeContainerBottomPadding(804, 84));
        assertEquals(0, PhotoViewerGeometry.computeContainerBottomPadding(40, 84));

        assertFalse(PhotoViewerGeometry.shouldResetZoomOnLayout(true, false, 1));
        assertFalse(PhotoViewerGeometry.shouldResetZoomOnLayout(true, false, 3));
        assertFalse(PhotoViewerGeometry.shouldResetZoomOnLayout(true, true, 0));
        assertFalse(PhotoViewerGeometry.shouldResetZoomOnLayout(false, false, 0));
        assertTrue(PhotoViewerGeometry.shouldResetZoomOnLayout(true, false, 0));

        assertEquals(0, PhotoViewerGeometry.computeLeftInsetTranslationDelta(64, 64, 1));
        assertEquals(-64, PhotoViewerGeometry.computeLeftInsetTranslationDelta(64, 0, 3));
        assertEquals(0, PhotoViewerGeometry.computeLeftInsetTranslationDelta(0, 64, 0));
    }

    @Test
    public void isMediaRectVisibleInViewport_preventsJumpingVisibleGroupedTiles() {
        // Case 5157: bottom grouped tile (9 of 11) is fully inside viewport -> do not scroll.
        assertTrue(PhotoViewerGeometry.isMediaRectVisibleInViewport(1200f, 1600f, 320f, 1800f));
        // Case 5158: top grouped tile mostly visible right below top bar -> do not scroll.
        assertTrue(PhotoViewerGeometry.isMediaRectVisibleInViewport(300f, 700f, 340f, 1800f));
        // Barely peeking at bottom edge (<50% visible) -> allow scroll on close.
        assertFalse(PhotoViewerGeometry.isMediaRectVisibleInViewport(1750f, 2050f, 320f, 1800f));
        // Completely above viewport -> allow scroll on close.
        assertFalse(PhotoViewerGeometry.isMediaRectVisibleInViewport(0f, 280f, 320f, 1800f));
    }
}
