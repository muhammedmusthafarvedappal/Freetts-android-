package com.freetts.core;

import java.io.IOException;
import java.io.InputStream;

/** Source of the engine's data files: a directory on the desktop, APK assets on Android. */
public interface Res {
    InputStream open(String name) throws IOException;

    /** Reads a whole text file as UTF-8, replacing malformed bytes (Python errors="replace"). */
    String readText(String name) throws IOException;
}
