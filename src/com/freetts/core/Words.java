package com.freetts.core;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/** Number expansion (port of en.us.NumberExpander). */
final class Numbers {
    static final String[] DIGIT2NUM = {"zero", "one", "two", "three", "four", "five", "six", "seven",
            "eight", "nine"};
    static final String[] DIGIT2TEEN = {"ten", "eleven", "twelve", "thirteen", "fourteen", "fifteen",
            "sixteen", "seventeen", "eighteen", "nineteen"};
    static final String[] DIGIT2ENTY = {"zero", "ten", "twenty", "thirty", "forty", "fifty", "sixty",
            "seventy", "eighty", "ninety"};
    static final String[] ORD2NUM = {"zeroth", "first", "second", "third", "fourth", "fifth", "sixth",
            "seventh", "eighth", "ninth"};
    static final String[] ORD2TEEN = {"tenth", "eleventh", "twelfth", "thirteenth", "fourteenth",
            "fifteenth", "sixteenth", "seventeenth", "eighteenth", "nineteenth"};
    static final String[] ORD2ENTY = {"zeroth", "tenth", "twentieth", "thirtieth", "fortieth",
            "fiftieth", "sixtieth", "seventieth", "eightieth", "ninetieth"};

    private Numbers() {
    }

    static boolean isDigit(char c) {
        return c >= '0' && c <= '9';
    }

    static void expandNumber(String s, WordRelation wr) {
        int n = s.length();
        if (n == 0) {
            return;
        }
        if (n == 1) {
            expandDigits(s, wr);
        } else if (n == 2) {
            expand2(s, wr);
        } else if (n == 3) {
            expand3(s, wr);
        } else if (n < 7) {
            expandLarge(s, "thousand", 3, wr);
        } else if (n < 10) {
            expandLarge(s, "million", 6, wr);
        } else if (n < 13) {
            expandLarge(s, "billion", 9, wr);
        } else {
            expandDigits(s, wr);
        }
    }

    private static void expand2(String s, WordRelation wr) {
        if (s.charAt(0) == '0') {
            if (s.charAt(1) != '0') {
                wr.addWord(DIGIT2NUM[s.charAt(1) - '0']);
            }
        } else if (s.charAt(1) == '0') {
            wr.addWord(DIGIT2ENTY[s.charAt(0) - '0']);
        } else if (s.charAt(0) == '1') {
            wr.addWord(DIGIT2TEEN[s.charAt(1) - '0']);
        } else {
            wr.addWord(DIGIT2ENTY[s.charAt(0) - '0']);
            expandDigits(s.substring(1), wr);
        }
    }

    private static void expand3(String s, WordRelation wr) {
        if (s.charAt(0) == '0') {
            expandNumber(s.substring(1), wr);
        } else {
            wr.addWord(DIGIT2NUM[s.charAt(0) - '0']);
            wr.addWord("hundred");
            expandNumber(s.substring(1), wr);
        }
    }

    private static void expandLarge(String s, String order, int zeros, WordRelation wr) {
        int i = s.length() - zeros;
        String part = s.substring(0, i);
        Item oldTail = wr.tail();
        expandNumber(part, wr);
        if (wr.tail() == oldTail) {
            expandNumber(s.substring(i), wr);
        } else {
            wr.addWord(order);
            expandNumber(s.substring(i), wr);
        }
    }

    static void expandDigits(String s, WordRelation wr) {
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (isDigit(ch)) {
                wr.addWord(DIGIT2NUM[ch - '0']);
            } else {
                wr.addWord("umpty");
            }
        }
    }

    private static String find(String s, String[] match, String[] ret) {
        for (int i = 0; i < match.length; i++) {
            if (s.equals(match[i])) {
                return i < ret.length ? ret[i] : null;
            }
        }
        return null;
    }

    static void expandOrdinal(String raw, WordRelation wr) {
        String s = raw.replace(",", "");
        expandNumber(s, wr);
        Item last = wr.tail();
        if (last != null) {
            String ln = String.valueOf(last.features().get("name"));
            String o = find(ln, DIGIT2NUM, ORD2NUM);
            if (o == null) {
                o = find(ln, DIGIT2TEEN, ORD2TEEN);
            }
            if (o == null) {
                o = find(ln, DIGIT2ENTY, ORD2ENTY);
            }
            if (ln.equals("hundred")) {
                o = "hundredth";
            } else if (ln.equals("thousand")) {
                o = "thousandth";
            } else if (ln.equals("billion")) {
                o = "billionth";
            }
            if (o != null) {
                wr.setLastWord(o);
            }
        }
    }

    static void expandId(String s, WordRelation wr) {
        int n = s.length();
        if (n == 0) {
            return;
        }
        if (n == 4 && s.charAt(2) == '0' && s.charAt(3) == '0') {
            if (s.charAt(1) == '0') {
                expandNumber(s, wr);
            } else {
                expandNumber(s.substring(0, 2), wr);
                wr.addWord("hundred");
            }
        } else if (n == 2 && s.charAt(0) == '0') {
            wr.addWord("oh");
            expandDigits(s.substring(1, 2), wr);
        } else if ((n == 4 && s.charAt(1) == '0') || n < 3) {
            expandNumber(s, wr);
        } else if (n % 2 == 1) {
            wr.addWord(DIGIT2NUM[s.charAt(0) - '0']);
            expandId(s.substring(1), wr);
        } else {
            expandNumber(s.substring(0, 2), wr);
            expandId(s.substring(2), wr);
        }
    }

    static void expandReal(String s, WordRelation wr) {
        if (s.length() == 0) {
            throw new IllegalArgumentException("expandReal: empty");
        }
        if (s.charAt(0) == '-') {
            wr.addWord("minus");
            expandReal(s.substring(1), wr);
            return;
        }
        if (s.charAt(0) == '+') {
            wr.addWord("plus");
            expandReal(s.substring(1), wr);
            return;
        }
        int pos = s.indexOf('e');
        if (pos == -1) {
            pos = s.indexOf('E');
        }
        if (pos != -1) {
            expandReal(s.substring(0, pos), wr);
            wr.addWord("e");
            expandReal(s.substring(pos + 1), wr);
            return;
        }
        pos = s.indexOf('.');
        if (pos != -1) {
            String before = s.substring(0, pos);
            if (before.length() > 0) {
                expandReal(before, wr);
            }
            wr.addWord("point");
            String after = s.substring(pos + 1);
            if (after.length() > 0) {
                expandDigits(after, wr);
            }
            return;
        }
        expandNumber(s, wr);
    }

    static void expandLetters(String letters, WordRelation wr) {
        letters = letters.toLowerCase(java.util.Locale.ROOT);
        for (int i = 0; i < letters.length(); i++) {
            char c = letters.charAt(i);
            if (isDigit(c)) {
                wr.addWord(DIGIT2NUM[c - '0']);
            } else if (letters.equals("a")) {
                wr.addWord("_a");
            } else {
                wr.addWord(String.valueOf(c));
            }
        }
    }

    static int expandRoman(String roman) {
        int value = 0;
        int p = 0;
        int n = roman.length();
        while (p < n) {
            char c = roman.charAt(p);
            if (c == 'X') {
                value += 10;
            } else if (c == 'V') {
                value += 5;
            } else if (c == 'I') {
                if (p + 1 < n) {
                    char p1 = roman.charAt(p + 1);
                    if (p1 == 'V') {
                        value += 4;
                        p += 1;
                    } else if (p1 == 'X') {
                        value += 9;
                        p += 1;
                    } else {
                        value += 1;
                    }
                } else {
                    value += 1;
                }
            }
            p += 1;
        }
        return value;
    }
}

/** Port of en.us.PronounceableFSM. */
final class PronounceableFSM {
    private final boolean scanFromFront;
    private int vocab;
    private int[] transitions = new int[0];

    PronounceableFSM(String text, boolean scanFromFront) {
        this.scanFromFront = scanFromFront;
        for (String line : text.split("\n", -1)) {
            if (line.startsWith("***")) {
                continue;
            }
            if (line.startsWith("VOCAB_SIZE")) {
                String[] t = Cart.split(line);
                vocab = Integer.parseInt(t[t.length - 1]);
            } else if (line.startsWith("TRANSITIONS")) {
                String[] t = Cart.split(line);
                transitions = new int[t.length - 1];
                for (int i = 1; i < t.length; i++) {
                    transitions[i - 1] = Integer.parseInt(t[i]);
                }
            }
        }
    }

    private int transition(int state, int symbol) {
        for (int i = state; i < transitions.length; i++) {
            if (transitions[i] % vocab == symbol) {
                return transitions[i] / vocab;
            }
        }
        return -1;
    }

    boolean accept(String s) {
        int state = transition(0, '#');
        int leftEnd = s.length() - 1;
        int i = scanFromFront ? 0 : leftEnd;
        while (i >= 0 && i <= leftEnd) {
            char c = s.charAt(i);
            int symbol;
            if (c == 'n' || c == 'm') {
                symbol = 'N';
            } else if ("aeiouy".indexOf(c) >= 0) {
                symbol = 'V';
            } else {
                symbol = c;
            }
            state = transition(state, symbol);
            if (state == -1) {
                return false;
            }
            if (symbol == 'V') {
                return true;
            }
            i += scanFromFront ? 1 : -1;
        }
        return false;
    }
}

/** Port of en.us.USStates. Each entry: abbreviation, ambiguity marker, then the words to say. */
final class USStates {
    private static final String[] RAW = {
        "AL|ambiguous|alabama", "Al|ambiguous|alabama", "Ala||alabama",
        "AK||alaska", "Ak||alaska", "AZ||arizona", "Az||arizona",
        "CA||california", "Ca||california", "Cal|ambiguous|california", "Calif||california",
        "CO|ambiguous|colorado", "Co|ambiguous|colorado", "Colo||colorado",
        "DC||d c", "DE||delaware", "De|ambiguous|delaware", "Del|ambiguous|delaware",
        "FL||florida", "Fl|ambiguous|florida", "Fla||florida",
        "GA||georgia", "Ga||georgia", "HI|ambiguous|hawaii", "Hi|ambiguous|hawaii",
        "IA||iowa", "Ia|ambiguous|iowa", "IN|ambiguous|indiana", "In|ambiguous|indiana",
        "Ind|ambiguous|indiana", "ID|ambiguous|idaho", "IL|ambiguous|illinois",
        "Il|ambiguous|illinois", "ILL|ambiguous|illinois",
        "KS||kansas", "Ks||kansas", "Kans||kansas",
        "KY|ambiguous|kentucky", "Ky|ambiguous|kentucky",
        "LA|ambiguous|louisiana", "La|ambiguous|louisiana", "Lou|ambiguous|louisiana",
        "Lous|ambiguous|louisiana",
        "MA|ambiguous|massachusetts", "Mass|ambiguous|massachusetts", "Ma|ambiguous|massachusetts",
        "MD|ambiguous|maryland", "Md|ambiguous|maryland",
        "ME|ambiguous|maine", "Me|ambiguous|maine",
        "MI||michigan", "Mi|ambiguous|michigan", "Mich|ambiguous|michigan",
        "MN|ambiguous|minnestota", "Minn|ambiguous|minnestota",
        "MS|ambiguous|mississippi", "Miss|ambiguous|mississippi",
        "MT|ambiguous|montanna", "Mt|ambiguous|montanna",
        "MO|ambiguous|missouri", "Mo|ambiguous|missouri",
        "NC|ambiguous|north carolina", "ND|ambiguous|north dakota",
        "NE|ambiguous|nebraska", "Ne|ambiguous|nebraska", "Neb|ambiguous|nebraska",
        "NH|ambiguous|new hampshire",
        "NV||nevada", "Nev||nevada", "NY||new york",
        "OH|ambiguous|ohio", "OK|ambiguous|oklahoma", "Okla||oklahoma",
        "OR|ambiguous|oregon", "Or|ambiguous|oregon", "Ore|ambiguous|oregon",
        "PA|ambiguous|pennsylvania", "Pa|ambiguous|pennsylvania", "Penn|ambiguous|pennsylvania",
        "RI|ambiguous|rhode island", "SC|ambiguous|south carlolina", "SD|ambiguous|south dakota",
        "TN|ambiguous|tennesee", "Tn|ambiguous|tennesee", "Tenn|ambiguous|tennesee",
        "TX|ambiguous|texas", "Tx|ambiguous|texas", "Tex|ambiguous|texas",
        "UT|ambiguous|utah", "VA|ambiguous|virginia",
        "WA|ambiguous|washington", "Wa|ambiguous|washington", "Wash|ambiguous|washington",
        "WI|ambiguous|wisconsin", "Wi|ambiguous|wisconsin",
        "WV|ambiguous|west virginia", "WY|ambiguous|wyoming", "Wy|ambiguous|wyoming",
        "Wyo||wyoming", "PR|ambiguous|puerto rico"
    };

    static final Map<String, String[]> MAP = new HashMap<String, String[]>();

    static {
        for (String raw : RAW) {
            String[] parts = raw.split("\\|", -1);
            String[] value = new String[parts.length - 1];
            value[0] = parts[0];
            value[1] = parts[1];
            String[] words = parts[2].length() == 0 ? new String[0] : parts[2].split(" ");
            String[] full = new String[2 + words.length];
            full[0] = value[0];
            full[1] = value[1];
            System.arraycopy(words, 0, full, 2, words.length);
            MAP.put(parts[0], full);
        }
    }

    private USStates() {
    }
}

/** The Word relation builder (en.us.TokenToWords.WordRelation). */
final class WordRelation {
    final Relation relation;
    final TokenToWords ttw;

    WordRelation(Relation relation, TokenToWords ttw) {
        this.relation = relation;
        this.ttw = ttw;
    }

    void addBreak() {
        Item w = relation.tail;
        if (w != null) {
            w.set("break", "1");
        }
    }

    void addWord(String word) {
        Item tokenItem = ttw.tokenItem;
        Item wordItem = tokenItem.createDaughter();
        wordItem.set("name", word);
        relation.appendItem(wordItem);
    }

    void setLastWord(String word) {
        relation.tail.set("name", word);
    }

    Item tail() {
        return relation.tail;
    }
}

/** Port of en.us.TokenToWords. */
final class TokenToWords implements Processor {
    private static final Pattern ALPHABET = Pattern.compile("[A-Za-z]+");
    private static final Pattern COMMAINT =
            Pattern.compile("[0-9][0-9]?[0-9]?,([0-9][0-9][0-9],)*[0-9][0-9][0-9](\\.[0-9]+)?");
    private static final Pattern DIGITS2DASH = Pattern.compile("[0-9]+(-[0-9]+)(-[0-9]+)+");
    private static final Pattern DIGITS = Pattern.compile("[0-9][0-9]*");
    private static final Pattern DIGITSSLASH = Pattern.compile("[0-9]+/[0-9]+");
    private static final Pattern DOTTED = Pattern.compile("([A-Za-z]\\.)*[A-Za-z]");
    private static final Pattern DOUBLE =
            Pattern.compile("-?(([0-9]+\\.[0-9]*)|([0-9]+)|(\\.[0-9]+))([eE][-+]?[0-9]+)?");
    private static final Pattern DRST = Pattern.compile("([dD][Rr]|[Ss][Tt])");
    private static final Pattern FOURD = Pattern.compile("[0-9][0-9][0-9][0-9]");
    private static final Pattern ILLION = Pattern.compile(".*illion");
    private static final Pattern NUMTIME = Pattern.compile("((0[0-2])|(1[0-9])):([0-5][0-9])");
    private static final Pattern NUMESS = Pattern.compile("[0-9]+s");
    private static final Pattern ORDINAL =
            Pattern.compile("[0-9][0-9,]*(th|TH|st|ST|nd|ND|rd|RD)");
    private static final Pattern ROMAN = Pattern.compile("(II?I?|IV|VI?I?I?|IX|X[VIX]*)");
    private static final Pattern SEVEN = Pattern.compile("[0-9][0-9][0-9]-[0-9][0-9][0-9][0-9]");
    private static final Pattern THREED = Pattern.compile("[0-9][0-9][0-9]");
    private static final Pattern USMONEY = Pattern.compile("\\$[0-9,]+(\\.[0-9]+)?");

    private static final String[] KING_NAMES = ("louis henry charles philip george edward pius william "
            + "richard ptolemy john paul peter nicholas frederick james alfonso ivan napoleon leo gregory "
            + "catherine alexandria pierre elizabeth mary").split(" ");
    private static final String[] KING_TITLES = ("king queen pope duke tsar emperor shah caesar duchess "
            + "tsarina empress baron baroness sultan count countess").split(" ");
    private static final String[] SECTION_TYPES = ("section chapter part phrase verse scene act book "
            + "volume chap war apollo trek fortran").split(" ");
    private static final String[] POSTROPHES = {"'s", "'ll", "'ve", "'d"};

    private final Cart cart;
    private final PronounceableFSM prefix;
    private final PronounceableFSM suffix;
    Item tokenItem;
    private WordRelation wr;

    TokenToWords(Cart numbersCart, PronounceableFSM prefix, PronounceableFSM suffix) {
        this.cart = numbersCart;
        this.prefix = prefix;
        this.suffix = suffix;
    }

    private static boolean m(Pattern p, String s) {
        return p.matcher(s).matches();
    }

    private static boolean upper(char c) {
        return c >= 'A' && c <= 'Z';
    }

    private static boolean lower(char c) {
        return c >= 'a' && c <= 'z';
    }

    private static char first(String s) {
        return s.length() == 0 ? '\0' : s.charAt(0);
    }

    private static boolean in(String[] set, String v) {
        for (String s : set) {
            if (s.equals(v)) {
                return true;
            }
        }
        return false;
    }

    public void process(Utterance utt) {
        Relation tokenRel = utt.getRelation(Relation.TOKEN);
        if (tokenRel == null) {
            throw new IllegalStateException("TokenToWords: Token relation does not exist");
        }
        wr = new WordRelation(utt.createRelation(Relation.WORD), this);
        Item item = tokenRel.head;
        while (item != null) {
            tokenItem = item;
            tokenToWords(String.valueOf(item.features().get("name")));
            item = item.next;
        }
    }

    private String ff(String path) {
        return String.valueOf(tokenItem.findFeature(path));
    }

    private boolean isPronounceable(String word) {
        String w = word.toLowerCase(java.util.Locale.ROOT);
        return prefix.accept(w) && suffix.accept(w);
    }

    private boolean matchesPartPhone(String tv) {
        String nName = ff("n.name");
        String nnName = ff("n.n.name");
        String pName = ff("p.name");
        String ppName = ff("p.p.name");
        boolean threeP = m(THREED, pName);
        return ((m(THREED, tv)
                && ((!m(DIGITS, pName) && m(THREED, nName) && m(FOURD, nnName))
                || m(SEVEN, nName)
                || (!m(DIGITS, ppName) && threeP && m(FOURD, nName))))
                || (m(FOURD, tv) && (!m(DIGITS, nName) && threeP && m(THREED, ppName))));
    }

    private void tokenToWords(String tv) {
        Map<String, Object> tf = tokenItem.features();
        String itemName = String.valueOf(tf.get("name"));
        int n = tv.length();
        if (tf.containsKey("phones")) {
            wr.addWord(tv);
        } else if ((tv.equals("a") || tv.equals("A"))
                && (tokenItem.next == null || !tv.equals(itemName) || !ff("punc").equals(""))) {
            wr.addWord("_a");
        } else if (m(ALPHABET, tv)) {
            if (m(ROMAN, tv)) {
                romanToWords(tv);
            } else if (m(ILLION, tv) && m(USMONEY, ff("p.name"))) {
                wr.addWord(tv);
                wr.addWord("dollars");
            } else if (m(DRST, tv)) {
                drstToWords(tv);
            } else if (tv.equals("Mr")) {
                tf.put("punc", "");
                wr.addWord("mister");
            } else if (tv.equals("Mrs")) {
                tf.put("punc", "");
                wr.addWord("missus");
            } else if (n == 1 && upper(tv.charAt(0)) && ff("n.whitespace").equals(" ")
                    && upper(first(ff("n.name")))) {
                tf.put("punc", "");
                String a = tv.toLowerCase(java.util.Locale.ROOT);
                wr.addWord(a.equals("a") ? "_a" : a);
            } else if (isStateName(tv)) {
                // the state name itself added the words
            } else if (n > 1 && !isPronounceable(tv)) {
                Numbers.expandLetters(tv, wr);
            } else {
                wr.addWord(tv.toLowerCase(java.util.Locale.ROOT));
            }
        } else if (m(DOTTED, tv)) {
            Numbers.expandLetters(tv.replace(".", ""), wr);
        } else if (m(COMMAINT, tv)) {
            Numbers.expandReal(tv.replace(",", ""), wr);
        } else if (m(SEVEN, tv)) {
            int i = tv.indexOf('-');
            Numbers.expandDigits(tv.substring(0, i), wr);
            wr.addBreak();
            Numbers.expandDigits(tv.substring(i + 1), wr);
        } else if (matchesPartPhone(tv)) {
            if (ff("punc").equals("")) {
                tokenItem.set("punc", ",");
            }
            Numbers.expandDigits(tv, wr);
            wr.addBreak();
        } else if (m(NUMTIME, tv)) {
            int i = tv.indexOf(':');
            Numbers.expandNumber(tv.substring(0, i), wr);
            if (!tv.substring(i + 1).equals("00")) {
                Numbers.expandId(tv.substring(i + 1), wr);
            }
        } else if (m(DIGITS2DASH, tv)) {
            digitsDash(tv);
        } else if (m(DIGITS, tv)) {
            digitsToWords(tv);
        } else if (n == 1 && upper(tv.charAt(0)) && ff("n.whitespace").equals(" ")
                && upper(first(ff("n.name")))) {
            tf.put("punc", "");
            String a = tv.toLowerCase(java.util.Locale.ROOT);
            wr.addWord(a.equals("a") ? "_a" : a);
        } else if (m(DOUBLE, tv)) {
            Numbers.expandReal(tv, wr);
        } else if (m(ORDINAL, tv)) {
            Numbers.expandOrdinal(tv.substring(0, n - 2), wr);
        } else if (m(USMONEY, tv)) {
            usMoney(tv);
        } else if (n > 0 && tv.charAt(n - 1) == '%') {
            tokenToWords(tv.substring(0, n - 1));
            wr.addWord("per");
            wr.addWord("cent");
        } else if (m(NUMESS, tv)) {
            tokenToWords(tv.substring(0, n - 1));
            wr.addWord("'s");
        } else if (tv.indexOf('\'') >= 0) {
            apostrophe(tv);
        } else if (m(DIGITSSLASH, tv) && tv.equals(itemName)) {
            digitsSlash(tv);
        } else if (tv.indexOf('-') >= 0) {
            dash(tv);
        } else if (n > 1 && !m(ALPHABET, tv)) {
            notJustAlphas(tv);
        } else {
            wr.addWord(tv.toLowerCase(java.util.Locale.ROOT));
        }
    }

    private void digitsDash(String tv) {
        int a = 0;
        int n = tv.length();
        for (int p = 0; p <= n; p++) {
            if (p == n || tv.charAt(p) == '-') {
                Numbers.expandDigits(tv.substring(a, p), wr);
                wr.addBreak();
                a = p + 1;
            }
        }
    }

    private void digitsToWords(String tv) {
        Map<String, Object> fs = tokenItem.features();
        Object nsw = fs.get("nsw");
        if ("nide".equals(nsw)) {
            Numbers.expandId(tv, wr);
            return;
        }
        String rname = String.valueOf(fs.get("name"));
        String dtype;
        if (tv.equals(rname)) {
            dtype = cart.interpretString(tokenItem);
        } else {
            fs.put("name", tv);
            dtype = cart.interpretString(tokenItem);
            fs.put("name", rname);
        }
        if (dtype.equals("ordinal")) {
            Numbers.expandOrdinal(tv, wr);
        } else if (dtype.equals("digits")) {
            Numbers.expandDigits(tv, wr);
        } else if (dtype.equals("year")) {
            Numbers.expandId(tv, wr);
        } else {
            Numbers.expandNumber(tv, wr);
        }
    }

    private void romanToWords(String roman) {
        if (ff("p.punc").equals("")) {
            String n = String.valueOf(Numbers.expandRoman(roman));
            if (kingLike()) {
                wr.addWord("the");
                Numbers.expandOrdinal(n, wr);
            } else if (sectionLike()) {
                Numbers.expandNumber(n, wr);
            } else {
                Numbers.expandLetters(roman, wr);
            }
        } else {
            Numbers.expandLetters(roman, wr);
        }
    }

    private boolean kingLike() {
        if (in(KING_NAMES, ff("p.name").toLowerCase(java.util.Locale.ROOT))) {
            return true;
        }
        return in(KING_TITLES, ff("p.p.name").toLowerCase(java.util.Locale.ROOT));
    }

    private boolean sectionLike() {
        return in(SECTION_TYPES, ff("p.name").toLowerCase(java.util.Locale.ROOT));
    }

    private void drstToWords(String s) {
        String street;
        String saint;
        if (s.charAt(0) == 's' || s.charAt(0) == 'S') {
            street = "street";
            saint = "saint";
        } else {
            street = "drive";
            saint = "doctor";
        }
        Map<String, Object> fs = tokenItem.features();
        Object punctuation = fs.get("punc");
        String featPunc = ff("punc");
        if (tokenItem.next == null || (punctuation != null && String.valueOf(punctuation).contains(","))) {
            wr.addWord(street);
        } else if (featPunc.equals(",")) {
            wr.addWord(saint);
        } else {
            char p0 = first(ff("p.name"));
            char n0 = first(ff("n.name"));
            if (upper(p0) && lower(n0)) {
                wr.addWord(street);
            } else if (Numbers.isDigit(p0) && lower(n0)) {
                wr.addWord(street);
            } else if (lower(p0) && upper(n0)) {
                wr.addWord(saint);
            } else if (ff("n.whitespace").equals(" ")) {
                wr.addWord(saint);
            } else {
                wr.addWord(street);
            }
        }
        if (punctuation != null && String.valueOf(punctuation).equals(".")) {
            fs.put("punc", "");
        }
    }

    private void usMoney(String tv) {
        int dot = tv.indexOf('.');
        if (m(ILLION, ff("n.name"))) {
            Numbers.expandReal(tv.substring(1), wr);
        } else if (dot == -1) {
            String a = tv.substring(1);
            tokenToWords(a);
            wr.addWord(a.equals("1") ? "dollar" : "dollars");
        } else if (dot == tv.length() - 1 || (tv.length() - dot) > 3) {
            Numbers.expandReal(tv.substring(1), wr);
            wr.addWord("dollars");
        } else {
            String a = tv.substring(1, dot).replace(",", "");
            String b = tv.substring(dot + 1);
            Numbers.expandNumber(a, wr);
            wr.addWord(a.equals("1") ? "dollar" : "dollars");
            if (!b.equals("00")) {
                Numbers.expandNumber(b, wr);
                wr.addWord(b.equals("01") ? "cent" : "cents");
            }
        }
    }

    private void apostrophe(String tv) {
        int i = tv.indexOf('\'');
        String b = tv.substring(i).toLowerCase(java.util.Locale.ROOT);
        if (in(POSTROPHES, b)) {
            tokenToWords(tv.substring(0, i));
            wr.addWord(b);
        } else if (b.equals("'tve")) {
            tokenToWords(tv.substring(0, i - 2));
            wr.addWord("'ve");
        } else {
            tokenToWords(tv.substring(0, i) + tv.substring(i + 1));
        }
    }

    private void digitsSlash(String tv) {
        int i = tv.indexOf('/');
        String a = tv.substring(0, i);
        String b = tv.substring(i + 1);
        if (m(DIGITS, ff("p.name")) && tokenItem.prev != null) {
            wr.addWord("and");
        }
        if (a.equals("1") && b.equals("2")) {
            wr.addWord("a");
            wr.addWord("half");
        } else if (Integer.parseInt(a) < Integer.parseInt(b)) {
            Numbers.expandNumber(a, wr);
            Numbers.expandOrdinal(b, wr);
            if (Integer.parseInt(a) > 1) {
                wr.addWord("'s");
            }
        } else {
            Numbers.expandNumber(a, wr);
            wr.addWord("slash");
            Numbers.expandNumber(b, wr);
        }
    }

    private void dash(String tv) {
        int i = tv.indexOf('-');
        String a = tv.substring(0, i);
        String b = tv.substring(i + 1);
        if (m(DIGITS, a) && m(DIGITS, b)) {
            tokenItem.set("name", a);
            tokenToWords(a);
            wr.addWord("to");
            tokenItem.set("name", b);
            tokenToWords(b);
            tokenItem.set("name", "");
        } else {
            tokenToWords(a);
            tokenToWords(b);
        }
    }

    private static boolean splittable(String text, int i) {
        char c0 = text.charAt(i);
        char c1 = text.charAt(i + 1);
        if ((upper(c0) || lower(c0)) && (upper(c1) || lower(c1))) {
            return false;
        }
        if (Numbers.isDigit(c0) && Numbers.isDigit(c1)) {
            return false;
        }
        return true;
    }

    private void notJustAlphas(String tv) {
        int n = tv.length();
        int index = 0;
        while (index < n - 1) {
            if (splittable(tv, index)) {
                break;
            }
            index++;
        }
        String a = tv.substring(0, index + 1);
        String b = tv.substring(index + 1);
        if (b.length() == 0) {
            wr.addWord(tv.toLowerCase(java.util.Locale.ROOT));
            return;
        }
        tokenItem.set("nsw", "nide");
        tokenToWords(a);
        tokenToWords(b);
    }

    private boolean isStateName(String tv) {
        String[] state = USStates.MAP.get(tv);
        if (state == null) {
            return false;
        }
        boolean expand;
        if (state[1].equals("ambiguous")) {
            String previous = ff("p.name");
            String nxt = ff("n.name");
            Map<String, Object> fs = tokenItem.features();
            boolean prevCity = upper(first(previous)) && previous.length() > 2 && m(ALPHABET, previous)
                    && ff("p.punc").equals(",");
            Object punc = fs.get("punc");
            boolean nextGood = lower(first(nxt)) || tokenItem.next == null
                    || ".".equals(punc) || ((nxt.length() == 5 || nxt.length() == 10) && m(DIGITS, nxt));
            expand = prevCity && nextGood;
        } else {
            expand = true;
        }
        if (expand) {
            for (int i = 2; i < state.length; i++) {
                if (state[i].length() > 0) {
                    wr.addWord(state[i]);
                }
            }
            return true;
        }
        return false;
    }
}
