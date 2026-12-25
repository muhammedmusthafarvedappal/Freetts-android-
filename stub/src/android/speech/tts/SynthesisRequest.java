package android.speech.tts;

public class SynthesisRequest {
    private final CharSequence text;
    private final float rate;
    private final float pitch;
    private final String voiceName;

    public SynthesisRequest(CharSequence text, float rate, float pitch) {
        this(text, rate, pitch, null);
    }

    public SynthesisRequest(CharSequence text, float rate, float pitch, String voiceName) {
        this.text = text;
        this.rate = rate;
        this.pitch = pitch;
        this.voiceName = voiceName;
    }

    public CharSequence getCharSequenceText() {
        return text;
    }

    public float getSpeechRate() {
        return rate;
    }

    public float getPitch() {
        return pitch;
    }

    public String getVoiceName() {
        return voiceName;
    }
}
