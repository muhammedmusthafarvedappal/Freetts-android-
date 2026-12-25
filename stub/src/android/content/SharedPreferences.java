package android.content;

import java.util.Set;

public interface SharedPreferences {
    int MODE_PRIVATE = 0;

    String getString(String key, String def);

    int getInt(String key, int def);

    boolean getBoolean(String key, boolean def);

    Editor edit();

    interface Editor {
        Editor putString(String key, String value);

        Editor putInt(String key, int value);

        Editor putBoolean(String key, boolean value);

        void apply();
    }
}
