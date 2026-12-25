package com.freetts.test;

import com.freetts.core.Res;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;

/** Reads the engine data from a directory on the desktop. */
public final class DirRes implements Res {
    private final File dir;

    public DirRes(String path) {
        this.dir = new File(path);
    }

    public InputStream open(String name) throws IOException {
        return new FileInputStream(new File(dir, name));
    }

    public String readText(String name) throws IOException {
        InputStream in = open(name);
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[1 << 16];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            return new String(out.toByteArray(), "UTF-8");
        } finally {
            in.close();
        }
    }
}
