package org.telegram.messenger.voip;

import android.content.Intent;
import android.media.projection.MediaProjection;

import org.telegram.messenger.FileLog;
import org.webrtc.ScreenCapturerAndroid;

/**
 * WebRTC's screen capturer that ends the screen share instead of crashing when capture can't start (a projection
 * token the system no longer accepts, a virtual display it refuses), and ignores a second start while capturing:
 * since Android 14 one consent gives one projection.
 */
final class ScreenCapturer extends ScreenCapturerAndroid {

    private final MediaProjection.Callback callback;
    private ScreenPlaybackAudio playbackAudio;

    private void stopPlaybackAudio() {
        if (playbackAudio != null) {
            playbackAudio.close();
            playbackAudio = null;
        }
    }

    @Override
    public synchronized void stopCapture() {
        stopPlaybackAudio();
        super.stopCapture();
    }

    @Override
    public synchronized void dispose() {
        stopPlaybackAudio();
        super.dispose();
    }

    ScreenCapturer(Intent mediaProjectionPermissionResultData, MediaProjection.Callback callback) {
        super(mediaProjectionPermissionResultData, callback);
        this.callback = callback;
    }

    @Override
    @SuppressWarnings("NoSynchronizedMethodCheck")
    public synchronized void startCapture(int width, int height, int ignoredFramerate) {
        if (getMediaProjection() != null) {
            return;
        }
        try {
            super.startCapture(width, height, ignoredFramerate);
            VoIPService service = VoIPService.getSharedInstance();
            if (VideoCapturerDevice.shareDeviceAudio && service != null && service.groupCall != null && getMediaProjection() != null) {
                playbackAudio = ScreenPlaybackAudio.start(getMediaProjection(), service);
            }
        } catch (Throwable e) {
            FileLog.e(e);
            callback.onStop();
        }
    }
}
