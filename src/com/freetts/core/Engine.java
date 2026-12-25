package com.freetts.core;

import java.io.IOException;

/**
 * The FreeTTS engine, ported from the pure-Python rewrite used by the NVDA add-on.
 *
 * <p>One instance speaks one voice. Load it off the UI thread: the constructor reads the
 * lexicon and the unit database.</p>
 */
public final class Engine {

    /** Voice identifier for Kevin at 16 kHz. */
    public static final String VOICE_KEVIN16 = "kevin16";
    /** Voice identifier for Kevin at 8 kHz. */
    public static final String VOICE_KEVIN8 = "kevin";

    /** Receives synthesised audio, one sentence at a time. */
    public interface Sink {
        /**
         * @param pcm        16-bit mono samples
         * @param rangeStart  text offset where each word starts
         * @param rangeEnd    text offset where each word ends
         * @param rangeFrame  sample index where each word starts, within pcm
         * @param rangeCount  how many entries are valid
         * @return false to stop synthesising
         */
        boolean onPcm(short[] pcm, int[] rangeStart, int[] rangeEnd, int[] rangeFrame, int rangeCount);
    }

    private final Voice voice;

    public Engine(Res res, String voiceId) throws IOException {
        voice = new Voice(res, VOICE_KEVIN8.equals(voiceId) ? "cmu_us_kal.bin" : "cmu_us_kal16.bin");
    }

    /** The voice's own sample rate: 16000 or 8000. */
    public int sampleRate() {
        return voice.sampleRate;
    }

    /** Speaking rate in words per minute, as in FreeTTS (150 is the voice's natural rate). */
    public void setRate(double wpm) {
        voice.setRate(wpm);
    }

    /** Base pitch in Hz (100 is the voice's natural pitch). */
    public void setPitch(double hz) {
        voice.pitch = hz;
    }

    /** Pitch range in Hz (11 is the voice's natural range). */
    public void setPitchRange(double hz) {
        voice.pitchRange = hz;
    }

    /** Synthesises text; the sink is called once per sentence until it returns false. */
    public void speak(String text, Sink sink) {
        voice.speak(text, sink);
    }
}
