package android.content;

import java.util.HashMap;
import java.util.Map;

public final class MemoryPrefs implements SharedPreferences {
    private final Map<String, Object> map = new HashMap<String, Object>();

    public synchronized String getString(String key, String def) {
        Object v = map.get(key);
        return v == null ? def : (String) v;
    }

    public synchronized int getInt(String key, int def) {
        Object v = map.get(key);
        return v == null ? def : ((Integer) v).intValue();
    }

    public synchronized boolean getBoolean(String key, boolean def) {
        Object v = map.get(key);
        return v == null ? def : ((Boolean) v).booleanValue();
    }

    public Editor edit() {
        return new Editor() {
            private final Map<String, Object> pending = new HashMap<String, Object>();

            public Editor putString(String key, String value) {
                pending.put(key, value);
                return this;
            }

            public Editor putInt(String key, int value) {
                pending.put(key, Integer.valueOf(value));
                return this;
            }

            public Editor putBoolean(String key, boolean value) {
                pending.put(key, Boolean.valueOf(value));
                return this;
            }

            public void apply() {
                synchronized (MemoryPrefs.this) {
                    map.putAll(pending);
                }
            }
        };
    }
}
