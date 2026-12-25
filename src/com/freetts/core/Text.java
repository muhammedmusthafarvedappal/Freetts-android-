package com.freetts.core;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;

/** Text normalisation and the tokenizer (port of en.TokenizerImpl and Voice.FreeTTSSpeakableTokenizer). */
final class TextClean {

    private static final String PUNCT_KEYS =
            "\u2018\u2019\u201a\u201b\u201c\u201d\u201e\u2013\u2014\u2212\u2026\u00a0\u2022\u00b7\u00ab\u00bb";
    private static final String[] PUNCT_VALS = {
        "'", "'", ",", "'", "\"", "\"", "\"", "-", "-", "-", "...", " ", " ", " ", "\"", "\""
    };

    static final class Cleaned {
        final String text;
        /** map[i] is the index in the original text that produced cleaned char i; map[len] = original length. */
        final int[] map;

        Cleaned(String text, int[] map) {
            this.text = text;
            this.map = map;
        }
    }

    private TextClean() {
    }

    static Cleaned clean(String in) {
        StringBuilder out = new StringBuilder(in.length() + 8);
        int n = in.length();
        int[] tmp = new int[n + 8];
        int m = 0;
        int i = 0;
        while (i < n) {
            int cp = in.codePointAt(i);
            int clen = Character.charCount(cp);
            int hit = PUNCT_KEYS.indexOf(cp);
            if (hit >= 0) {
                String rep = PUNCT_VALS[hit];
                if (m + rep.length() > tmp.length) {
                    tmp = java.util.Arrays.copyOf(tmp, Math.max(m + rep.length(), tmp.length * 2));
                }
                for (int k = 0; k < rep.length(); k++) {
                    tmp[m++] = i;
                }
                out.append(rep);
            } else if (cp < 128) {
                char ch = (char) cp;
                if (m == tmp.length) {
                    tmp = java.util.Arrays.copyOf(tmp, tmp.length * 2);
                }
                tmp[m++] = i;
                if (ch >= ' ' || ch == '\n' || ch == '\t' || ch == '\r') {
                    out.append(ch);
                } else {
                    out.append(' ');
                }
            } else {
                String s = new String(Character.toChars(cp));
                String base = Normalizer.normalize(s, Normalizer.Form.NFKD);
                StringBuilder keep = new StringBuilder();
                for (int k = 0; k < base.length(); k++) {
                    char bc = base.charAt(k);
                    if (bc < 128 && !isCombining(bc)) {
                        keep.append(bc);
                    }
                }
                String rep = keep.length() == 0 ? " " : keep.toString();
                if (m + rep.length() > tmp.length) {
                    tmp = java.util.Arrays.copyOf(tmp, Math.max(m + rep.length(), tmp.length * 2));
                }
                for (int k = 0; k < rep.length(); k++) {
                    tmp[m++] = i;
                }
                out.append(rep);
            }
            i += clen;
        }
        int[] map = new int[m + 1];
        System.arraycopy(tmp, 0, map, 0, m);
        map[m] = n;
        return new Cleaned(out.toString(), map);
    }

    private static boolean isCombining(char c) {
        int type = Character.getType(c);
        return type == Character.NON_SPACING_MARK || type == Character.ENCLOSING_MARK
                || type == Character.COMBINING_SPACING_MARK;
    }
}

final class Token {
    String word = "";
    String whitespace = "";
    String prepunctuation = "";
    String postpunctuation = "";
    int position;
    int line;
}

final class Tokenizer {
    private static final String WHITESPACE = " \t\n\r";
    private static final String SINGLE_CHAR = "(){}[]";
    private static final String PREPUNCT = "\"'`({[";
    private static final String POSTPUNCT = "\"'`.,:;!?(){}[]";

    private final String text;
    private int pos;
    private final int n;
    private int line;
    private Token token;
    private Token lastToken;

    Tokenizer(String text) {
        this.text = text;
        this.n = text.length();
    }

    boolean hasMoreTokens() {
        return pos < n;
    }

    private String ofClass(String cls) {
        int s = pos;
        int i = s;
        while (i < n && cls.indexOf(text.charAt(i)) >= 0 && SINGLE_CHAR.indexOf(text.charAt(i)) < 0) {
            i++;
        }
        for (int k = s; k < i; k++) {
            if (text.charAt(k) == '\n') {
                line++;
            }
        }
        pos = i;
        return text.substring(s, i);
    }

    private String notOfClass(String cls) {
        int s = pos;
        int i = s;
        while (i < n && cls.indexOf(text.charAt(i)) < 0 && SINGLE_CHAR.indexOf(text.charAt(i)) < 0) {
            i++;
        }
        pos = i;
        return text.substring(s, i);
    }

    Token getNextToken() {
        lastToken = token;
        Token tok = new Token();
        token = tok;
        tok.whitespace = ofClass(WHITESPACE);
        tok.prepunctuation = ofClass(PREPUNCT);
        if (pos < n && SINGLE_CHAR.indexOf(text.charAt(pos)) >= 0) {
            tok.word = String.valueOf(text.charAt(pos));
            pos++;
        } else {
            tok.word = notOfClass(WHITESPACE);
        }
        tok.position = pos;
        tok.line = line;
        String word = tok.word;
        int length = word.length();
        int position = length - 1;
        while (position > 0 && POSTPUNCT.indexOf(word.charAt(position)) >= 0) {
            position--;
        }
        if (length - 1 != position) {
            tok.postpunctuation = word.substring(position + 1);
            tok.word = word.substring(0, position + 1);
        } else {
            tok.postpunctuation = "";
        }
        return tok;
    }

    boolean isBreak() {
        Token tok = token;
        Token last = lastToken;
        if (last == null || tok == null) {
            return false;
        }
        String ws = tok.whitespace;
        String lpp = last.postpunctuation;
        if (ws.indexOf('\n') != ws.lastIndexOf('\n')) {
            return true;
        }
        if (lpp.indexOf(':') >= 0 || lpp.indexOf('?') >= 0 || lpp.indexOf('!') >= 0) {
            return true;
        }
        boolean firstUpper = tok.word.length() > 0 && Character.isUpperCase(tok.word.charAt(0));
        if (lpp.indexOf('.') >= 0 && ws.length() > 1 && firstUpper) {
            return true;
        }
        String lw = last.word;
        boolean lastUpper = lw.length() > 0 && Character.isUpperCase(lw.charAt(lw.length() - 1));
        boolean shortUpper = lw.length() < 4 && lw.length() > 0 && Character.isUpperCase(lw.charAt(0));
        if (lpp.indexOf('.') >= 0 && firstUpper && !(lastUpper || shortUpper)) {
            return true;
        }
        return false;
    }

    static List<List<Token>> splitUtterances(String text) {
        List<List<Token>> out = new ArrayList<List<Token>>();
        Tokenizer tk = new Tokenizer(text);
        Token saved = null;
        while (saved != null || tk.hasMoreTokens()) {
            List<Token> tokens = new ArrayList<Token>();
            if (saved != null) {
                tokens.add(saved);
                saved = null;
            }
            while (tk.hasMoreTokens()) {
                Token tok = tk.getNextToken();
                if (tok.word.length() == 0 || tokens.size() > 500 || tk.isBreak()) {
                    saved = tok;
                    break;
                }
                tokens.add(tok);
            }
            out.add(tokens);
        }
        return out;
    }
}
