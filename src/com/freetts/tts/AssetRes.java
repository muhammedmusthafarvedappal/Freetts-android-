package com.freetts.tts;

import android.content.res.AssetManager;

import com.freetts.core.Res;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

/** Reads the engine's data files straight out of the APK's assets. */
final class AssetRes implements Res {
    private static final String BASE = "freetts/";

    private final AssetManager assets;

    AssetRes(AssetManager assets) {
        this.assets = assets;
    }

    public InputStream open(String name) throws IOException {
        return assets.open(BASE + name);
    }

    public String readText(String name) throws IOException {
        InputStream in = open(name);
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream(1 << 16);
            byte[] buf = new byte[1 << 16];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            return new String(out.toByteArray(), "UTF-8");
        } finally {
            try {
                in.close();
            } catch (IOException ignored) {
                // nothing useful to do
            }
        }
    }
}
