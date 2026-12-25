package android.content;

import android.content.res.AssetManager;

import java.util.HashMap;
import java.util.Map;

public class Context {
    public static final int MODE_PRIVATE = 0;

    private final Map<String, SharedPreferences> prefs = new HashMap<String, SharedPreferences>();
    private final AssetManager assets;

    public Context(AssetManager assets) {
        this.assets = assets;
    }

    public java.io.File getFilesDir() {
        return filesDir;
    }

    public java.io.File filesDir = new java.io.File(System.getProperty("java.io.tmpdir"), "freetts-files");

    public Context getApplicationContext() {
        return this;
    }

    public AssetManager getAssets() {
        return assets;
    }

    public synchronized SharedPreferences getSharedPreferences(String name, int mode) {
        SharedPreferences p = prefs.get(name);
        if (p == null) {
            p = new MemoryPrefs();
            prefs.put(name, p);
        }
        return p;
    }
}
