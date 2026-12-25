package com.freetts.core;

import java.util.List;

/** DiphoneUnitSelector, DiphonePitchmarkGenerator, UnitConcatenator and the LPC synthesiser. */
final class Synth {

    private static final int[] EXP_LUT = {0, 132, 396, 924, 1980, 4092, 8316, 16764};

    static final double[] RESIDUAL_LUT = new double[256];

    static {
        for (int i = 0; i < 256; i++) {
            RESIDUAL_LUT[i] = ulawToShort(i);
        }
        RESIDUAL_LUT[128] = ulawToShort(255);
    }

    private static int ulawToShort(int u) {
        u = ~u;
        int sign = u & 0x80;
        int exponent = (u >> 4) & 0x07;
        int mantissa = u & 0x0F;
        int s = EXP_LUT[exponent] + (mantissa << (exponent + 3));
        return sign != 0 ? -s : s;
    }

    private Synth() {
    }

    /** A growable int array. */
    static final class IntList {
        int[] data = new int[8192];
        int size;

        void add(int v) {
            if (size == data.length) {
                data = java.util.Arrays.copyOf(data, data.length * 2);
            }
            data[size++] = v;
        }

        short[] toShorts() {
            short[] out = new short[size];
            for (int i = 0; i < size; i++) {
                int v = data[i];
                out[i] = (short) (v > 32767 ? 32767 : (v < -32768 ? -32768 : v));
            }
            return out;
        }
    }

    static final class DiphoneUnitSelector implements Processor {
        private final UnitDatabase db;

        DiphoneUnitSelector(UnitDatabase db) {
            this.db = db;
        }

        public void process(Utterance utt) {
            utt.features.put("sample_info", db);
            Relation segRel = utt.getRelation(Relation.SEGMENT);
            Relation unitRel = utt.createRelation(Relation.UNIT);
            int rate = db.sampleRate;
            Item s0 = segRel.head;
            while (s0 != null && s0.next != null) {
                Item s1 = s0.next;
                String name = String.valueOf(s0) + "-" + String.valueOf(s1);
                double end0 = Cart.toDouble(s0.features().get("end"));
                Item u0 = unit(unitRel, name, (int) (end0 * rate), 1);
                s0.addDaughter(u0);
                double end1 = Cart.toDouble(s1.features().get("end"));
                Item u1 = unit(unitRel, name, (int) (((end0 + end1) / 2.0) * rate), 2);
                s1.addDaughter(u1);
                s0 = s1;
            }
        }

        private Item unit(Relation unitRel, String name, int targetEnd, int part) {
            Diphone d = db.get(name);
            Item item = unitRel.appendItem(null);
            item.set("name", name);
            item.set("target_end", Integer.valueOf(targetEnd));
            item.set("unit", new Object[]{d, Integer.valueOf(part)});
            return item;
        }
    }

    static final class PitchmarkGenerator implements Processor {
        public void process(Utterance utt) {
            Relation target = utt.getRelation(Relation.TARGET);
            if (target == null) {
                throw new IllegalStateException("PitchmarkGenerator: Target relation does not exist");
            }
            int rate = ((UnitDatabase) utt.features.get("sample_info")).sampleRate;
            double lf0 = utt.voice.pitch;
            double time = 0.0;
            IntList times = new IntList();
            Item item = target.head;
            while (item != null) {
                double pos = Cart.toDouble(item.features().get("pos"));
                double f0 = Cart.toDouble(item.features().get("f0"));
                if (time == pos) {
                    lf0 = f0;
                    item = item.next;
                    continue;
                }
                double m = (f0 - lf0) / pos;
                int guard = 0;
                while (time < pos) {
                    double den = lf0 + (time * m);
                    if (den == 0.0) {
                        throw new ArithmeticException("pitchmark: division by zero");
                    }
                    time += 1.0 / den;
                    times.add((int) (time * rate));
                    if (++guard > 2000000) {
                        throw new IllegalStateException("pitchmark: runaway");
                    }
                }
                lf0 = f0;
                item = item.next;
            }
            utt.features.put("target_times", times);
        }
    }

    static void lpcFilter16(double[] c, byte[] residual, double[] hist, IntList out) {
        double c0 = c[0], c1 = c[1], c2 = c[2], c3 = c[3], c4 = c[4], c5 = c[5], c6 = c[6], c7 = c[7];
        double c8 = c[8], c9 = c[9], c10 = c[10], c11 = c[11], c12 = c[12], c13 = c[13], c14 = c[14];
        double c15 = c[15];
        double y1 = hist[0], y2 = hist[1], y3 = hist[2], y4 = hist[3], y5 = hist[4], y6 = hist[5];
        double y7 = hist[6], y8 = hist[7], y9 = hist[8], y10 = hist[9], y11 = hist[10];
        double y12 = hist[11], y13 = hist[12], y14 = hist[13], y15 = hist[14], y16 = hist[15];
        for (int i = 0; i < residual.length; i++) {
            double ob = (RESIDUAL_LUT[residual[i] & 0xFF] + c0 * y1 + c1 * y2 + c2 * y3 + c3 * y4
                    + c4 * y5 + c5 * y6 + c6 * y7 + c7 * y8 + c8 * y9 + c9 * y10 + c10 * y11
                    + c11 * y12 + c12 * y13 + c13 * y14 + c14 * y15 + c15 * y16);
            if (Double.isNaN(ob) || Double.isInfinite(ob)) {
                throw new ArithmeticException("lpc: not a number");
            }
            out.add((int) ob);
            y16 = y15;
            y15 = y14;
            y14 = y13;
            y13 = y12;
            y12 = y11;
            y11 = y10;
            y10 = y9;
            y9 = y8;
            y8 = y7;
            y7 = y6;
            y6 = y5;
            y5 = y4;
            y4 = y3;
            y3 = y2;
            y2 = y1;
            y1 = ob;
        }
        hist[0] = y1;
        hist[1] = y2;
        hist[2] = y3;
        hist[3] = y4;
        hist[4] = y5;
        hist[5] = y6;
        hist[6] = y7;
        hist[7] = y8;
        hist[8] = y9;
        hist[9] = y10;
        hist[10] = y11;
        hist[11] = y12;
        hist[12] = y13;
        hist[13] = y14;
        hist[14] = y15;
        hist[15] = y16;
    }

    static void lpcFilter10(double[] c, byte[] residual, double[] hist, IntList out) {
        double c0 = c[0], c1 = c[1], c2 = c[2], c3 = c[3], c4 = c[4], c5 = c[5], c6 = c[6], c7 = c[7];
        double c8 = c[8], c9 = c[9];
        double y1 = hist[0], y2 = hist[1], y3 = hist[2], y4 = hist[3], y5 = hist[4];
        double y6 = hist[5], y7 = hist[6], y8 = hist[7], y9 = hist[8], y10 = hist[9];
        for (int i = 0; i < residual.length; i++) {
            double ob = (RESIDUAL_LUT[residual[i] & 0xFF] + c0 * y1 + c1 * y2 + c2 * y3 + c3 * y4
                    + c4 * y5 + c5 * y6 + c6 * y7 + c7 * y8 + c8 * y9 + c9 * y10);
            if (Double.isNaN(ob) || Double.isInfinite(ob)) {
                throw new ArithmeticException("lpc: not a number");
            }
            out.add((int) ob);
            y10 = y9;
            y9 = y8;
            y8 = y7;
            y7 = y6;
            y6 = y5;
            y5 = y4;
            y4 = y3;
            y3 = y2;
            y2 = y1;
            y1 = ob;
        }
        hist[0] = y1;
        hist[1] = y2;
        hist[2] = y3;
        hist[3] = y4;
        hist[4] = y5;
        hist[5] = y6;
        hist[6] = y7;
        hist[7] = y8;
        hist[8] = y9;
        hist[9] = y10;
    }

    static final class UnitConcatenator implements Processor {
        private static final byte PAD = (byte) 128;

        public void process(Utterance utt) {
            UnitDatabase db = (UnitDatabase) utt.features.get("sample_info");
            IntList times = (IntList) utt.features.get("target_times");
            int nFrames = times.size;
            Relation unitRel = utt.getRelation(Relation.UNIT);
            double mult = db.coeffRange / 65535.0;
            double cmin = db.coeffMin;
            int channels = db.channels;
            double[] hist = new double[channels];
            int pmI = 0;
            int targetStart = 0;
            IntList pcm = new IntList();
            Item unit = unitRel.head;
            while (unit != null) {
                int targetEnd = ((Integer) unit.features().get("target_end")).intValue();
                Object[] u = (Object[]) unit.features().get("unit");
                Diphone diphone = (Diphone) u[0];
                int part = ((Integer) u[1]).intValue();
                int unitSize = diphone.unitSize(part);
                int span = targetEnd - targetStart;
                boolean inf = span == 0;
                double m = inf ? Double.POSITIVE_INFINITY : ((double) unitSize / (double) span);
                double uIndex = 0.0;
                while (pmI < nFrames && times.data[pmI] <= targetEnd) {
                    int si = diphone.nearestSample(uIndex, part);
                    double[] coeffs = new double[channels];
                    int fb = (diphone.sampleBase + si) * channels;
                    for (int k = 0; k < channels; k++) {
                        coeffs[k] = ((db.frames[fb + k] & 0xFFFF) * mult) + cmin;
                    }
                    int shift = times.data[pmI] - (pmI > 0 ? times.data[pmI - 1] : 0);
                    int srcOff = db.resOff[diphone.sampleBase + si];
                    int usize = db.resLen[diphone.sampleBase + si];
                    byte[] res;
                    if (usize < shift) {
                        int pad = (shift - usize) / 2;
                        res = new byte[shift];
                        for (int k = 0; k < shift; k++) {
                            res[k] = PAD;
                        }
                        System.arraycopy(db.residuals, srcOff, res, pad, usize);
                    } else {
                        int start = (usize - shift) / 2;
                        res = new byte[shift];
                        System.arraycopy(db.residuals, srcOff + start, res, 0, shift);
                    }
                    if (channels == 16) {
                        lpcFilter16(coeffs, res, hist, pcm);
                    } else {
                        lpcFilter10(coeffs, res, hist, pcm);
                    }
                    uIndex += inf ? 0.0 : shift * m;
                    pmI++;
                }
                targetStart = targetEnd;
                unit = unit.next;
            }
            utt.features.put("pcm", pcm.toShorts());
        }
    }
}
