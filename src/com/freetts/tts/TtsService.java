package com.freetts.tts;

import android.content.Intent;
import android.media.AudioFormat;
import android.os.IBinder;
import android.speech.tts.SynthesisCallback;
import android.speech.tts.SynthesisRequest;
import android.speech.tts.TextToSpeech;
import android.speech.tts.TextToSpeechService;
import android.speech.tts.Voice;
import android.util.Log;

import com.freetts.core.Engine;
import com.freetts.core.Pcm;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * The Android text to speech engine.
 *
 * <p>Nothing here returns null, throws, or blocks on the query path. The voice list is always
 * two well-formed voices, the default voice name is always "kevin16", and every language is
 * accepted: the engine speaks English, but it will not refuse a locale. The engine data is only
 * read when a sentence actually has to be spoken.</p>
 *
 * <p>Every callback is logged to a capped file in the app's own storage so a crash can be traced
 * from the app itself.</p>
 */
public class TtsService extends TextToSpeechService {
    private static final String TAG = "FreeTTS";
    private static final String SLOT = "service";
    private static final int QUEUE_CHUNKS = 4;

    private static final String VOICE_16 = "kevin16";
    private static final String VOICE_8 = "kevin";

    private static final String LANG = "eng";
    private static final String COUNTRY = "USA";

    /**
     * Built once and handed out forever, so identity, equality and the default voice all agree.
     * The default voice name is the name of the first entry of this same list.
     */
    private static final Voice VOICE_16_OBJECT = buildVoice(VOICE_16, 16000);
    private static final Voice VOICE_8_OBJECT = buildVoice(VOICE_8, 8000);
    private static final List<Voice> VOICES = java.util.Collections.unmodifiableList(
            java.util.Arrays.asList(VOICE_16_OBJECT, VOICE_8_OBJECT));
    private static final String DEFAULT_VOICE_NAME = VOICES.get(0).getName();

    private final AtomicInteger generation = new AtomicInteger();
    private volatile boolean stopping;
    private volatile Thread producer;

    private void log(String message) {
        try {
            Diag.log(getApplicationContext(), message);
        } catch (Throwable ignored) {
            // logging must never be the reason something fails
        }
    }

    private void logThrowable(String where, Throwable t) {
        try {
            Diag.logThrowable(getApplicationContext(), where, t);
        } catch (Throwable ignored) {
            // logging must never be the reason something fails
        }
    }

    // ------------------------------------------------------------------ lifecycle

    @Override
    public void onCreate() {
        try {
            super.onCreate();
            log("onCreate");
        } catch (Throwable t) {
            Log.e(TAG, "onCreate failed", t);
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        try {
            IBinder b = super.onBind(intent);
            log("onBind action=" + (intent == null ? "null" : intent.getAction()) + " -> "
                    + (b == null ? "null" : b.getClass().getName()));
            return b;
        } catch (Throwable t) {
            Log.e(TAG, "onBind failed", t);
            logThrowable("onBind", t);
            return null;
        }
    }

    // ------------------------------------------------------------------ voices

    @Override
    public List<Voice> onGetVoices() {
        try {
            StringBuilder names = new StringBuilder();
            for (Voice v : VOICES) {
                if (names.length() > 0) {
                    names.append(',');
                }
                names.append(v.getName());
            }
            log("onGetVoices -> " + VOICES.size() + " [" + names + "]");
        } catch (Throwable ignored) {
            // logging only
        }
        return VOICES;
    }

    private static Voice buildVoice(String name, int sampleRate) {
        Set<String> features = new HashSet<String>();
        features.add(TextToSpeech.Engine.KEY_FEATURE_EMBEDDED_SYNTHESIS);
        features.add("sampleRate=" + sampleRate);
        features.add("offline");
        features.add("english");
        return new Voice(name, Locale.US, Voice.QUALITY_NORMAL, Voice.LATENCY_NORMAL, false, features);
    }

    @Override
    public String onGetDefaultVoiceNameFor(String lang, String country, String variant) {
        try {
            log("onGetDefaultVoiceNameFor lang=" + lang + " country=" + country + " variant=" + variant
                    + " -> " + DEFAULT_VOICE_NAME);
        } catch (Throwable ignored) {
            // logging only
        }
        return DEFAULT_VOICE_NAME;
    }

    @Override
    public int onIsValidVoiceName(String voiceName) {
        int result = (VOICE_16.equals(voiceName) || VOICE_8.equals(voiceName))
                ? TextToSpeech.SUCCESS : TextToSpeech.ERROR;
        try {
            log("onIsValidVoiceName " + voiceName + " -> " + result);
        } catch (Throwable ignored) {
            // logging only
        }
        return result;
    }

    @Override
    public int onLoadVoice(String voiceName) {
        int result;
        try {
            result = (VOICE_16.equals(voiceName) || VOICE_8.equals(voiceName))
                    ? TextToSpeech.SUCCESS : TextToSpeech.LANG_NOT_SUPPORTED;
        } catch (Throwable t) {
            logThrowable("onLoadVoice", t);
            result = TextToSpeech.ERROR;
        }
        try {
            log("onLoadVoice " + voiceName + " -> " + result);
        } catch (Throwable ignored) {
            // logging only
        }
        return result;
    }

    // ------------------------------------------------------------------ language

    @Override
    protected String[] onGetLanguage() {
        try {
            log("onGetLanguage -> " + LANG + "/" + COUNTRY);
        } catch (Throwable ignored) {
            // logging only
        }
        return new String[]{LANG, COUNTRY, ""};
    }

    /**
     * Every language and country is accepted, including null and empty. The engine only speaks
     * English, but refusing a locale is how a caller that asks for the device locale first ends
     * up with nothing to hold on to.
     */
    @Override
    protected int onIsLanguageAvailable(String lang, String country, String variant) {
        int result = TextToSpeech.LANG_COUNTRY_AVAILABLE;
        try {
            log("onIsLanguageAvailable lang=" + lang + " country=" + country + " variant=" + variant
                    + " -> " + result);
        } catch (Throwable ignored) {
            // logging only
        }
        return result;
    }

    @Override
    protected int onLoadLanguage(String lang, String country, String variant) {
        int result = TextToSpeech.LANG_COUNTRY_AVAILABLE;
        try {
            log("onLoadLanguage lang=" + lang + " country=" + country + " variant=" + variant
                    + " -> " + result);
        } catch (Throwable ignored) {
            // logging only
        }
        return result;
    }

    @Override
    public Set<String> onGetFeaturesForLanguage(String lang, String country, String variant) {
        Set<String> features = new HashSet<String>();
        try {
            features.add(TextToSpeech.Engine.KEY_FEATURE_EMBEDDED_SYNTHESIS);
            features.add("sampleRate=16000");
            log("onGetFeaturesForLanguage lang=" + lang + " country=" + country + " -> " + features);
        } catch (Throwable t) {
            logThrowable("onGetFeaturesForLanguage", t);
        }
        return features;
    }

    // ------------------------------------------------------------------ stopping

    @Override
    protected void onStop() {
        try {
            stopping = true;
            generation.incrementAndGet();
            Thread p = producer;
            if (p != null) {
                p.interrupt();
            }
            log("onStop");
        } catch (Throwable t) {
            Log.e(TAG, "onStop failed", t);
            logThrowable("onStop", t);
        }
    }

    @Override
    protected void onSynthesizeText(SynthesisRequest request, SynthesisCallback callback) {
        try {
            synthesize(request, callback);
        } catch (Throwable t) {
            Log.e(TAG, "synthesis failed", t);
            logThrowable("onSynthesizeText", t);
            try {
                callback.error();
            } catch (Throwable ignored) {
                // the client is already gone
            }
        }
    }

    private static final class Chunk {
        final short[] pcm;
        final int[] rangeStart;
        final int[] rangeEnd;
        final int[] rangeFrame;
        final int rangeCount;

        Chunk() {
            this(null, null, null, null, 0);
        }

        Chunk(short[] pcm, int[] rangeStart, int[] rangeEnd, int[] rangeFrame, int rangeCount) {
            this.pcm = pcm;
            this.rangeStart = rangeStart;
            this.rangeEnd = rangeEnd;
            this.rangeFrame = rangeFrame;
            this.rangeCount = rangeCount;
        }
    }

    private String requestedVoice(SynthesisRequest request) {
        try {
            String name = request == null ? null : request.getVoiceName();
            if (VOICE_16.equals(name) || VOICE_8.equals(name)) {
                return name;
            }
        } catch (Throwable t) {
            logThrowable("getVoiceName", t);
        }
        return null;
    }

    private void synthesize(final SynthesisRequest request, final SynthesisCallback callback) {
        if (callback == null) {
            log("onSynthesizeText with a null callback, ignored");
            return;
        }
        if (Prefs.safeMode(getApplicationContext())) {
            log("onSynthesizeText refused, the engine is switched off");
            callback.error();
            return;
        }
        CharSequence cs = null;
        try {
            cs = request == null ? null : request.getCharSequenceText();
        } catch (Throwable t) {
            logThrowable("getCharSequenceText", t);
        }
        final String text = cs == null ? "" : cs.toString();
        float rate = 1.0f;
        float pitch = 1.0f;
        try {
            rate = request == null ? 1.0f : request.getSpeechRate();
            pitch = request == null ? 1.0f : request.getPitch();
        } catch (Throwable t) {
            logThrowable("getSpeechRate", t);
        }
        log("onSynthesizeText length=" + text.length() + " voice=" + requestedVoice(request)
                + " rate=" + rate + " pitch=" + pitch);
        if (text.length() == 0) {
            log("onSynthesizeText empty text -> error");
            callback.error();
            return;
        }

        final int myGen = generation.incrementAndGet();
        stopping = false;
        Thread previous = producer;
        if (previous != null) {
            previous.interrupt();
        }

        String voiceId = Prefs.voice(getApplicationContext());
        String asked = requestedVoice(request);
        if (asked != null) {
            if (!asked.equals(voiceId)) {
                try {
                    Prefs.get(getApplicationContext()).edit().putString(Prefs.KEY_VOICE, asked).apply();
                } catch (Throwable t) {
                    logThrowable("remember the voice", t);
                }
            }
            voiceId = asked;
        }

        final Engine engine;
        try {
            engine = EngineHost.acquire(SLOT, getApplicationContext(), voiceId);
        } catch (Throwable t) {
            Log.e(TAG, "cannot load the engine", t);
            logThrowable("engine load", t);
            callback.error();
            return;
        }
        try {
            engine.setRate(Prefs.wpm(getApplicationContext(), rate));
            engine.setPitch(Prefs.hz(getApplicationContext(), pitch));
            engine.setPitchRange(11.0);
        } catch (Throwable t) {
            logThrowable("voice parameters", t);
        }

        if (stopping || myGen != generation.get()) {
            return;
        }

        int started;
        try {
            started = callback.start(engine.sampleRate(), AudioFormat.ENCODING_PCM_16BIT, 1);
        } catch (Throwable t) {
            logThrowable("callback.start", t);
            started = TextToSpeech.ERROR;
        }
        if (started != TextToSpeech.SUCCESS) {
            log("callback.start refused: " + started);
            return;
        }

        int maxBytes = 4096;
        try {
            maxBytes = callback.getMaxBufferSize();
        } catch (Throwable t) {
            logThrowable("getMaxBufferSize", t);
        }
        if (maxBytes < 512) {
            maxBytes = 4096;
        }
        final int maxSamples = Math.max(128, (maxBytes / 2) & ~1);

        final ArrayBlockingQueue<Chunk> queue = new ArrayBlockingQueue<Chunk>(QUEUE_CHUNKS);
        final Chunk poison = new Chunk();
        final AtomicBoolean aborted = new AtomicBoolean(false);

        Thread worker = new Thread(new Runnable() {
            public void run() {
                boolean sent = false;
                try {
                    try {
                        engine.speak(text, new Engine.Sink() {
                            public boolean onPcm(short[] pcm, int[] rs, int[] re, int[] rf, int n) {
                                if (aborted.get() || stopping || myGen != generation.get()) {
                                    return false;
                                }
                                try {
                                    queue.put(new Chunk(pcm, rs, re, rf, n));
                                } catch (InterruptedException e) {
                                    Thread.currentThread().interrupt();
                                    return false;
                                }
                                return !aborted.get() && !stopping && myGen == generation.get();
                            }
                        });
                    } catch (Throwable t) {
                        Log.e(TAG, "synthesis error", t);
                        logThrowable("synthesis worker", t);
                    }
                } finally {
                    if (!aborted.get()) {
                        try {
                            queue.put(poison);
                            sent = true;
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                        } catch (Throwable t) {
                            logThrowable("poison", t);
                        }
                    }
                    if (!sent) {
                        Log.d(TAG, "synthesis producer finished without a terminator");
                    }
                }
            }
        }, "freetts-synth");
        worker.setDaemon(true);
        producer = worker;
        worker.start();

        long framesWritten = 0;
        boolean ok = true;
        while (true) {
            Chunk c;
            try {
                c = queue.poll(200, TimeUnit.MILLISECONDS);
            } catch (InterruptedException e) {
                ok = false;
                break;
            }
            if (stopping || myGen != generation.get()) {
                ok = false;
                break;
            }
            if (c == null) {
                continue;
            }
            if (c == poison) {
                break;
            }
            for (int i = 0; i < c.rangeCount; i++) {
                try {
                    callback.rangeStart(c.rangeStart[i], c.rangeEnd[i],
                            (int) (framesWritten + c.rangeFrame[i]));
                } catch (Throwable t) {
                    logThrowable("rangeStart", t);
                    ok = false;
                    break;
                }
            }
            if (!ok) {
                break;
            }
            short[] pcm = c.pcm;
            int off = 0;
            while (off < pcm.length) {
                int n = Math.min(pcm.length - off, maxSamples);
                byte[] bytes = new byte[n * 2];
                Pcm.toLittleEndian16(pcm, off, n, bytes);
                int r;
                try {
                    r = callback.audioAvailable(bytes, 0, bytes.length);
                } catch (Throwable t) {
                    logThrowable("audioAvailable", t);
                    r = TextToSpeech.ERROR;
                }
                if (r != TextToSpeech.SUCCESS) {
                    ok = false;
                    break;
                }
                off += n;
            }
            framesWritten += pcm.length;
            if (!ok) {
                break;
            }
        }

        if (!ok) {
            aborted.set(true);
            worker.interrupt();
        }
        queue.clear();

        if (ok && !stopping && myGen == generation.get()) {
            try {
                callback.done();
                log("onSynthesizeText done, " + framesWritten + " frames");
            } catch (Throwable t) {
                logThrowable("callback.done", t);
            }
        } else if (!stopping) {
            try {
                callback.error();
                log("onSynthesizeText error after " + framesWritten + " frames");
            } catch (Throwable ignored) {
                // the client is already gone
            }
        } else {
            log("onSynthesizeText stopped after " + framesWritten + " frames");
        }
    }
}
