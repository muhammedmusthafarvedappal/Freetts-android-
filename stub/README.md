# Running the Android service code on a PC

There is no emulator in the environment this was built in, so the Android text-to-speech service
is exercised on a plain JVM instead. `stub/src/android/...` contains minimal stand-ins for the
platform classes the service touches (`TextToSpeechService`, `SynthesisCallback`,
`SynthesisRequest`, `Context`, `SharedPreferences`, `AssetManager`, `AudioFormat`, `Log`).
`stub/src/com/freetts/tts/ServiceTest.java` then runs the **real, unmodified** `TtsService`
against them.

Because the test lives in package `com.freetts.tts`, it can call the service's protected
overrides directly, which is exactly what the framework does.

```sh
javac -d /tmp/svc $(find stub/src -name '*.java') \
      $(find src/com/freetts/core -name '*.java') \
      src/com/freetts/tts/TtsService.java src/com/freetts/tts/Prefs.java \
      src/com/freetts/tts/EngineHost.java src/com/freetts/tts/AssetRes.java

java -cp /tmp/svc com.freetts.tts.ServiceTest <assets-dir> test/long.txt <python-reference.pcm>
```

`<assets-dir>` is the directory that contains `freetts/`, i.e. `assets/`. The reference PCM is the
Python output for `long.txt` at 150 wpm / 100 Hz (see `test/README.md`).

## What it checks

1. Language answers: `en-US`, `eng-USA`, `en-GB` are country-available, `en` alone is available,
   an unknown country falls back to language-available, `fr` and null are refused.
2. `onGetVoices` returns an empty list and `onGetDefaultVoiceNameFor` returns null, so the system
   never waits on the engine for a voice list.
3. Empty text returns an error instead of crashing.
4. A 5,783-character text streams to the end: the collected audio is byte-identical to the Python
   reference, `start` is called once at 16 kHz, `done` once, no buffer exceeds
   `getMaxBufferSize`, and 960 word ranges are reported with non-decreasing frame numbers.
5. `onStop` during synthesis finishes the synthesis thread in well under a second and does not
   report `done`.
6. Safe mode returns an error immediately, in 0 ms, without touching the engine.
7. The 8 kHz voice reports 8,000 Hz through the service.
8. A caller that starts refusing audio makes the service return promptly with an error instead of
   hanging.

All eight groups pass. This covers everything except the parts that only exist on a device: the
binder, the audio track, and the screen.
