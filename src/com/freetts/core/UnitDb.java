package com.freetts.core;

import java.io.BufferedInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

/** One diphone: a list of LPC frames and residuals, split in two halves at mid. */
final class Diphone {
    final UnitDatabase db;
    final int mid;
    final int nsamp;
    final int sampleBase;
    final int size1;
    final int size2;

    Diphone(UnitDatabase db, int mid, int nsamp, int sampleBase, int size1, int size2) {
        this.db = db;
        this.mid = mid;
        this.nsamp = nsamp;
        this.sampleBase = sampleBase;
        this.size1 = size1;
        this.size2 = size2;
    }

    int unitSize(int part) {
        return part == 1 ? size1 : size2;
    }

    int nearestSample(double uIndex, int part) {
        int start = part == 1 ? 0 : mid;
        int end = part == 1 ? mid : nsamp;
        int iSize = 0;
        for (int i = start; i < end; i++) {
            int nSize = iSize + db.resLen[sampleBase + i];
            if (Math.abs(uIndex - iSize) < Math.abs(uIndex - nSize)) {
                return i;
            }
            iSize = nSize;
        }
        return end - 1;
    }
}

/** Port of diphone.DiphoneUnitDatabase, loading the compact FTPYDB01 binary form. */
final class UnitDatabase {
    private static final byte[] MAGIC = {'F', 'T', 'P', 'Y', 'D', 'B', '0', '1'};

    int sampleRate = 16000;
    int channels = 16;
    double coeffMin = 0.0;
    double coeffRange = 0.0;

    final Map<String, Diphone> diphones = new HashMap<String, Diphone>();
    Diphone defaultDiphone;

    /** All frames, channels shorts each, unsigned. */
    short[] frames = new short[0];
    /** All residuals, concatenated. */
    byte[] residuals = new byte[0];
    int[] resOff = new int[0];
    short[] resLen = new short[0];

    private int frameCount;
    private int resCount;
    private int resBytes;

    private UnitDatabase() {
    }

    Diphone get(String name) {
        Diphone d = diphones.get(name);
        return d == null ? defaultDiphone : d;
    }

    static UnitDatabase loadBinary(InputStream raw) throws IOException {
        InputStream in = new BufferedInputStream(raw, 1 << 16);
        byte[] magic = new byte[8];
        readFully(in, magic, 8);
        for (int i = 0; i < 8; i++) {
            if (magic[i] != MAGIC[i]) {
                throw new IOException("bad unit database");
            }
        }
        UnitDatabase db = new UnitDatabase();
        db.sampleRate = readIntLE(in);
        db.channels = readIntLE(in);
        db.coeffMin = Float.intBitsToFloat(readIntLE(in));
        db.coeffRange = Float.intBitsToFloat(readIntLE(in));
        int count = readIntLE(in);
        int ln = readShortLE(in);
        byte[] nb = new byte[ln];
        readFully(in, nb, ln);
        String defaultName = new String(nb, "UTF-8");
        int ch = db.channels;

        db.frames = new short[Math.max(1024, count * ch)];
        db.residuals = new byte[1 << 16];
        db.resOff = new int[Math.max(1024, count)];
        db.resLen = new short[Math.max(1024, count)];

        byte[] nameBuf = new byte[512];
        short[] frameBuf = new short[ch];
        for (int i = 0; i < count; i++) {
            int nlen = readShortLE(in);
            if (nlen > nameBuf.length) {
                nameBuf = new byte[nlen];
            }
            readFully(in, nameBuf, nlen);
            String name = new String(nameBuf, 0, nlen, "UTF-8");
            int mid = readIntLE(in);
            if (mid == -1) {
                readIntLE(in);
                int olen = readShortLE(in);
                if (olen > nameBuf.length) {
                    nameBuf = new byte[olen];
                }
                readFully(in, nameBuf, olen);
                String orig = new String(nameBuf, 0, olen, "UTF-8");
                db.diphones.put(name, db.diphones.get(orig));
                continue;
            }
            int nsamp = readIntLE(in);
            int sampleBase = db.resCount;
            db.ensureSamples(nsamp);
            for (int s = 0; s < nsamp; s++) {
                for (int c = 0; c < ch; c++) {
                    frameBuf[c] = (short) readShortLE(in);
                }
                db.ensureFrames(ch);
                System.arraycopy(frameBuf, 0, db.frames, db.frameCount, ch);
                db.frameCount += ch;
                int rl = readShortLE(in);
                db.ensureResBytes(rl);
                readFully(in, db.residuals, db.resBytes, rl);
                db.resOff[db.resCount] = db.resBytes;
                db.resLen[db.resCount] = (short) rl;
                db.resCount++;
                db.resBytes += rl;
            }
            int size1 = 0;
            int size2 = 0;
            for (int s = 0; s < mid; s++) {
                size1 += db.resLen[sampleBase + s];
            }
            for (int s = mid; s < nsamp; s++) {
                size2 += db.resLen[sampleBase + s];
            }
            db.diphones.put(name, new Diphone(db, mid, nsamp, sampleBase, size1, size2));
        }
        Diphone def = db.diphones.get(defaultName);
        if (def == null && !db.diphones.isEmpty()) {
            def = db.diphones.values().iterator().next();
        }
        db.defaultDiphone = def;
        return db;
    }

    private void ensureSamples(int extra) {
        int need = resCount + extra;
        if (need > resOff.length) {
            int cap = Math.max(need, resOff.length * 2);
            resOff = java.util.Arrays.copyOf(resOff, cap);
            resLen = java.util.Arrays.copyOf(resLen, cap);
        }
    }

    private void ensureFrames(int extra) {
        int need = frameCount + extra;
        if (need > frames.length) {
            int cap = Math.max(need, frames.length * 2);
            frames = java.util.Arrays.copyOf(frames, cap);
        }
    }

    private void ensureResBytes(int extra) {
        int need = resBytes + extra;
        if (need > residuals.length) {
            int cap = Math.max(need, residuals.length * 2);
            residuals = java.util.Arrays.copyOf(residuals, cap);
        }
    }

    private static void readFully(InputStream in, byte[] buf, int len) throws IOException {
        readFully(in, buf, 0, len);
    }

    private static void readFully(InputStream in, byte[] buf, int off, int len) throws IOException {
        int done = 0;
        while (done < len) {
            int n = in.read(buf, off + done, len - done);
            if (n < 0) {
                throw new EOFException("unit database truncated");
            }
            done += n;
        }
    }

    private static int readIntLE(InputStream in) throws IOException {
        int b0 = in.read();
        int b1 = in.read();
        int b2 = in.read();
        int b3 = in.read();
        if ((b0 | b1 | b2 | b3) < 0) {
            throw new EOFException("unit database truncated");
        }
        return b0 | (b1 << 8) | (b2 << 16) | (b3 << 24);
    }

    private static int readShortLE(InputStream in) throws IOException {
        int b0 = in.read();
        int b1 = in.read();
        if ((b0 | b1) < 0) {
            throw new EOFException("unit database truncated");
        }
        return b0 | (b1 << 8);
    }
}
