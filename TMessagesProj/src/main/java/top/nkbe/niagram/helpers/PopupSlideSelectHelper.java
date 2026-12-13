package top.nkbe.niagram.helpers;

/**
 * Pure touch-threshold helpers for popup menu drag/slide-to-select gestures.
 */
public final class PopupSlideSelectHelper {
    public static final long SCROLLABLE_HOLD_DELAY_MS = 160L;

    private PopupSlideSelectHelper() {
    }

    public static boolean shouldStartImmediateSlide(boolean scrollable, float dx, float dy, float touchSlop) {
        return !scrollable && Math.abs(dy) > touchSlop && Math.abs(dy) > Math.abs(dx);
    }

    public static boolean shouldCancelPendingHold(float dx, float dy, float touchSlop) {
        return (dx * dx + dy * dy) > (touchSlop * touchSlop);
    }
}
