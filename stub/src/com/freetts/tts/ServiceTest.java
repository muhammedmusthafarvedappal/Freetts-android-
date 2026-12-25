package com.freetts.tts;

import android.content.Context;
import android.content.res.AssetManager;
import android.speech.tts.SynthesisCallback;
import android.speech.tts.SynthesisRequest;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Runs the real TtsService code on a plain JVM against stand-ins for the Android classes,
 * following the exact sequence a screen reader performs, then hammering it with rapid
 * start and stop the way the lightweight screen readers do.
 */
public final class ServiceTest {

    private static final class Capture implements SynthesisCallback {
        final ByteArrayOutputStream audio = new ByteArrayOutputStream();
        int starts;
        int dones;
        int errors;
        int ranges;
        int startedRate = -1;
        int maxBuffer = 4096;
        int bufferLimit;
        long sleepPerBufferMs;
        int largestBuffer;
        int lastRangeFrame = -1;

        Capture() {
        }

        public int start(int sampleRateInHz, int audioFormat, int channelCount) {
            starts++;
            startedRate = sampleRateInHz;
            return TextToSpeech.SUCCESS;
        }

        public int audioAvailable(byte[] buffer, int offset, int length) {
            if (length % 2 != 0) {
                throw new IllegalStateException("odd byte count " + length);
            }
            if (length > largestBuffer) {
                largestBuffer = length;
            }
            audio.write(buffer, offset, length);
            if (sleepPerBufferMs > 0) {
                try {
                    Thread.sleep(sleepPerBufferMs);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
            if (bufferLimit > 0 && audio.size() > bufferLimit) {
                return TextToSpeech.ERROR;
            }
            return TextToSpeech.SUCCESS;
        }

        public int done() {
            dones++;
            return TextToSpeech.SUCCESS;
        }

        public int error() {
            errors++;
            return TextToSpeech.SUCCESS;
        }

        public int getMaxBufferSize() {
            return maxBuffer;
        }

        public int rangeStart(int start, int end, int frame) {
            if (start < 0 || end < start) {
                throw new IllegalStateException("bad range " + start + ".." + end);
            }
            if (frame < lastRangeFrame) {
                throw new IllegalStateException("frame went backwards: " + frame + " after " + lastRangeFrame);
            }
            lastRangeFrame = frame;
            ranges++;
            return TextToSpeech.SUCCESS;
        }
    }

    private static int failures;

    private static void check(String what, boolean ok, String detail) {
        System.out.println((ok ? "PASS  " : "FAIL  ") + what + (detail.length() == 0 ? "" : "  [" + detail + "]"));
        if (!ok) {
            failures++;
        }
    }

    private static int synthThreads() {
        int n = 0;
        for (Thread t : Thread.getAllStackTraces().keySet()) {
            if (t.getName() != null && t.getName().startsWith("freetts-synth")) {
                n++;
            }
        }
        return n;
    }

    public static void main(String[] args) throws Exception {
        final String assets = args[0];
        final String longText = new String(Files.readAllBytes(Paths.get(args[1])), "UTF-8").trim();
        final String reference = args[2];

        final Context ctx = new Context(new AssetManager(new File(assets)));
        android.speech.tts.TextToSpeechService.CONTEXT = ctx;
        final TtsService service = new TtsService();
        final long bindPathStart = System.nanoTime();

        System.out.println("== 1. bind");
        Object binder = service.onBind(new android.content.Intent("android.intent.action.TTS_SERVICE"));
        check("onBind returns a binder, not null", binder != null, "");

        System.out.println("== 2. the voice list a screen reader reads");
        List<Voice> voices = service.onGetVoices();
        check("onGetVoices is not null", voices != null, "");
        check("exactly two voices", voices != null && voices.size() == 2,
                "size " + (voices == null ? -1 : voices.size()));
        Set<String> names = new HashSet<String>();
        boolean wellFormed = true;
        if (voices != null) {
            for (Voice v : voices) {
                if (v == null) {
                    wellFormed = false;
                    continue;
                }
                String n = v.getName();
                if (n == null || n.length() == 0) {
                    wellFormed = false;
                }
                if (v.getLocale() == null || !Locale.US.equals(v.getLocale())) {
                    wellFormed = false;
                }
                if (v.getQuality() != Voice.QUALITY_NORMAL) {
                    wellFormed = false;
                }
                if (v.getLatency() != Voice.LATENCY_NORMAL) {
                    wellFormed = false;
                }
                if (v.getFeatures() == null) {
                    wellFormed = false;
                }
                if (v.isNetworkConnectionRequired()) {
                    wellFormed = false;
                }
                names.add(n);
            }
        }
        check("both voices are well formed, en_US, QUALITY_NORMAL, LATENCY_NORMAL, offline", wellFormed, "");
        check("no duplicate voice names", names.size() == 2, names.toString());
        check("the ids are kevin16 and kevin",
                names.contains("kevin16") && names.contains("kevin"), names.toString());

        System.out.println("== 3. the default voice name is never null");
        String d1 = service.onGetDefaultVoiceNameFor("en", "US", "");
        String d2 = service.onGetDefaultVoiceNameFor("en", "GB", "");
        String d3 = service.onGetDefaultVoiceNameFor("en", "", "");
        String d4 = service.onGetDefaultVoiceNameFor("fr", "FRA", "");
        String d5 = service.onGetDefaultVoiceNameFor(null, null, null);
        check("en-US gives kevin16", "kevin16".equals(d1), String.valueOf(d1));
        check("en-GB gives kevin16", "kevin16".equals(d2), String.valueOf(d2));
        check("bare en gives kevin16", "kevin16".equals(d3), String.valueOf(d3));
        check("an unknown language still gives a name", d4 != null && d4.length() > 0, String.valueOf(d4));
        check("null arguments still give a name", d5 != null && d5.length() > 0, String.valueOf(d5));

        System.out.println("== 4. voice names and loading");
        check("kevin16 is valid", service.onIsValidVoiceName("kevin16") == TextToSpeech.SUCCESS, "");
        check("kevin is valid", service.onIsValidVoiceName("kevin") == TextToSpeech.SUCCESS, "");
        check("nonsense is not valid", service.onIsValidVoiceName("nonsense") == TextToSpeech.ERROR, "");
        check("null is not valid", service.onIsValidVoiceName(null) == TextToSpeech.ERROR, "");
        check("loading kevin16 succeeds", service.onLoadVoice("kevin16") == TextToSpeech.SUCCESS, "");
        check("loading kevin succeeds", service.onLoadVoice("kevin") == TextToSpeech.SUCCESS, "");
        check("loading nonsense is refused",
                service.onLoadVoice("nonsense") == TextToSpeech.LANG_NOT_SUPPORTED, "");

        System.out.println("== 5. language");
        String[] lang = service.onGetLanguage();
        check("onGetLanguage is eng/USA/\"\"",
                lang != null && lang.length == 3 && "eng".equals(lang[0]) && "USA".equals(lang[1])
                        && "".equals(lang[2]), lang == null ? "null" : java.util.Arrays.toString(lang));
        check("en / US", service.onIsLanguageAvailable("en", "US", "") == TextToSpeech.LANG_COUNTRY_AVAILABLE, "");
        check("eng / USA", service.onIsLanguageAvailable("eng", "USA", "") == TextToSpeech.LANG_COUNTRY_AVAILABLE, "");
        check("en / GB", service.onIsLanguageAvailable("en", "GB", "") == TextToSpeech.LANG_COUNTRY_AVAILABLE, "");
        check("en / (none) is accepted", service.onIsLanguageAvailable("en", "", "") == TextToSpeech.LANG_COUNTRY_AVAILABLE, "");
        check("en / FR is accepted too", service.onIsLanguageAvailable("en", "FR", "") == TextToSpeech.LANG_COUNTRY_AVAILABLE, "");
        check("ml / IND is accepted", service.onIsLanguageAvailable("ml", "IND", "") == TextToSpeech.LANG_COUNTRY_AVAILABLE, "");
        check("fr is accepted, the engine speaks English anyway", service.onIsLanguageAvailable("fr", "FRA", "") == TextToSpeech.LANG_COUNTRY_AVAILABLE, "");
        check("null is accepted", service.onIsLanguageAvailable(null, null, null) == TextToSpeech.LANG_COUNTRY_AVAILABLE, "");
        check("onLoadLanguage accepts too", service.onLoadLanguage("ml", "IND", "") == TextToSpeech.LANG_COUNTRY_AVAILABLE, "");

        System.out.println("== 6. features");
        Set<String> f1 = service.onGetFeaturesForLanguage("en", "US", "");
        Set<String> f2 = service.onGetFeaturesForLanguage("en", "GB", "");
        Set<String> f3 = service.onGetFeaturesForLanguage("fr", "FRA", "");
        check("en-US features are not null and not empty", f1 != null && !f1.isEmpty(), String.valueOf(f1));
        check("en-GB features are not null and not empty", f2 != null && !f2.isEmpty(), String.valueOf(f2));
        check("another language still returns a set", f3 != null && !f3.isEmpty(), String.valueOf(f3));

        long bindPathMs = (System.nanoTime() - bindPathStart) / 1000000L;
        long warmStart = System.nanoTime();
        service.onGetVoices();
        service.onGetDefaultVoiceNameFor("en", "US", "");
        service.onIsValidVoiceName("kevin16");
        service.onLoadVoice("kevin16");
        service.onGetLanguage();
        service.onIsLanguageAvailable("ml", "IND", "");
        service.onGetFeaturesForLanguage("en", "US", "");
        long warmMs = (System.nanoTime() - warmStart) / 1000000L;
        check("the first bind and voice-query path is quick even cold (includes JVM class loading)",
                bindPathMs < 500, bindPathMs + " ms cold");
        check("a warm bind and voice-query path answers in a few milliseconds", warmMs < 20,
                warmMs + " ms warm");

        System.out.println("== 7. a flush utterance then an added utterance");
        Capture first = new Capture();
        service.onSynthesizeText(new SynthesisRequest("First utterance, spoken immediately.", 1.0f, 1.0f, "kevin16"), first);
        check("first utterance completed", first.starts == 1 && first.dones == 1 && first.errors == 0
                && first.audio.size() > 0, "starts " + first.starts + " done " + first.dones);
        Capture second = new Capture();
        service.onSynthesizeText(new SynthesisRequest("Second utterance, queued behind the first.", 1.0f, 1.0f, "kevin16"), second);
        check("second utterance completed", second.starts == 1 && second.dones == 1 && second.errors == 0
                && second.audio.size() > 0, "starts " + second.starts + " done " + second.dones);

        System.out.println("== 8. the whole long text, through the service");
        Capture full = new Capture();
        long t0 = System.currentTimeMillis();
        service.onSynthesizeText(new SynthesisRequest(longText, 1.0f, 1.0f, "kevin16"), full);
        long ms = System.currentTimeMillis() - t0;
        byte[] got = full.audio.toByteArray();
        byte[] want = Files.readAllBytes(Paths.get(reference));
        check("audio matches the Python reference exactly", java.util.Arrays.equals(got, want),
                got.length + " vs " + want.length + " bytes");
        check("start once at 16 kHz", full.starts == 1 && full.startedRate == 16000,
                "starts " + full.starts + " rate " + full.startedRate);
        check("done once", full.dones == 1 && full.errors == 0, "done " + full.dones + " error " + full.errors);
        check("no buffer over getMaxBufferSize", full.largestBuffer <= full.maxBuffer,
                "largest " + full.largestBuffer + " limit " + full.maxBuffer);
        check("word ranges reported", full.ranges > 500, full.ranges + " ranges");
        System.out.println("      " + (got.length / 2) + " samples = "
                + String.format("%.1f", got.length / 2.0 / 16000.0) + " s in " + ms + " ms");

        System.out.println("== 9. stop mid-sentence");
        final Capture abort = new Capture();
        abort.sleepPerBufferMs = 2;
        final TtsService live = new TtsService();
        Thread synth = new Thread(new Runnable() {
            public void run() {
                live.onSynthesizeText(new SynthesisRequest(longText, 1.0f, 1.0f, "kevin16"), abort);
            }
        }, "service-test-synth");
        synth.start();
        long waitStart = System.currentTimeMillis();
        while (abort.audio.size() < 40000 && System.currentTimeMillis() - waitStart < 10000) {
            Thread.sleep(5);
        }
        long stopAt = System.currentTimeMillis();
        live.onStop();
        synth.join(10000);
        long stopMs = System.currentTimeMillis() - stopAt;
        check("synthesis thread finished after stop", !synth.isAlive(), "alive " + synth.isAlive());
        check("stop took under 2 seconds", stopMs < 2000, stopMs + " ms");
        check("audio was cut short", abort.audio.size() < got.length, abort.audio.size() + " of " + got.length + " bytes");
        check("stop did not report done", abort.dones == 0, "done " + abort.dones);

        System.out.println("== 10. rapid start and stop, the lightweight screen reader pattern");
        int before = synthThreads();
        long rapidStart = System.currentTimeMillis();
        for (int i = 0; i < 30; i++) {
            Capture c = new Capture();
            c.bufferLimit = 8000;
            service.onSynthesizeText(new SynthesisRequest("Quick check one two three.", 1.0f, 1.0f, "kevin16"), c);
            service.onStop();
            Thread.sleep(5);
        }
        long rapidMs = System.currentTimeMillis() - rapidStart;
        Thread.sleep(600);
        int after = synthThreads();
        check("30 start/stop cycles finished quickly", rapidMs < 20000, rapidMs + " ms for 30 cycles");
        check("no synthesis threads left behind", after <= before + 1,
                "before " + before + " after " + after);

        System.out.println("== 11. still healthy after the hammering");
        Capture finalRun = new Capture();
        service.onSynthesizeText(new SynthesisRequest("Back to normal after all that stopping.", 1.0f, 1.0f, "kevin16"), finalRun);
        check("a full utterance still completes", finalRun.starts == 1 && finalRun.dones == 1
                && finalRun.errors == 0 && finalRun.audio.size() > 0,
                "starts " + finalRun.starts + " done " + finalRun.dones + " error " + finalRun.errors);

        System.out.println("== 12. the 8 kHz voice through the service");
        ctx.getSharedPreferences(Prefs.FILE, 0).edit().putString(Prefs.KEY_VOICE, Prefs.VOICE_16).apply();
        Capture eight = new Capture();
        service.onSynthesizeText(new SynthesisRequest("Testing the eight kilohertz voice.", 1.0f, 1.0f, "kevin"), eight);
        check("8 kHz voice reports 8000 Hz", eight.startedRate == 8000, "rate " + eight.startedRate);
        check("8 kHz voice produced audio", eight.audio.size() > 16000, eight.audio.size() + " bytes");

        System.out.println("== 13. a caller that stops reading");
        Capture stubborn = new Capture();
        stubborn.bufferLimit = 20000;
        long u0 = System.currentTimeMillis();
        service.onSynthesizeText(new SynthesisRequest(longText, 1.0f, 1.0f, "kevin16"), stubborn);
        long stubbornMs = System.currentTimeMillis() - u0;
        check("returned after the caller refused audio", stubbornMs < 5000, stubbornMs + " ms");
        check("reported an error to the caller", stubborn.errors >= 1, "errors " + stubborn.errors);

        System.out.println("== 14. empty text");
        Capture empty = new Capture();
        service.onSynthesizeText(new SynthesisRequest("", 1.0f, 1.0f, "kevin16"), empty);
        check("empty text calls error once", empty.errors == 1 && empty.starts == 0,
                "errors " + empty.errors + " starts " + empty.starts);

        System.out.println("== 15. the log the app can share");
        String logText = Diag.read(ctx);
        check("the log is not empty", logText != null && logText.length() > 200, (logText == null ? 0 : logText.length()) + " chars");
        check("the log records onBind", logText != null && logText.contains("onBind"), "");
        check("the log records onGetVoices", logText != null && logText.contains("onGetVoices -> 2"), "");
        check("the log records onIsLanguageAvailable", logText != null && logText.contains("onIsLanguageAvailable"), "");
        check("the log records onSynthesizeText", logText != null && logText.contains("onSynthesizeText length="), "");
        check("the log records onStop", logText != null && logText.contains("onStop"), "");

        System.out.println();
        System.out.println(failures == 0 ? "ALL SERVICE CHECKS PASSED" : failures + " SERVICE CHECKS FAILED");
        if (failures != 0) {
            System.exit(1);
        }
    }
}
