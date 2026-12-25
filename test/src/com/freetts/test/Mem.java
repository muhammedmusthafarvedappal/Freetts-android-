package com.freetts.test;

import com.freetts.core.Engine;

public final class Mem {
    public static void main(String[] a) throws Exception {
        System.gc();
        Thread.sleep(300);
        Runtime r = Runtime.getRuntime();
        long before = r.totalMemory() - r.freeMemory();
        Engine e = new Engine(new DirRes(a[0]), "kevin16");
        System.gc();
        Thread.sleep(300);
        long after = r.totalMemory() - r.freeMemory();
        System.out.println("retained_bytes_after_load " + (after - before));
        System.out.println("used_after_load " + after);
        final long[] samples = new long[1];
        final long[] peak = new long[1];
        e.speak("Hello there, this is a memory test with a few sentences in it. It should stay small.",
                new Engine.Sink() {
                    public boolean onPcm(short[] pcm, int[] rs, int[] re, int[] rf, int n) {
                        samples[0] += pcm.length;
                        long u = Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory();
                        if (u > peak[0]) {
                            peak[0] = u;
                        }
                        return true;
                    }
                });
        System.out.println("samples " + samples[0] + " peak_used_during_synth " + peak[0]);
    }
}
