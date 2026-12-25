package com.freetts.core;

import java.util.ArrayList;
import java.util.List;

/** Segmenter, PauseGenerator, PostLexicalAnalyzer and ContourGenerator. */
final class Segmenter implements Processor {
    public void process(Utterance utt) {
        Relation syl = utt.createRelation(Relation.SYLLABLE);
        Relation sylstructure = utt.createRelation(Relation.SYLLABLE_STRUCTURE);
        Relation seg = utt.createRelation(Relation.SEGMENT);
        Lexicon lex = utt.voice.lexicon;
        Item word = utt.getRelation(Relation.WORD).head;
        while (word != null) {
            Item ssword = sylstructure.appendItem(word);
            Item sylitem = null;
            Item sssyl = null;
            String stress = "0";
            List<String> syllableList = null;
            Item token = word.getItemAs(Relation.TOKEN);
            List<String> phones = null;
            if (token != null) {
                Item parent = token.getParent();
                if (parent != null && parent.features().containsKey("phones")) {
                    Object ph = parent.features().get("phones");
                    if (ph instanceof List) {
                        phones = new ArrayList<String>();
                        for (Object o : (List<?>) ph) {
                            phones.add(String.valueOf(o));
                        }
                    }
                }
            }
            if (phones == null) {
                phones = lex.getPhones(String.valueOf(word));
            }
            if (phones == null) {
                phones = new ArrayList<String>();
            }
            for (int j = 0; j < phones.size(); j++) {
                if (sylitem == null) {
                    sylitem = syl.appendItem(null);
                    sssyl = ssword.addDaughter(sylitem);
                    stress = "0";
                    syllableList = new ArrayList<String>();
                }
                Item segitem = seg.appendItem(null);
                String p = phones.get(j);
                if (p.endsWith("1")) {
                    stress = "1";
                    p = p.substring(0, p.length() - 1);
                    phones.set(j, p);
                }
                segitem.set("name", p);
                sssyl.addDaughter(segitem);
                syllableList.add(p);
                if (lex.isSyllableBoundary(syllableList, phones, j + 1)) {
                    sylitem = null;
                    if (sssyl != null) {
                        sssyl.set("stress", stress);
                    }
                }
            }
            word = word.next;
        }
    }
}

final class PauseGenerator implements Processor {
    private static final String SEG_PATH = "R:SylStructure.daughtern.daughtern.R:Segment";

    public void process(Utterance utt) {
        Object silence = utt.voice.features.get("silence");
        Item phraseHead = utt.getRelation(Relation.PHRASE).head;
        if (phraseHead == null) {
            return;
        }
        Relation segment = utt.getRelation(Relation.SEGMENT);
        Item s = segment.head;
        if (s == null) {
            s = segment.appendItem(null);
        } else {
            s = s.prependItem(null);
        }
        s.set("name", silence);
        Item phrase = phraseHead;
        while (phrase != null) {
            Item word = phrase.getLastDaughter();
            while (word != null) {
                Item seg = word.findItem(SEG_PATH);
                if (seg != null) {
                    Item pause = seg.appendItem(null);
                    pause.set("name", silence);
                    break;
                }
                word = word.prev;
            }
            phrase = phrase.next;
        }
    }
}

final class PostLexicalAnalyzer {
    private static final String WORD_PATH = "R:SylStructure.parent.parent.name";

    void process(Utterance utt) {
        fixApostrophe(utt);
        fixTheIy(utt);
    }

    private void fixApostrophe(Utterance utt) {
        Voice voice = utt.voice;
        Item item = utt.getRelation(Relation.SEGMENT).head;
        while (item != null) {
            String word = String.valueOf(item.findFeature(WORD_PATH));
            if (word.equals("'s")) {
                String pname = String.valueOf(item.prev);
                String ctype = voice.getPhoneFeature(pname, "ctype");
                String cplace = voice.getPhoneFeature(pname, "cplace");
                if (ctype == null) {
                    ctype = "";
                }
                if (cplace == null) {
                    cplace = "";
                }
                if (ctype.length() > 0 && "fa".contains(ctype)
                        && !(cplace.length() > 0 && "dbg".contains(cplace))) {
                    prependSchwa(item);
                } else if ("-".equals(voice.getPhoneFeature(pname, "cvox"))) {
                    item.set("name", "s");
                }
            } else if (word.equals("'ve") || word.equals("'ll") || word.equals("'d")) {
                if ("-".equals(String.valueOf(item.findFeature("p.ph_vc")))) {
                    prependSchwa(item);
                }
            }
            item = item.next;
        }
    }

    private static void prependSchwa(Item item) {
        Item schwa = item.prependItem(null);
        schwa.set("name", "ax");
        Item ss = item.getItemAs(Relation.SYLLABLE_STRUCTURE);
        if (ss != null) {
            ss.prependItem(schwa);
        }
    }

    private void fixTheIy(Utterance utt) {
        Item item = utt.getRelation(Relation.SEGMENT).head;
        while (item != null) {
            if (String.valueOf(item).equals("ax")) {
                String word = String.valueOf(item.findFeature(WORD_PATH));
                if (word.equals("the") && "+".equals(String.valueOf(item.findFeature("n.ph_vc")))) {
                    item.set("name", "iy");
                }
            }
            item = item.next;
        }
    }
}

final class ContourGenerator implements Processor {
    private static final String END_PATH = "R:SylStructure.daughter.R:Segment.p.end";
    private static final String LAST_DAUGHTER_END = "R:SylStructure.daughtern.end";
    private static final String POST_BREAK = "R:SylStructure.daughter.R:Segment.p.name";
    private static final String PRE_BREAK = "R:SylStructure.daughtern.R:Segment.n.name";
    private static final String VOWEL_MID = "R:Segment.p.end";
    private static final String LOCAL_SHIFT = "R:SylStructure.parent.R:Token.parent.local_f0_shift";
    private static final String LOCAL_RANGE = "R:SylStructure.parent.R:Token.parent.local_f0_range";

    private static final class Term {
        final String feature;
        final double start, mid, end;
        final String type;

        Term(String feature, double start, double mid, double end, String type) {
            this.feature = feature;
            this.start = start;
            this.mid = mid;
            this.end = end;
            this.type = type;
        }
    }

    private final double modelMean;
    private final double modelStddev;
    private final List<Term> terms = new ArrayList<Term>();

    ContourGenerator(String text, double modelMean, double modelStddev) {
        this.modelMean = modelMean;
        this.modelStddev = modelStddev;
        for (String line : Text.lines(text)) {
            String[] t = Cart.split(line);
            String typ = t[4].equals("null") ? null : t[4];
            terms.add(new Term(t[0], Double.parseDouble(t[1]), Double.parseDouble(t[2]),
                    Double.parseDouble(t[3]), typ));
        }
    }

    private double mapF0(double val, double mean, double stddev) {
        return (((val - modelMean) / modelStddev) * stddev) + mean;
    }

    private double[] applyLr(Item syl) {
        Term t0 = terms.get(0);
        double start = t0.start;
        double mid = t0.mid;
        double end = t0.end;
        for (int i = 1; i < terms.size(); i++) {
            Term term = terms.get(i);
            Object value = syl.findFeature(term.feature);
            double fv;
            if (term.type != null) {
                fv = String.valueOf(value).equals(term.type) ? 1.0 : 0.0;
            } else {
                fv = Double.parseDouble(String.valueOf(value));
            }
            start += fv * term.start;
            mid += fv * term.mid;
            end += fv * term.end;
        }
        return new double[]{start, mid, end};
    }

    private double vowelMid(Item syl) {
        Voice voice = syl.getUtterance().voice;
        Item first = syl.getItemAs(Relation.SYLLABLE_STRUCTURE).daughter;
        Item seg = first;
        while (seg != null) {
            if ("+".equals(voice.getPhoneFeature(String.valueOf(seg), "vc"))) {
                return (Cart.toDouble(seg.features().get("end"))
                        + Cart.toDouble(seg.findFeature(VOWEL_MID))) / 2.0;
            }
            seg = seg.next;
        }
        if (first == null) {
            return 0.0;
        }
        return (Cart.toDouble(first.features().get("end"))
                + Cart.toDouble(first.findFeature(VOWEL_MID))) / 2.0;
    }

    private static void addTarget(Relation target, double pos, double f0) {
        Item item = target.appendItem(null);
        item.set("pos", Double.valueOf(pos));
        item.set("f0", Double.valueOf(f0 > 500.0 ? 500.0 : (f0 < 50.0 ? 50.0 : f0)));
    }

    public void process(Utterance utt) {
        Voice voice = utt.voice;
        double mean = voice.pitch * voice.pitchShift;
        double stddev = voice.pitchRange;
        Relation target = utt.createRelation(Relation.TARGET);
        double lend = 0.0;
        Item syl = utt.getRelation(Relation.SYLLABLE).head;
        while (syl != null) {
            if (syl.getItemAs(Relation.SYLLABLE_STRUCTURE).hasDaughters()) {
                double localMean = Cart.toDouble(syl.findFeature(LOCAL_SHIFT));
                localMean = localMean == 0.0 ? mean : localMean * mean;
                double localStd = Cart.toDouble(syl.findFeature(LOCAL_RANGE));
                if (localStd == 0.0) {
                    localStd = stddev;
                }
                double[] lr = applyLr(syl);
                double istart = lr[0];
                double imid = lr[1];
                double iend = lr[2];
                boolean postBreak = syl.prev == null
                        || String.valueOf(syl.findFeature(POST_BREAK)).equals("pau");
                if (postBreak) {
                    lend = mapF0(istart, localMean, localStd);
                }
                double val = Cart.toDouble(syl.findFeature(END_PATH));
                addTarget(target, val, mapF0((istart + lend) / 2.0, localMean, localStd));
                addTarget(target, vowelMid(syl), mapF0(imid, localMean, localStd));
                lend = mapF0(iend, localMean, localStd);
                boolean preBreak = syl.next == null
                        || String.valueOf(syl.findFeature(PRE_BREAK)).equals("pau");
                if (preBreak) {
                    double ev = Cart.toDouble(syl.findFeature(LAST_DAUGHTER_END));
                    addTarget(target, ev, mapF0(iend, localMean, localStd));
                }
            }
            syl = syl.next;
        }
        if (utt.getRelation(Relation.SEGMENT).head != null) {
            Item first = target.head;
            if (first == null) {
                addTarget(target, 0, mean);
            } else if (Cart.toDouble(first.features().get("pos")) > 0) {
                Item nw = first.prependItem(null);
                nw.set("pos", Double.valueOf(0.0));
                nw.set("f0", first.features().get("f0"));
            }
            Item last = target.tail;
            Item lastSeg = utt.getRelation(Relation.SEGMENT).tail;
            double segEnd = 0.0;
            if (lastSeg != null) {
                segEnd = Cart.toDouble(lastSeg.features().get("end"));
            }
            if (Cart.toDouble(last.features().get("pos")) < segEnd) {
                addTarget(target, segEnd, Cart.toDouble(last.features().get("f0")));
            }
        }
    }
}
