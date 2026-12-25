package com.freetts.tts;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.util.Log;

import com.freetts.core.Engine;

/** Plays a sample of text through the engine, in this process, so Test never depends on the system. */
final class Speaker {
    interface Callback {
        void onDone(boolean error);
    }

    private static final String TAG = "FreeTTS";

    private volatile int generation;
    private volatile AudioTrack track;
    private volatile Thread thread;

    void stop() {
        generation++;
        AudioTrack t = track;
        if (t != null) {
            try {
                t.pause();
            } catch (Throwable ignored) {
                // already stopped
            }
            try {
                t.flush();
            } catch (Throwable ignored) {
                // already stopped
            }
        }
    }

    void speak(final Context ctx, final String text, final Callback cb) {
        stop();
        final int myGen = generation;
        Thread t = new Thread(new Runnable() {
            public void run() {
                play(ctx, text, myGen, cb);
            }
        }, "freetts-speaker");
        t.setDaemon(true);
        thread = t;
        t.start();
    }

    private void play(Context ctx, String text, final int myGen, Callback cb) {
        AudioTrack at = null;
        boolean error = false;
        try {
            Engine engine = EngineHost.acquire("ui", ctx, Prefs.voice(ctx));
            engine.setRate(Prefs.wpm(ctx, 1.0f));
            engine.setPitch(Prefs.hz(ctx, 1.0f));
            engine.setPitchRange(11.0);
            int sr = engine.sampleRate();
            int minBuf = AudioTrack.getMinBufferSize(sr, AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT);
            if (minBuf <= 0) {
                minBuf = sr;
            }
            at = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build())
                    .setAudioFormat(new AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sr)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build())
                    .setBufferSizeInBytes(Math.max(minBuf * 2, 8192))
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build();
            if (at.getState() != AudioTrack.STATE_INITIALIZED) {
                error = true;
            } else {
                track = at;
                at.play();
                final AudioTrack out = at;
                engine.speak(text, new Engine.Sink() {
                    public boolean onPcm(short[] pcm, int[] rs, int[] re, int[] rf, int n) {
                        if (myGen != generation) {
                            return false;
                        }
                        int off = 0;
                        while (off < pcm.length) {
                            if (myGen != generation) {
                                return false;
                            }
                            int k;
                            try {
                                k = out.write(pcm, off, pcm.length - off);
                            } catch (Throwable t) {
                                return false;
                            }
                            if (k <= 0) {
                                return false;
                            }
                            off += k;
                        }
                        return myGen == generation;
                    }
                });
            }
        } catch (Throwable t) {
            Log.e(TAG, "playback failed", t);
            error = true;
        } finally {
            track = null;
            if (at != null) {
                try {
                    at.stop();
                } catch (Throwable ignored) {
                    // not playing
                }
                try {
                    at.release();
                } catch (Throwable ignored) {
                    // already released
                }
            }
        }
        if (cb != null) {
            cb.onDone(error);
        }
    }
}
