package com.freetts.core;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;

/** PhoneSet, PhoneDurations, PartOfSpeech: the small feature tables. */
final class PhoneSet {
    private final Map<String, String> map = new HashMap<String, String>();

    PhoneSet(String text) {
        for (String line : Text.lines(text)) {
            String[] t = Cart.split(line);
            if (t.length >= 3) {
                map.put(t[0] + t[1], t[2]);
            }
        }
    }

    String getPhoneFeature(String phone, String feature) {
        return map.get(phone + feature);
    }
}

final class PhoneDurations {
    private final Map<String, double[]> map = new HashMap<String, double[]>();

    PhoneDurations(String text) {
        for (String line : Text.lines(text)) {
            String[] t = Cart.split(line);
            map.put(t[0], new double[]{Double.parseDouble(t[1]), Double.parseDouble(t[2])});
        }
    }

    double[] get(String phone) {
        return map.get(phone);
    }
}

final class PartOfSpeech {
    private final Map<String, String> map = new HashMap<String, String>();
    private final String def;

    PartOfSpeech(String text) {
        this.def = "content";
        for (String line : Text.lines(text)) {
            String[] t = Cart.split(line);
            if (t.length >= 2) {
                map.put(t[0], t[1]);
            }
        }
    }

    String get(String word) {
        String v = map.get(word);
        return v == null ? def : v;
    }
}

/** Phraser, Intonator and Durator. */
final class Phraser implements Processor {
    private final Cart cart;

    Phraser(Cart cart) {
        this.cart = cart;
    }

    public void process(Utterance utt) {
        Relation rel = utt.createRelation(Relation.PHRASE);
        Item p = null;
        Item w = utt.getRelation(Relation.WORD).head;
        while (w != null) {
            if (p == null) {
                p = rel.appendItem(null);
                p.set("name", "BB");
            }
            p.addDaughter(w);
            if ("BB".equals(cart.interpretString(w))) {
                p = null;
            }
            w = w.next;
        }
    }
}

final class Intonator implements Processor {
    private final Cart accent;
    private final Cart tone;

    Intonator(Cart accent, Cart tone) {
        this.accent = accent;
        this.tone = tone;
    }

    public void process(Utterance utt) {
        Item syl = utt.getRelation(Relation.SYLLABLE).head;
        while (syl != null) {
            String r = accent.interpretString(syl);
            if (!"NONE".equals(r)) {
                syl.set("accent", r);
            }
            r = tone.interpretString(syl);
            if (!"NONE".equals(r)) {
                syl.set("endtone", r);
            }
            syl = syl.next;
        }
    }
}

final class Durator implements Processor {
    private static final String PATH = "R:SylStructure.parent.parent.R:Token.parent.local_duration_stretch";

    private final Cart cart;
    private final PhoneDurations durations;

    Durator(Cart cart, PhoneDurations durations) {
        this.cart = cart;
        this.durations = durations;
    }

    public void process(Utterance utt) {
        double stretch = utt.voice.durationStretch;
        double end = 0.0;
        Item seg = utt.getRelation(Relation.SEGMENT).head;
        while (seg != null) {
            double zdur = cart.interpretDouble(seg);
            double[] meanStd = durations.get(String.valueOf(seg));
            if (meanStd == null) {
                throw new IllegalStateException("no duration for phone " + seg);
            }
            double mean = meanStd[0];
            double std = meanStd[1];
            double local = Cart.toDouble(seg.findFeature(PATH));
            local = local == 0.0 ? stretch : local * stretch;
            double dur = local * ((zdur * std) + mean);
            end += dur;
            seg.set("end", Double.valueOf(end));
            seg = seg.next;
        }
    }
}

/** Port of en.us.FeatureProcessors. */
final class FeatureProcessors {
    private static final Pattern DOUBLE = Pattern.compile(
            "-?(([0-9]+\\.[0-9]*)|([0-9]+)|(\\.[0-9]+))([eE][-+]?[0-9]+)?");
    private static final Pattern DIGITS = Pattern.compile("[0-9][0-9]*");
    private static final String[] MONTHS = ("jan january feb february mar march apr april may jun june "
            + "jul july aug august sep september oct october nov november dec december").split(" ");
    private static final String[] DAYS = ("sun sunday mon monday tue tuesday wed wednesday thu thursday "
            + "fri friday sat saturday").split(" ");

    private static final String FIRST_SYLLABLE =
            "R:SylStructure.parent.R:Phrase.parent.daughter.R:SylStructure.daughter";
    private static final String LAST_SYLLABLE =
            "R:SylStructure.parent.R:Phrase.parent.daughtern.R:SylStructure.daughter";
    private static final String LAST_LAST_SYLLABLE =
            "R:SylStructure.parent.R:Phrase.parent.daughtern.R:SylStructure.daughtern";
    private static final String SUB_PHRASE = "R:SylStructure.parent.R:Phrase.parent.p";

    private FeatureProcessors() {
    }

    static int rail(int v) {
        return v > 19 ? 19 : v;
    }

    static String railStr(int v) {
        return String.valueOf(rail(v));
    }

    private static boolean isAccented(Item item) {
        return item.contents.features.containsKey("accent") || item.contents.features.containsKey("endtone");
    }

    private static String phoneFeature(Item item, String name) {
        return item.getUtterance().voice.getPhoneFeature(String.valueOf(item), name);
    }

    private static String wordBreak(Item item) {
        Item ww = item.getItemAs(Relation.PHRASE);
        if (ww == null || ww.next != null) {
            return "1";
        }
        String p = String.valueOf(ww.getParent());
        if (p.equals("BB")) {
            return "4";
        }
        if (p.equals("B")) {
            return "3";
        }
        return "1";
    }

    private static String wordPunc(Item item) {
        Item ww = item.getItemAs(Relation.TOKEN);
        if (ww != null && ww.next != null) {
            return "";
        }
        if (ww != null && ww.getParent() != null) {
            Object v = ww.getParent().features().get("punc");
            return v == null ? null : String.valueOf(v);
        }
        return "";
    }

    private static String codaCtype(Item seg, String ctype) {
        Item d = seg.getItemAs(Relation.SYLLABLE_STRUCTURE).getParent().getLastDaughter();
        while (d != null) {
            if ("+".equals(phoneFeature(d, "vc"))) {
                return "0";
            }
            if (ctype.equals(phoneFeature(d, "ctype"))) {
                return "1";
            }
            d = d.prev;
        }
        return "0";
    }

    private static String onsetCtype(Item seg, String ctype) {
        Item d = seg.getItemAs(Relation.SYLLABLE_STRUCTURE).getParent().daughter;
        while (d != null) {
            if ("+".equals(phoneFeature(d, "vc"))) {
                return "0";
            }
            if (ctype.equals(phoneFeature(d, "ctype"))) {
                return "1";
            }
            d = d.next;
        }
        return "0";
    }

    static Map<String, FeatureProc> make(final PartOfSpeech pos) {
        Map<String, FeatureProc> P = new HashMap<String, FeatureProc>();

        P.put("word_break", new FeatureProc() {
            public Object apply(Item item) {
                return wordBreak(item);
            }
        });
        P.put("word_punc", new FeatureProc() {
            public Object apply(Item item) {
                return wordPunc(item);
            }
        });
        P.put("gpos", new FeatureProc() {
            public Object apply(Item item) {
                return pos.get(String.valueOf(item));
            }
        });

        P.put("word_numsyls", new FeatureProc() {
            public Object apply(Item item) {
                int c = 0;
                Item d = item.getItemAs(Relation.SYLLABLE_STRUCTURE).daughter;
                while (d != null) {
                    c++;
                    d = d.next;
                }
                return railStr(c);
            }
        });

        P.put("ssyl_in", new FeatureProc() {
            public Object apply(Item item) {
                int c = 0;
                Item ss = item.getItemAs(Relation.SYLLABLE);
                Item first = item.findItem(FIRST_SYLLABLE);
                Item p = ss.prev;
                while (p != null && !p.equalsShared(first)) {
                    if ("1".equals(p.features().get("stress"))) {
                        c++;
                    }
                    p = p.prev;
                }
                return railStr(c);
            }
        });

        P.put("syl_in", new FeatureProc() {
            public Object apply(Item item) {
                int c = 0;
                Item ss = item.getItemAs(Relation.SYLLABLE);
                Item first = item.findItem(FIRST_SYLLABLE);
                Item p = ss;
                while (p != null) {
                    if (p.equalsShared(first)) {
                        break;
                    }
                    p = p.prev;
                    c++;
                }
                return railStr(c);
            }
        });

        P.put("syl_out", new FeatureProc() {
            public Object apply(Item item) {
                int c = 0;
                Item ss = item.getItemAs(Relation.SYLLABLE);
                Item last = item.findItem(LAST_LAST_SYLLABLE);
                Item p = ss;
                while (p != null) {
                    if (p.equalsShared(last)) {
                        break;
                    }
                    c++;
                    p = p.next;
                }
                return railStr(c);
            }
        });

        P.put("ssyl_out", new FeatureProc() {
            public Object apply(Item item) {
                int c = 0;
                Item ss = item.getItemAs(Relation.SYLLABLE);
                Item last = item.findItem(LAST_SYLLABLE);
                Item p = ss.next;
                while (p != null) {
                    if ("1".equals(p.features().get("stress"))) {
                        c++;
                    }
                    if (p.equalsShared(last)) {
                        break;
                    }
                    p = p.next;
                }
                return railStr(c);
            }
        });

        FeatureProc sylBreak = new FeatureProc() {
            public Object apply(Item syl) {
                Item ss = syl.getItemAs(Relation.SYLLABLE_STRUCTURE);
                if (ss == null) {
                    return "1";
                }
                if (ss.next != null) {
                    return "0";
                }
                if (ss.getParent() == null) {
                    return "1";
                }
                return wordBreak(ss.getParent());
            }
        };
        P.put("syl_break", sylBreak);
        P.put("old_syl_break", sylBreak);

        P.put("num_digits", new FeatureProc() {
            public Object apply(Item item) {
                Object n = item.features().get("name");
                return railStr(n == null ? 0 : String.valueOf(n).length());
            }
        });

        P.put("month_range", new FeatureProc() {
            public Object apply(Item item) {
                int v = Integer.parseInt(String.valueOf(item.features().get("name")));
                return (v > 0 && v < 32) ? "1" : "0";
            }
        });

        P.put("token_pos_guess", new FeatureProc() {
            public Object apply(Item item) {
                String dc = String.valueOf(item.features().get("name")).toLowerCase(java.util.Locale.ROOT);
                if (DIGITS.matcher(dc).matches()) {
                    return "numeric";
                }
                if (DOUBLE.matcher(dc).matches()) {
                    return "number";
                }
                for (String m : MONTHS) {
                    if (m.equals(dc)) {
                        return "month";
                    }
                }
                for (String d : DAYS) {
                    if (d.equals(dc)) {
                        return "day";
                    }
                }
                if (dc.equals("a")) {
                    return "a";
                }
                if (dc.equals("flight")) {
                    return "flight";
                }
                if (dc.equals("to")) {
                    return "to";
                }
                return "_other_";
            }
        });

        P.put("segment_duration", new FeatureProc() {
            public Object apply(Item seg) {
                if (seg == null) {
                    return "0";
                }
                if (seg.prev == null) {
                    return Cart.jstr(seg.features().get("end"));
                }
                return Cart.jstr(Cart.toDouble(seg.features().get("end"))
                        - Cart.toDouble(seg.prev.features().get("end")));
            }
        });

        P.put("sub_phrases", new FeatureProc() {
            public Object apply(Item item) {
                int c = 0;
                Item p = item.findItem(SUB_PHRASE);
                while (p != null) {
                    c++;
                    p = p.prev;
                }
                return railStr(c);
            }
        });

        P.put("asyl_in", new FeatureProc() {
            public Object apply(Item item) {
                int c = 0;
                Item ss = item.getItemAs(Relation.SYLLABLE);
                Item first = item.findItem(FIRST_SYLLABLE);
                Item p = ss;
                while (p != null) {
                    if (isAccented(p)) {
                        c++;
                    }
                    if (p.equalsShared(first)) {
                        break;
                    }
                    p = p.prev;
                }
                return railStr(c);
            }
        });

        P.put("last_accent", new FeatureProc() {
            public Object apply(Item item) {
                int c = 0;
                Item p = item.getItemAs(Relation.SYLLABLE);
                while (p != null) {
                    if (isAccented(p)) {
                        break;
                    }
                    p = p.prev;
                    c++;
                }
                return railStr(c);
            }
        });

        P.put("pos_in_syl", new FeatureProc() {
            public Object apply(Item item) {
                int c = -1;
                Item p = item.getItemAs(Relation.SYLLABLE_STRUCTURE);
                while (p != null) {
                    c++;
                    p = p.prev;
                }
                return railStr(c);
            }
        });

        P.put("position_type", new FeatureProc() {
            public Object apply(Item item) {
                Item s = item.getItemAs(Relation.SYLLABLE_STRUCTURE);
                if (s == null) {
                    return "single";
                }
                if (s.next == null) {
                    return s.prev == null ? "single" : "final";
                }
                if (s.prev == null) {
                    return "initial";
                }
                return "mid";
            }
        });

        String[] phNames = {"ph_cplace", "ph_ctype", "ph_cvox", "ph_vc", "ph_vfront", "ph_vheight",
                "ph_vlng", "ph_vrnd"};
        String[] phFeats = {"cplace", "ctype", "cvox", "vc", "vfront", "vheight", "vlng", "vrnd"};
        for (int i = 0; i < phNames.length; i++) {
            final String f = phFeats[i];
            P.put(phNames[i], new FeatureProc() {
                public Object apply(Item item) {
                    return phoneFeature(item, f);
                }
            });
        }

        P.put("seg_coda_fric", new FeatureProc() {
            public Object apply(Item seg) {
                return codaCtype(seg, "f");
            }
        });
        P.put("seg_onset_fric", new FeatureProc() {
            public Object apply(Item seg) {
                return onsetCtype(seg, "f");
            }
        });
        P.put("seg_coda_stop", new FeatureProc() {
            public Object apply(Item seg) {
                return codaCtype(seg, "s");
            }
        });
        P.put("seg_onset_stop", new FeatureProc() {
            public Object apply(Item seg) {
                return onsetCtype(seg, "s");
            }
        });
        P.put("seg_coda_nasal", new FeatureProc() {
            public Object apply(Item seg) {
                return codaCtype(seg, "n");
            }
        });
        P.put("seg_onset_nasal", new FeatureProc() {
            public Object apply(Item seg) {
                return onsetCtype(seg, "n");
            }
        });
        P.put("seg_coda_glide", new FeatureProc() {
            public Object apply(Item seg) {
                return "0".equals(codaCtype(seg, "r")) ? codaCtype(seg, "l") : "1";
            }
        });
        P.put("seg_onset_glide", new FeatureProc() {
            public Object apply(Item seg) {
                return "0".equals(onsetCtype(seg, "r")) ? onsetCtype(seg, "l") : "1";
            }
        });

        P.put("seg_onsetcoda", new FeatureProc() {
            public Object apply(Item seg) {
                Item s = seg.getItemAs(Relation.SYLLABLE_STRUCTURE);
                if (s == null) {
                    return "coda";
                }
                s = s.next;
                while (s != null) {
                    if ("+".equals(phoneFeature(s, "vc"))) {
                        return "onset";
                    }
                    s = s.next;
                }
                return "coda";
            }
        });

        P.put("syl_onsetsize", new FeatureProc() {
            public Object apply(Item syl) {
                int c = 0;
                Item d = syl.getItemAs(Relation.SYLLABLE_STRUCTURE).daughter;
                while (d != null) {
                    if ("+".equals(phoneFeature(d, "vc"))) {
                        break;
                    }
                    c++;
                    d = d.next;
                }
                return railStr(c);
            }
        });

        P.put("syl_codasize", new FeatureProc() {
            public Object apply(Item syl) {
                int c = 0;
                Item d = syl.getItemAs(Relation.SYLLABLE_STRUCTURE).getLastDaughter();
                while (d != null) {
                    if ("+".equals(phoneFeature(d, "vc"))) {
                        break;
                    }
                    d = d.prev;
                    c++;
                }
                return railStr(c);
            }
        });

        P.put("accented", new FeatureProc() {
            public Object apply(Item item) {
                return isAccented(item) ? "1" : "0";
            }
        });
        return P;
    }
}
