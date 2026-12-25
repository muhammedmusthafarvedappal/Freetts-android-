package com.freetts.core;

/** Converts synthesised samples to the byte layout the Android audio callback wants. */
public final class Pcm {

    private Pcm() {
    }

    /** Writes count samples from pcm[offset] as signed 16-bit little-endian bytes into out. */
    public static void toLittleEndian16(short[] pcm, int offset, int count, byte[] out) {
        for (int i = 0; i < count; i++) {
            short s = pcm[offset + i];
            out[i * 2] = (byte) (s & 0xFF);
            out[i * 2 + 1] = (byte) ((s >> 8) & 0xFF);
        }
    }
}
