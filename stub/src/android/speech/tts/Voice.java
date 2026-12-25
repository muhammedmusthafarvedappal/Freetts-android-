package android.speech.tts;

import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

public class Voice {
    public static final int QUALITY_VERY_LOW = 100;
    public static final int QUALITY_LOW = 200;
    public static final int QUALITY_NORMAL = 300;
    public static final int QUALITY_HIGH = 400;
    public static final int QUALITY_VERY_HIGH = 500;

    public static final int LATENCY_VERY_LOW = 100;
    public static final int LATENCY_LOW = 200;
    public static final int LATENCY_NORMAL = 300;
    public static final int LATENCY_HIGH = 400;
    public static final int LATENCY_VERY_HIGH = 500;

    private final String name;
    private final Locale locale;
    private final int quality;
    private final int latency;
    private final boolean requiresNetwork;
    private final Set<String> features;

    public Voice(String name, Locale locale, int quality, int latency, boolean requiresNetwork,
                 Set<String> features) {
        if (name == null || locale == null) {
            throw new IllegalArgumentException("name and locale are required");
        }
        this.name = name;
        this.locale = locale;
        this.quality = quality;
        this.latency = latency;
        this.requiresNetwork = requiresNetwork;
        this.features = features == null
                ? Collections.<String>emptySet() : new HashSet<String>(features);
    }

    public String getName() {
        return name;
    }

    public Locale getLocale() {
        return locale;
    }

    public int getQuality() {
        return quality;
    }

    public int getLatency() {
        return latency;
    }

    public boolean isNetworkConnectionRequired() {
        return requiresNetwork;
    }

    public Set<String> getFeatures() {
        return features;
    }

    @Override
    public String toString() {
        return "Voice[name=" + name + ", locale=" + locale + ", quality=" + quality
                + ", latency=" + latency + "]";
    }
}
