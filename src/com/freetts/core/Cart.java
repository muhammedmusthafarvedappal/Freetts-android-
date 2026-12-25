package com.freetts.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Port of freetts.cart.CARTImpl: a classification and regression tree over item features. */
final class Cart {

    private static final int LEAF = 0;
    private static final int MATCHES = 1;
    private static final int CMP = 2;

    private static final int OP_MATCHES = 0;
    private static final int OP_LT = 1;
    private static final int OP_GT = 2;
    private static final int OP_EQ = 3;

    private int[] kind;
    private Object[] leaf;
    private String[] feature;
    private int[] op;
    private Pattern[] pat;
    private double[] fval;
    private String[] sval;
    private int[] qtrue;
    private int[] qfalse;
    private int size;

    private Cart() {
    }

    static Cart fromLines(String text) {
        Cart c = new Cart();
        c.parse(text);
        return c;
    }

    private void ensure() {
        if (kind == null) {
            int cap = 512;
            kind = new int[cap];
            leaf = new Object[cap];
            feature = new String[cap];
            op = new int[cap];
            pat = new Pattern[cap];
            fval = new double[cap];
            sval = new String[cap];
            qtrue = new int[cap];
            qfalse = new int[cap];
        } else if (size == kind.length) {
            int cap = size * 2;
            kind = java.util.Arrays.copyOf(kind, cap);
            leaf = java.util.Arrays.copyOf(leaf, cap);
            feature = java.util.Arrays.copyOf(feature, cap);
            op = java.util.Arrays.copyOf(op, cap);
            pat = java.util.Arrays.copyOf(pat, cap);
            fval = java.util.Arrays.copyOf(fval, cap);
            sval = java.util.Arrays.copyOf(sval, cap);
            qtrue = java.util.Arrays.copyOf(qtrue, cap);
            qfalse = java.util.Arrays.copyOf(qfalse, cap);
        }
    }

    private void parse(String text) {
        String[] lines = text.split("\n", -1);
        for (String raw : lines) {
            String line = raw.endsWith("\r") ? raw.substring(0, raw.length() - 1) : raw;
            if (line.startsWith("***") || line.trim().length() == 0) {
                continue;
            }
            String[] t = split(line);
            String k = t[0];
            if (k.equals("TOTAL")) {
                continue;
            }
            if (k.equals("LEAF")) {
                ensure();
                kind[size] = LEAF;
                leaf[size] = parseValue(t[1]);
                size++;
            } else if (k.equals("NODE")) {
                ensure();
                int idx = size;
                String feat = t[1];
                String operand = t[2];
                Object value = parseValue(t[3]);
                int qf = Integer.parseInt(t[4]);
                kind[idx] = CMP;
                feature[idx] = feat;
                if (operand.equals("MATCHES")) {
                    kind[idx] = MATCHES;
                    op[idx] = OP_MATCHES;
                    pat[idx] = Pattern.compile(jstr(value));
                    qtrue[idx] = idx + 1;
                    qfalse[idx] = qf;
                } else if (operand.equals("<")) {
                    op[idx] = OP_LT;
                    fval[idx] = toDouble(value);
                    sval[idx] = jstr(value);
                    qtrue[idx] = idx + 1;
                    qfalse[idx] = qf;
                } else if (operand.equals(">")) {
                    op[idx] = OP_GT;
                    fval[idx] = toDouble(value);
                    sval[idx] = jstr(value);
                    qtrue[idx] = idx + 1;
                    qfalse[idx] = qf;
                } else if (operand.equals("=")) {
                    op[idx] = OP_EQ;
                    sval[idx] = jstr(value);
                    qtrue[idx] = idx + 1;
                    qfalse[idx] = qf;
                } else {
                    throw new IllegalArgumentException("Invalid comparison type: " + operand);
                }
                size++;
            } else {
                throw new IllegalArgumentException("Invalid CART type: " + k);
            }
        }
    }

    static String[] split(String line) {
        List<String> out = new ArrayList<String>(6);
        int n = line.length();
        int i = 0;
        while (i < n) {
            while (i < n && isSpace(line.charAt(i))) {
                i++;
            }
            if (i >= n) {
                break;
            }
            int s = i;
            while (i < n && !isSpace(line.charAt(i))) {
                i++;
            }
            out.add(line.substring(s, i));
        }
        return out.toArray(new String[0]);
    }

    private static boolean isSpace(char c) {
        return c == ' ' || c == '\t' || c == '\n' || c == '\r' || c == '\f' || c == 0x0b;
    }

    private static Object parseValue(String s) {
        int p = s.indexOf('(');
        String typ = s.substring(0, p);
        String val = s.substring(p + 1, s.length() - 1);
        if (typ.equals("String")) {
            return val;
        }
        if (typ.equals("Float")) {
            return Double.valueOf(val);
        }
        if (typ.equals("Integer")) {
            return Integer.valueOf(val);
        }
        if (typ.equals("List")) {
            String[] parts = val.split(",", -1);
            int[] out = new int[parts.length];
            int k = 0;
            for (String part : parts) {
                if (part.length() != 0) {
                    out[k++] = (int) Math.round(Double.parseDouble(part));
                }
            }
            return java.util.Arrays.copyOf(out, k);
        }
        throw new IllegalArgumentException("Unknown type: " + typ);
    }

    /** Java style toString for the value types used in CART files (freetts.cart.jstr). */
    static String jstr(Object v) {
        if (v instanceof Double || v instanceof Float) {
            double d = ((Number) v).doubleValue();
            if (d == (long) d && Math.abs(d) < 1e7) {
                return String.format(Locale.ROOT, "%.1f", d);
            }
            return pyRepr(d);
        }
        return String.valueOf(v);
    }

    /** Python repr() of a float, close enough for CART string comparisons. */
    static String pyRepr(double d) {
        if (Double.isNaN(d)) {
            return "nan";
        }
        if (Double.isInfinite(d)) {
            return d > 0 ? "inf" : "-inf";
        }
        String s = Double.toString(d);
        int e = s.indexOf('E');
        if (e < 0) {
            return s;
        }
        String mant = s.substring(0, e);
        String ex = s.substring(e + 1);
        if (mant.endsWith(".0")) {
            mant = mant.substring(0, mant.length() - 2);
        }
        boolean neg = ex.startsWith("-");
        if (neg || ex.startsWith("+")) {
            ex = ex.substring(1);
        }
        while (ex.length() > 2 && ex.charAt(0) == '0') {
            ex = ex.substring(1);
        }
        return mant + "e" + (neg ? "-" : "+") + ex;
    }

    static double toDouble(Object v) {
        if (v instanceof Number) {
            return ((Number) v).doubleValue();
        }
        if (v == null) {
            return 0.0;
        }
        try {
            return Double.parseDouble(String.valueOf(v));
        } catch (NumberFormatException e) {
            return 0.0;
        }
    }

    Object interpret(Item item) {
        int i = 0;
        while (true) {
            int k = kind[i];
            if (k == LEAF) {
                return leaf[i];
            }
            Object val = item.findFeature(feature[i]);
            if (k == MATCHES) {
                i = pat[i].matcher(jstr(val)).matches() ? qtrue[i] : qfalse[i];
            } else {
                int o = op[i];
                if (o == OP_EQ) {
                    i = jstr(val).equals(sval[i]) ? qtrue[i] : qfalse[i];
                } else {
                    double f = toDouble(val);
                    boolean r = (o == OP_LT) ? (f < fval[i]) : (f > fval[i]);
                    i = r ? qtrue[i] : qfalse[i];
                }
            }
        }
    }

    double interpretDouble(Item item) {
        return toDouble(interpret(item));
    }

    String interpretString(Item item) {
        return jstr(interpret(item));
    }
}
