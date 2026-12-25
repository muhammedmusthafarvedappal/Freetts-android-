package com.freetts.tts;

import android.content.Context;

import com.freetts.core.Engine;

import java.io.IOException;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Keeps at most one loaded engine per caller, so the voice data is not held twice.
 * Loading is slow (the lexicon and the unit database are parsed), so callers should
 * only ask for an engine when they are about to speak.
 */
final class EngineHost {
    private static final Map<String, Engine> CACHE = new HashMap<String, Engine>();

    private EngineHost() {
    }

    static synchronized Engine acquire(String slot, Context ctx, String voiceId) throws IOException {
        String key = slot + "|" + voiceId;
        Engine cached = CACHE.get(key);
        if (cached != null) {
            return cached;
        }
        Iterator<Map.Entry<String, Engine>> it = CACHE.entrySet().iterator();
        while (it.hasNext()) {
            if (it.next().getKey().startsWith(slot + "|")) {
                it.remove();
            }
        }
        Engine engine = new Engine(new AssetRes(ctx.getAssets()), voiceId);
        CACHE.put(key, engine);
        return engine;
    }

    static synchronized boolean isLoaded(String slot, String voiceId) {
        return CACHE.containsKey(slot + "|" + voiceId);
    }

    static synchronized void release(String slot) {
        Iterator<Map.Entry<String, Engine>> it = CACHE.entrySet().iterator();
        while (it.hasNext()) {
            if (it.next().getKey().startsWith(slot + "|")) {
                it.remove();
            }
        }
    }
}
