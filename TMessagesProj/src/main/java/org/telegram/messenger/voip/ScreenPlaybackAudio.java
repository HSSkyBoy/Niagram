package org.telegram.messenger.voip;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioPlaybackCaptureConfiguration;
import android.media.AudioRecord;
import android.media.projection.MediaProjection;
import android.os.Build;

import androidx.annotation.RequiresApi;

import org.telegram.messenger.FileLog;

/** Captures playback allowed by Android and feeds it to the group screencast stream. */
@RequiresApi(29)
final class ScreenPlaybackAudio {
    private static final int RATE = 48000;
    private final AudioRecord record;
    private final VoIPService service;
    private volatile boolean closed;

    private ScreenPlaybackAudio(AudioRecord record, VoIPService service) {
        this.record = record;
        this.service = service;
    }

    static ScreenPlaybackAudio start(MediaProjection projection, VoIPService service) {
        if (Build.VERSION.SDK_INT < 29) return null;
        AudioRecord record = null;
        try {
            int minBuffer = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
            if (minBuffer <= 0) return null;
            record = new AudioRecord.Builder()
                .setAudioFormat(new AudioFormat.Builder().setSampleRate(RATE)
                    .setChannelMask(AudioFormat.CHANNEL_IN_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                .setBufferSizeInBytes(Math.max(minBuffer, 3840))
                .setAudioPlaybackCaptureConfig(new AudioPlaybackCaptureConfiguration.Builder(projection)
                    .addMatchingUsage(AudioAttributes.USAGE_MEDIA).addMatchingUsage(AudioAttributes.USAGE_GAME).build())
                .build();
            record.startRecording();
            ScreenPlaybackAudio capture = new ScreenPlaybackAudio(record, service);
            new Thread(capture::read, "ScreenPlaybackAudio").start();
            return capture;
        } catch (RuntimeException e) {
            if (record != null) record.release();
            FileLog.e(e);
            return null;
        }
    }

    private void read() {
        byte[] frame = new byte[960];
        int offset = 0;
        try {
            while (!closed) {
                int count = record.read(frame, offset, frame.length - offset);
                if (count <= 0) break;
                offset += count;
                if (offset == frame.length) {
                    if (!closed) service.sendScreenPlaybackAudio(frame);
                    offset = 0;
                }
            }
        } catch (RuntimeException e) {
            if (!closed) FileLog.e(e);
        } finally {
            synchronized (this) {
                closed = true;
                record.release();
            }
        }
    }

    synchronized void close() {
        if (closed) return;
        closed = true;
        try {
            record.stop();
        } catch (IllegalStateException e) {
            FileLog.e(e);
        }
    }
}
