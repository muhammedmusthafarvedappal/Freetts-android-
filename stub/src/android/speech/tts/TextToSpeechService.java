package android.speech.tts;

import android.content.Intent;
import android.os.IBinder;

import java.util.List;
import java.util.Set;

/** The shape of the platform class our engine extends, reduced to what the engine uses. */
public abstract class TextToSpeechService {

    public static android.content.Context CONTEXT;

    public void onCreate() {
    }

    public android.content.Context getApplicationContext() {
        return CONTEXT;
    }

    protected abstract String[] onGetLanguage();

    protected abstract int onIsLanguageAvailable(String lang, String country, String variant);

    protected abstract int onLoadLanguage(String lang, String country, String variant);

    protected abstract void onStop();

    protected abstract void onSynthesizeText(SynthesisRequest request, SynthesisCallback callback);

    public abstract List<Voice> onGetVoices();

    public abstract String onGetDefaultVoiceNameFor(String lang, String country, String variant);

    public int onIsValidVoiceName(String voiceName) {
        return TextToSpeech.ERROR;
    }

    public int onLoadVoice(String voiceName) {
        return TextToSpeech.ERROR;
    }

    public Set<String> onGetFeaturesForLanguage(String lang, String country, String variant) {
        return new java.util.HashSet<String>();
    }

    public IBinder onBind(Intent intent) {
        return new IBinder() {
        };
    }
}
