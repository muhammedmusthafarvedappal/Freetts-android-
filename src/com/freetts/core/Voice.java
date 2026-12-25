package com.freetts.core;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The Kevin voice: text -> utterances -> processors -> 16 kHz or 8 kHz PCM. */
final class Voice {
    final Map<String, Object> features = new HashMap<String, Object>();
    double pitch = 100.0;
    double pitchRange = 11.0;
    double pitchShift = 1.0;
    double durationStretch = 1.0;

    final Lexicon lexicon;
    final PhoneSet phoneSet;
    final UnitDatabase db;
    final int sampleRate;

    private final Map<String, FeatureProc> featureProcessors;
    private final List<Processor> processors = new ArrayList<Processor>();

    Voice(Res res, String dbFile) throws IOException {
        features.put("silence", "pau");
        lexicon = new Lexicon(res.readText("cmulex_compiled.txt"), res.readText("cmulex_addenda.txt"),
                res.readText("cmulex_lts.txt"));
        phoneSet = new PhoneSet(res.readText("phoneset.txt"));
        PartOfSpeech pos = new PartOfSpeech(res.readText("part_of_speech.txt"));
        featureProcessors = FeatureProcessors.make(pos);

        InputStream in = res.open(dbFile);
        try {
            db = UnitDatabase.loadBinary(in);
        } finally {
            try {
                in.close();
            } catch (IOException ignored) {
                // nothing useful to do
            }
        }
        sampleRate = db.sampleRate;

        processors.add(new TokenToWords(Cart.fromLines(res.readText("nums_cart.txt")),
                new PronounceableFSM(res.readText("prefix_fsm.txt"), true),
                new PronounceableFSM(res.readText("suffix_fsm.txt"), false)));
        processors.add(new PartOfSpeechTagger());
        processors.add(new Phraser(Cart.fromLines(res.readText("phrasing_cart.txt"))));
        processors.add(new Segmenter());
        processors.add(new PauseGenerator());
        processors.add(new Intonator(Cart.fromLines(res.readText("int_accent_cart.txt")),
                Cart.fromLines(res.readText("int_tone_cart.txt"))));
        processors.add(new DiphonePostLex());
        processors.add(new Durator(Cart.fromLines(res.readText("durz_cart.txt")),
                new PhoneDurations(res.readText("dur_stat.txt"))));
        processors.add(new ContourGenerator(res.readText("f0_lr_terms.txt"), 170.0, 34.0));
        processors.add(new Synth.DiphoneUnitSelector(db));
        processors.add(new Synth.PitchmarkGenerator());
        processors.add(new Synth.UnitConcatenator());
    }

    void setRate(double wpm) {
        if (wpm > 0 && wpm < 1000) {
            durationStretch = 150.0 / wpm;
        }
    }

    FeatureProc getFeatureProcessor(String name) {
        return featureProcessors.get(name);
    }

    String getPhoneFeature(String phone, String feature) {
        return phoneSet.getPhoneFeature(phone, feature);
    }

    /** ah -> aa, then the English post-lexical fixes (CMUDiphoneVoicePostLexicalAnalyzer). */
    private static final class DiphonePostLex implements Processor {
        private final PostLexicalAnalyzer english = new PostLexicalAnalyzer();

        public void process(Utterance utt) {
            Item item = utt.getRelation(Relation.SEGMENT).head;
            while (item != null) {
                if ("ah".equals(item.features().get("name"))) {
                    item.set("name", "aa");
                }
                item = item.next;
            }
            english.process(utt);
        }
    }

    private static final class PartOfSpeechTagger implements Processor {
        public void process(Utterance utt) {
            // the CARTs carry the part-of-speech features directly
        }
    }

    private Utterance makeUtterance(List<Token> tokens) {
        Utterance utt = new Utterance(this);
        Relation rel = utt.createRelation(Relation.TOKEN);
        for (Token tok : tokens) {
            if (tok.word.length() > 0) {
                Item item = rel.appendItem(null);
                Map<String, Object> f = item.features();
                f.put("name", tok.word);
                f.put("whitespace", tok.whitespace);
                f.put("prepunctuation", tok.prepunctuation);
                f.put("punc", tok.postpunctuation);
                f.put("file_pos", Integer.valueOf(tok.position));
                f.put("file_start", Integer.valueOf(
                        tok.position - tok.word.length() - tok.postpunctuation.length()));
                f.put("line_number", Integer.valueOf(tok.line));
            }
        }
        return utt;
    }

    private Utterance synthesizeUtterance(List<Token> tokens) {
        Utterance utt = makeUtterance(tokens);
        for (Processor p : processors) {
            p.process(utt);
        }
        return utt;
    }

    private static boolean hasAlnum(String text) {
        for (int i = 0; i < text.length(); i++) {
            if (Character.isLetterOrDigit(text.charAt(i))) {
                return true;
            }
        }
        return false;
    }

    /** Synthesises text, handing each sentence's PCM to the sink in order. */
    void speak(String originalText, Engine.Sink sink) {
        TextClean.Cleaned cleaned = TextClean.clean(originalText);
        String text = cleaned.text;
        if (!hasAlnum(text)) {
            return;
        }
        for (List<Token> tokens : Tokenizer.splitUtterances(text)) {
            if (tokens.isEmpty()) {
                continue;
            }
            Utterance utt;
            try {
                utt = synthesizeUtterance(tokens);
            } catch (Throwable e) {
                for (Token tok : tokens) {
                    List<Token> one = new ArrayList<Token>(1);
                    one.add(tok);
                    try {
                        if (!emit(synthesizeUtterance(one), cleaned, sink)) {
                            return;
                        }
                    } catch (Throwable ignored) {
                        // skip the piece that cannot be spoken
                    }
                }
                continue;
            }
            if (!emit(utt, cleaned, sink)) {
                return;
            }
        }
    }

    private boolean emit(Utterance utt, TextClean.Cleaned cleaned, Engine.Sink sink) {
        short[] pcm = (short[]) utt.features.get("pcm");
        if (pcm == null || pcm.length == 0) {
            return true;
        }
        int[] starts = new int[64];
        int[] ends = new int[64];
        int[] frames = new int[64];
        int count = 0;
        int prevChar = 0;
        int prevFrame = 0;
        Relation wordRel = utt.getRelation(Relation.WORD);
        Item w = wordRel == null ? null : wordRel.head;
        Item firstTok = w == null ? null : w.getItemAs(Relation.TOKEN);
        if (firstTok != null) {
            Object fs = firstTok.features().get("file_start");
            if (fs instanceof Number) {
                prevChar = ((Number) fs).intValue();
            }
        }
        while (w != null) {
            int endChar = prevChar;
            int endFrame = prevFrame;
            Item tok = w.getItemAs(Relation.TOKEN);
            if (tok != null) {
                Object fp = tok.features().get("file_pos");
                if (fp instanceof Number) {
                    endChar = ((Number) fp).intValue();
                }
            }
            Item ss = w.getItemAs(Relation.SYLLABLE_STRUCTURE);
            Item lastSyl = ss == null ? null : ss.getLastDaughter();
            Item lastSeg = lastSyl == null ? null : lastSyl.getLastDaughter();
            if (lastSeg != null) {
                double t = Cart.toDouble(lastSeg.features().get("end"));
                int e = (int) (t * sampleRate);
                endFrame = e > pcm.length ? pcm.length : e;
            }
            if (endChar > prevChar || endFrame > prevFrame) {
                if (count == starts.length) {
                    starts = java.util.Arrays.copyOf(starts, count * 2);
                    ends = java.util.Arrays.copyOf(ends, count * 2);
                    frames = java.util.Arrays.copyOf(frames, count * 2);
                }
                starts[count] = prevChar;
                ends[count] = endChar;
                frames[count] = prevFrame;
                count++;
            }
            if (endChar > prevChar) {
                prevChar = endChar;
            }
            if (endFrame > prevFrame) {
                prevFrame = endFrame;
            }
            w = w.next;
        }
        int len = cleaned.text.length();
        int[] origStart = new int[count];
        int[] origEnd = new int[count];
        for (int i = 0; i < count; i++) {
            int s = starts[i] < 0 ? 0 : (starts[i] > len ? len : starts[i]);
            int e = ends[i] < 0 ? 0 : (ends[i] > len ? len : ends[i]);
            origStart[i] = cleaned.map[s];
            origEnd[i] = e > s ? cleaned.map[e - 1] + 1 : cleaned.map[e];
            if (origEnd[i] < origStart[i]) {
                origEnd[i] = origStart[i];
            }
        }
        return sink.onPcm(pcm, origStart, origEnd, frames, count);
    }
}
