package com.freetts.core;

import java.util.HashMap;
import java.util.Map;

/** A feature processor, as in FreeTTS: it looks at an item and produces a feature value. */
interface FeatureProc {
    Object apply(Item item);
}

/** One pipeline stage. */
interface Processor {
    void process(Utterance utt);
}

final class Contents {
    final Map<String, Object> features = new HashMap<String, Object>();
    final Map<String, Item> relations = new HashMap<String, Item>();
}

/** Port of com.sun.speech.freetts.Item. */
final class Item {
    final Relation owner;
    final Contents contents;
    Item parent, daughter, next, prev;

    Item(Relation relation, Contents shared) {
        this.owner = relation;
        this.contents = shared != null ? shared : new Contents();
        this.contents.relations.put(relation.name, this);
    }

    Map<String, Object> features() {
        return contents.features;
    }

    Object feature(String name) {
        return contents.features.get(name);
    }

    void set(String name, Object value) {
        contents.features.put(name, value);
    }

    Item getItemAs(String relationName) {
        return contents.relations.get(relationName);
    }

    boolean hasDaughters() {
        return daughter != null;
    }

    Item getLastDaughter() {
        Item d = daughter;
        if (d == null) {
            return null;
        }
        while (d.next != null) {
            d = d.next;
        }
        return d;
    }

    Item getParent() {
        Item n = this;
        while (n.prev != null) {
            n = n.prev;
        }
        return n.parent;
    }

    Utterance getUtterance() {
        return owner.utterance;
    }

    Item addDaughter(Item item) {
        Item p = getLastDaughter();
        if (p != null) {
            return p.appendItem(item);
        }
        Contents c = item != null ? item.contents : null;
        Item nw = new Item(owner, c);
        nw.parent = this;
        this.daughter = nw;
        return nw;
    }

    Item createDaughter() {
        return addDaughter(null);
    }

    Item appendItem(Item original) {
        Contents c = original != null ? original.contents : null;
        Item nw = new Item(owner, c);
        nw.next = next;
        if (next != null) {
            next.prev = nw;
        }
        this.next = nw;
        nw.prev = this;
        if (owner.tail == this) {
            owner.tail = nw;
        }
        return nw;
    }

    Item prependItem(Item original) {
        Contents c = original != null ? original.contents : null;
        Item nw = new Item(owner, c);
        nw.prev = prev;
        if (prev != null) {
            prev.next = nw;
        }
        nw.next = this;
        this.prev = nw;
        if (parent != null) {
            parent.daughter = nw;
            nw.parent = parent;
            parent = null;
        }
        if (owner.head == this) {
            owner.head = nw;
        }
        return nw;
    }

    boolean equalsShared(Item other) {
        return other != null && this.contents == other.contents;
    }

    Item findItem(String path) {
        if (path == null) {
            return this;
        }
        String[] toks = path.replace(':', '.').split("\\.");
        Item p = this;
        int i = 0;
        while (p != null && i < toks.length) {
            String t = toks[i++];
            if (t.equals("n")) {
                p = p.next;
            } else if (t.equals("p")) {
                p = p.prev;
            } else if (t.equals("nn")) {
                p = p.next;
                if (p != null) {
                    p = p.next;
                }
            } else if (t.equals("pp")) {
                p = p.prev;
                if (p != null) {
                    p = p.prev;
                }
            } else if (t.equals("parent")) {
                p = p.getParent();
            } else if (t.equals("daughter") || t.equals("daughter1")) {
                p = p.daughter;
            } else if (t.equals("daughtern")) {
                p = p.getLastDaughter();
            } else if (t.equals("R")) {
                String name = toks[i++];
                p = p.contents.relations.get(name);
            } else {
                throw new IllegalArgumentException("findItem: bad feature " + t + " in " + path);
            }
        }
        return p;
    }

    Object findFeature(String pathAndFeature) {
        int last = pathAndFeature.lastIndexOf('.');
        String path = last < 0 ? null : pathAndFeature.substring(0, last);
        String feature = last < 0 ? pathAndFeature : pathAndFeature.substring(last + 1);
        Item item = findItem(path);
        Object result = null;
        if (item != null) {
            FeatureProc fp = item.owner.utterance.voice.getFeatureProcessor(feature);
            if (fp != null) {
                result = fp.apply(item);
            } else {
                result = item.contents.features.get(feature);
            }
        }
        return result == null ? "0" : result;
    }

    @Override
    public String toString() {
        Object n = contents.features.get("name");
        return n == null ? "" : String.valueOf(n);
    }
}

/** Port of com.sun.speech.freetts.Relation. */
final class Relation {
    static final String TOKEN = "Token";
    static final String WORD = "Word";
    static final String PHRASE = "Phrase";
    static final String SEGMENT = "Segment";
    static final String SYLLABLE = "Syllable";
    static final String SYLLABLE_STRUCTURE = "SylStructure";
    static final String TARGET = "Target";
    static final String UNIT = "Unit";

    final String name;
    final Utterance utterance;
    Item head, tail;

    Relation(String name, Utterance utterance) {
        this.name = name;
        this.utterance = utterance;
    }

    Item appendItem(Item original) {
        Contents c = original != null ? original.contents : null;
        Item nw = new Item(this, c);
        if (head == null) {
            head = nw;
        }
        if (tail != null) {
            tail.next = nw;
            nw.prev = tail;
        }
        tail = nw;
        return nw;
    }
}

/** Port of com.sun.speech.freetts.Utterance. */
final class Utterance {
    final Voice voice;
    final Map<String, Object> features = new HashMap<String, Object>();
    final Map<String, Relation> relations = new HashMap<String, Relation>();

    Utterance(Voice voice) {
        this.voice = voice;
    }

    Relation createRelation(String name) {
        Relation r = new Relation(name, this);
        relations.put(name, r);
        return r;
    }

    Relation getRelation(String name) {
        return relations.get(name);
    }
}
