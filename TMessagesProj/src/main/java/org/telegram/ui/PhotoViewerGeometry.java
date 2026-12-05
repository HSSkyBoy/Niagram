package org.telegram.ui;

/**
 * Pure layout, viewport-visibility, and thumbnail draw-region geometry helpers for
 * {@link PhotoViewer} and {@link ChatActivity} media transitions.
 */
public final class PhotoViewerGeometry {

    private PhotoViewerGeometry() {
    }

    /**
     * Resolves the source thumbnail draw region for a PhotoViewer transition.
     * Ensures stale/empty rects fall back cleanly while preserving aspect-fit letterboxing.
     */
    public static void resolveDrawRegion(
            boolean isAspectFit,
            boolean hasRaw,
            float rawLeft,
            float rawTop,
            float rawRight,
            float rawBottom,
            float ix,
            float iy,
            float iw,
            float ih,
            float bw,
            float bh,
            float[] outRect) {
        if (iw > 0f && ih > 0f) {
            final boolean validRaw;
            if (hasRaw && rawRight > rawLeft && rawBottom > rawTop) {
                if (isAspectFit) {
                    validRaw = rawLeft >= ix - 1f && rawRight <= ix + iw + 1f
                            && rawTop >= iy - 1f && rawBottom <= iy + ih + 1f;
                } else {
                    validRaw = rawLeft <= ix + 1f && rawRight >= ix + iw - 1f
                            && rawTop <= iy + 1f && rawBottom >= iy + ih - 1f;
                }
            } else {
                validRaw = false;
            }
            if (!validRaw) {
                if (bw > 0f && bh > 0f) {
                    if (isAspectFit) {
                        float scale = Math.min(iw / bw, ih / bh);
                        float dw = bw * scale;
                        float dh = bh * scale;
                        float dx = (iw - dw) / 2f;
                        float dy = (ih - dh) / 2f;
                        outRect[0] = ix + dx;
                        outRect[1] = iy + dy;
                        outRect[2] = ix + dx + dw;
                        outRect[3] = iy + dy + dh;
                        return;
                    } else {
                        float scaleW = bw / iw;
                        float scaleH = bh / ih;
                        if (bw / scaleH > iw) {
                            float dw = bw / scaleH;
                            outRect[0] = ix - (dw - iw) / 2f;
                            outRect[1] = iy;
                            outRect[2] = ix + (dw + iw) / 2f;
                            outRect[3] = iy + ih;
                        } else {
                            float dh = bh / scaleW;
                            outRect[0] = ix;
                            outRect[1] = iy - (dh - ih) / 2f;
                            outRect[2] = ix + iw;
                            outRect[3] = iy + (dh + ih) / 2f;
                        }
                        return;
                    }
                }
                outRect[0] = ix;
                outRect[1] = iy;
                outRect[2] = ix + iw;
                outRect[3] = iy + ih;
                return;
            }
        }
        if (hasRaw) {
            outRect[0] = rawLeft;
            outRect[1] = rawTop;
            outRect[2] = rawRight;
            outRect[3] = rawBottom;
        } else {
            outRect[0] = 0f;
            outRect[1] = 0f;
            outRect[2] = 0f;
            outRect[3] = 0f;
        }
    }

    public static int computeContainerBottomPadding(int bottomInset, int bottomNavigationBarInset) {
        return Math.max(0, bottomInset - bottomNavigationBarInset);
    }

    public static boolean shouldResetZoomOnLayout(boolean changed, boolean dontResetZoomOnFirstLayout, int animationInProgress) {
        return changed && !dontResetZoomOnFirstLayout && animationInProgress == 0;
    }

    public static int computeLeftInsetTranslationDelta(int oldLeftInset, int newLeftInset, int animationInProgress) {
        return (animationInProgress == 1 || animationInProgress == 3) ? (newLeftInset - oldLeftInset) : 0;
    }

    /**
     * Returns true when a media tile is already predominantly visible inside the chat viewport,
     * so closing PhotoViewer should not re-center or jump the chat list.
     */
    public static boolean isMediaRectVisibleInViewport(
            float mediaTop,
            float mediaBottom,
            float viewportTop,
            float viewportBottom) {
        if (viewportBottom <= viewportTop) {
            return true;
        }
        float mediaHeight = mediaBottom - mediaTop;
        if (mediaHeight <= 0f) {
            return mediaTop >= viewportTop && mediaTop <= viewportBottom;
        }
        float overlap = Math.min(mediaBottom, viewportBottom) - Math.max(mediaTop, viewportTop);
        if (overlap <= 0f) {
            return false;
        }
        float viewportHeight = viewportBottom - viewportTop;
        return overlap >= Math.min(mediaHeight, viewportHeight) * 0.5f;
    }
}
