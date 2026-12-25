package com.freetts.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Reads the FreeTTS text resources: one helper, then the small tables. */
final class Text {
    static List<String> lines(String text) {
        List<String> out = new ArrayList<String>();
        for (String raw : text.split("\n", -1)) {
            String line = raw.endsWith("\r") ? raw.substring(0, raw.length() - 1) : raw;
            if (line.length() > 0 && !line.startsWith("***")) {
                out.add(line);
            }
        }
        return out;
    }
}

/** Port of freetts.lexicon.LetterToSoundImpl. */
final class LetterToSound {
    private static final int WINDOW = 4;

    private final Map<String, Integer> index = new HashMap<String, Integer>();
    private final List<String> kind = new ArrayList<String>();
    private final List<Integer> fidx = new ArrayList<Integer>();
    private final List<String> fchar = new ArrayList<String>();
    private final List<Integer> qtrue = new ArrayList<Integer>();
    private final List<Integer> qfalse = new ArrayList<Integer>();
    private final List<String[]> phones = new ArrayList<String[]>();

    LetterToSound(String text) {
        for (String line : Text.lines(text)) {
            String[] t = Cart.split(line);
            String k = t[0];
            if (k.equals("STATE")) {
                kind.add("S");
                fidx.add(Integer.valueOf(t[1]));
                fchar.add(t[2]);
                qtrue.add(Integer.valueOf(t[3]));
                qfalse.add(Integer.valueOf(t[4]));
                phones.add(null);
            } else if (k.equals("PHONE")) {
                kind.add("P");
                fidx.add(Integer.valueOf(0));
                fchar.add("");
                qtrue.add(Integer.valueOf(0));
                qfalse.add(Integer.valueOf(0));
                String p = t[1];
                if (p.equals("epsilon")) {
                    phones.add(new String[0]);
                } else {
                    int i = p.indexOf('-');
                    if (i >= 0) {
                        phones.add(new String[]{p.substring(0, i), p.substring(i + 1)});
                    } else {
                        phones.add(new String[]{p});
                    }
                }
            } else if (k.equals("INDEX")) {
                index.put(t[2], Integer.valueOf(t[1]));
            }
        }
    }

    List<String> getPhones(String word) {
        List<String> out = new ArrayList<String>();
        int n = word.length();
        String[] full = new String[n + 2 * WINDOW];
        for (int i = 0; i < full.length; i++) {
            full[i] = "0";
        }
        full[WINDOW - 1] = "#";
        for (int i = 0; i < n; i++) {
            full[WINDOW + i] = String.valueOf(word.charAt(i));
        }
        for (int i = 0; i < WINDOW - 1; i++) {
            full[full.length - i - 1] = "0";
        }
        full[full.length - WINDOW] = "#";
        String[] buff = new String[WINDOW * 2];
        for (int pos = 0; pos < n; pos++) {
            for (int i = 0; i < WINDOW; i++) {
                buff[i] = full[pos + i];
                buff[i + WINDOW] = full[i + pos + 1 + WINDOW];
            }
            Integer start = index.get(String.valueOf(word.charAt(pos)));
            if (start == null) {
                continue;
            }
            int s = start.intValue();
            while (kind.get(s).equals("S")) {
                s = buff[fidx.get(s).intValue()].equals(fchar.get(s))
                        ? qtrue.get(s).intValue() : qfalse.get(s).intValue();
            }
            String[] ph = phones.get(s);
            for (int i = 0; i < ph.length; i++) {
                out.add(ph[i]);
            }
        }
        return out;
    }
}

/** Port of freetts.lexicon.LexiconImpl / en.us.CMULexicon. */
final class Lexicon {
    private static final String VOWELS = "aeiou";
    private static final String GLIDES_LIQUIDS = "wylr";
    private static final String NASALS = "nm";
    private static final String VOICED_OBSTRUENTS = "bdgjlmnnnrvwyz";

    private final List<String> partsOfSpeech = new ArrayList<String>();
    private final Map<String, String> compiled;
    private final Map<String, String> addenda;
    private final LetterToSound lts;

    Lexicon(String compiledText, String addendaText, String ltsText) {
        this.compiled = load(compiledText);
        this.addenda = load(addendaText);
        this.lts = new LetterToSound(ltsText);
    }

    private Map<String, String> load(String text) {
        Map<String, String> d = new HashMap<String, String>(1 << 17);
        for (String line : Text.lines(text)) {
            String[] t = line.split("\t", -1);
            String wp = t[0];
            if (wp.length() == 0) {
                continue;
            }
            String pos = wp.substring(wp.length() - 1);
            if (!partsOfSpeech.contains(pos)) {
                partsOfSpeech.add(pos);
            }
            d.put(wp, t.length > 1 ? t[1] : "");
        }
        return d;
    }

    private String[] lookup(Map<String, String> d, String word, String pos) {
        String p0 = pos == null ? "0" : pos;
        String v = d.get(word + p0);
        if (v == null) {
            for (String p : partsOfSpeech) {
                if (!p.equals(p0)) {
                    v = d.get(word + p);
                    if (v != null) {
                        break;
                    }
                }
            }
        }
        return v == null ? null : Cart.split(v);
    }

    List<String> getPhones(String word, String pos, boolean useLts) {
        String[] v = lookup(addenda, word, pos);
        if (v == null) {
            v = lookup(compiled, word, pos);
        }
        if (v == null && useLts) {
            return lts.getPhones(word);
        }
        if (v == null) {
            return null;
        }
        List<String> out = new ArrayList<String>(v.length);
        for (int i = 0; i < v.length; i++) {
            out.add(v[i]);
        }
        return out;
    }

    List<String> getPhones(String word) {
        return getPhones(word, null, true);
    }

    private static boolean isVowel(String p) {
        return p.length() > 0 && VOWELS.indexOf(p.charAt(0)) >= 0;
    }

    private static int sonority(String p) {
        if (p.length() == 0) {
            return 1;
        }
        char c = p.charAt(0);
        if (isVowel(p) || p.equals("pau")) {
            return 5;
        }
        if (GLIDES_LIQUIDS.indexOf(c) >= 0) {
            return 4;
        }
        if (NASALS.indexOf(c) >= 0) {
            return 3;
        }
        if (VOICED_OBSTRUENTS.indexOf(c) >= 0) {
            return 2;
        }
        return 1;
    }

    boolean isSyllableBoundary(List<String> syllablePhones, List<String> wordPhones, int current) {
        int n = wordPhones.size();
        if (current >= n) {
            return true;
        }
        if (wordPhones.get(current).equals("pau")) {
            return true;
        }
        boolean vowelAhead = false;
        for (int i = current; i < n; i++) {
            if (isVowel(wordPhones.get(i))) {
                vowelAhead = true;
                break;
            }
        }
        if (!vowelAhead) {
            return false;
        }
        boolean hasVowel = false;
        for (String p : syllablePhones) {
            if (isVowel(p)) {
                hasVowel = true;
                break;
            }
        }
        if (!hasVowel) {
            return false;
        }
        if (isVowel(wordPhones.get(current))) {
            return true;
        }
        if (current == n - 1) {
            return false;
        }
        int p = sonority(syllablePhones.get(syllablePhones.size() - 1));
        int nn = sonority(wordPhones.get(current));
        int nnn = sonority(wordPhones.get(current + 1));
        return p <= nn && nn <= nnn;
    }
}
