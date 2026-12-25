package com.freetts.tts;

import android.content.Context;
import android.content.SharedPreferences;

/** The engine's own settings, stored in plain preferences. */
final class Prefs {
    static final String FILE = "freetts";
    static final String KEY_VOICE = "voice";
    static final String KEY_PITCH = "pitch";
    static final String KEY_RATE = "rate";
    static final String KEY_SAFE = "safe_mode";

    static final String VOICE_16 = "kevin16";
    static final String VOICE_8 = "kevin";

    private Prefs() {
    }

    static SharedPreferences get(Context c) {
        return c.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    static String voice(Context c) {
        try {
            String v = get(c).getString(KEY_VOICE, VOICE_16);
            return VOICE_8.equals(v) ? VOICE_8 : VOICE_16;
        } catch (Throwable t) {
            return VOICE_16;
        }
    }

    static int pitch(Context c) {
        try {
            return clamp(get(c).getInt(KEY_PITCH, 50));
        } catch (Throwable t) {
            return 50;
        }
    }

    static int rate(Context c) {
        try {
            return clamp(get(c).getInt(KEY_RATE, 50));
        } catch (Throwable t) {
            return 50;
        }
    }

    static boolean safeMode(Context c) {
        try {
            return get(c).getBoolean(KEY_SAFE, false);
        } catch (Throwable t) {
            return false;
        }
    }

    private static int clamp(int v) {
        return v < 0 ? 0 : (v > 100 ? 100 : v);
    }

    /** Words per minute for the FreeTTS rate, combining the app slider with the system rate. */
    static double wpm(Context c, float systemRate) {
        double sr = systemRate > 0.05f && systemRate < 8.0f ? systemRate : 1.0f;
        double v = 150.0 * Math.pow(2.0, (rate(c) - 50) / 30.0) * sr;
        return v < 40.0 ? 40.0 : (v > 900.0 ? 900.0 : v);
    }

    /** Base pitch in Hz, combining the app slider with the system pitch. */
    static double hz(Context c, float systemPitch) {
        double sp = systemPitch > 0.05f && systemPitch < 8.0f ? systemPitch : 1.0f;
        double v = 100.0 * Math.pow(2.0, (pitch(c) - 50) / 50.0) * sp;
        return v < 40.0 ? 40.0 : (v > 400.0 ? 400.0 : v);
    }
}
