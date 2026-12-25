# FreeTTS for Android

An offline English text-to-speech engine for Android, built from the FreeTTS speech
synthesiser. The two voices are compiled into the app: nothing is downloaded, no network
permission is requested, and it works with the phone in flight mode.

The engine registers itself with Android as a text-to-speech engine, so it appears in
**Settings > Accessibility > Text-to-speech output** and can be selected as the system voice
for TalkBack and any other app.

* Engine: a faithful Java port of the pure-Python FreeTTS rewrite used by the FreeTTS NVDA add-on.
* Voices: Kevin at 16 kHz (`cmu_us_kal16.bin`) and Kevin at 8 kHz (`cmu_us_kal.bin`).
* Minimum Android 8.1 (API 27), target API 35. No native code, so every ABI works.

## Credits and attribution

This engine stands on three layers of other people's work, and the licence travels with it
(see `LICENSE.txt`):

1. **FreeTTS** — Copyright 2001-2003 Sun Microsystems, Inc. and Carnegie Mellon University.
   Project page: <https://freetts.sourceforge.io>. FreeTTS is itself built on **Flite** and on the
   **CMU US KAL diphone** voice and the **CMU pronouncing lexicon**, Copyright 1999-2001 Language
   Technologies Institute, Carnegie Mellon University.
2. **The pure-Python rewrite** of that engine, by Muhammed Musthafa, shipped inside the
   `freeTTS` NVDA add-on (source: <https://github.com/muhammedmusthafarvedappal/Freettsnvda>).
   The voice data files (`cmu_us_kal16.bin`, `cmu_us_kal.bin`) are in that project's own compact
   unit-database format, magic `FTPYDB01`.
3. **This Java port and Android app**, which reproduce the Python engine algorithm for algorithm
   and add the Android text-to-speech service and a screen-reader-first screen.

FreeTTS is distributed under a BSD-style licence that requires the copyright notice, the list of
conditions and the disclaimer to be retained, modifications to be marked as such, and the original
authors' names not to be used to endorse derived products. `LICENSE.txt` is that notice. The Java
sources here are a modification of the Python port and are marked as such in this file and in the
package comment of each source file.

## Layout

```
AndroidManifest.xml        the TTS service, its intent filter and the tts-engine meta-data
res/xml/tts_engine.xml     points the system at the settings activity
res/layout/                the one screen
res/values/                strings, theme; res/values-night/ for dark mode
assets/freetts/            the voice data, read straight from the APK
src/com/freetts/core/      the engine: text in, 16-bit mono PCM out
src/com/freetts/tts/       the Android service, the app screen, preferences
test/                      the golden-test harness (Python reference vs Java)
stub/                      stand-ins for the Android classes, so the service can be tested on a PC
build.sh                   builds the APK without Gradle
verify.sh                  dumps the built APK's manifest, assets, signature state and alignment
```

## The engine

`src/com/freetts/core` is a one-to-one translation of the Python modules, keeping the same
class structure, the same processing order and the same arithmetic:

| Python | Java |
| --- | --- |
| `core.py` | `Items.java` (Item, Relation, Utterance) |
| `cart.py` | `Cart.java` |
| `lexicon.py`, `basic.py` | `Lex.java`, `Processors.java` |
| `tokentowords.py`, `numbers.py`, `us_states.py` | `Words.java` |
| `prosody.py` | `Prosody.java` |
| `synth.py` | `Synth.java` |
| `unitdb.py` | `UnitDb.java` |
| `voice.py` | `Voice.java`, `Text.java` |

`Engine` is the only public entry point: construct it with a `Res` (where the data files come
from) and a voice id, set the rate and pitch, and call `speak(text, sink)`.

## Building without Gradle

Needs JDK 17, Android build-tools 34 (`aapt2`, `d8`, `zipalign`, `apksigner`) and `android.jar`
from platform 35. Edit the paths at the top of `build.sh`, then:

```sh
./build.sh
```

It runs `aapt2 compile --dir res`, `aapt2 link` with the manifest and the assets, `javac`
with `-source 8 -target 8 -bootclasspath android.jar`, `d8 --lib android.jar --min-api 27`,
zips `classes.dex` into the APK and runs `zipalign -f 4`. It does **not** sign: sign the
aligned APK with `apksigner` and your own key.

Note: the compiled resource zip must be passed to `aapt2 link` as a positional argument.
Passing it with `-R` selects overlay semantics and every resource is rejected.

## Verifying

The engine is checked against the original Python, sample for sample.

```sh
# 51 sentences x 4 configurations, plus 23 edge cases x 2 voices, plus a 5,783 character text
python3 test/golden.py <data-dir> kevin16 test/cases.txt /tmp/py16 150 100 11
java -cp <classes> com.freetts.test.Golden <data-dir> kevin16 test/cases.txt /tmp/jv16 150 100 11
python3 test/cmp.py /tmp/py16 /tmp/jv16 "16 kHz default"
```

The comparison is exact: no tolerance. See `test/README.md`.

The Android service is checked on a plain JVM against the stubs in `stub/`, which exercises the
real `TtsService` code: streaming a 5.5-minute text, stopping mid-utterance, safe mode, the
8 kHz voice, and a caller that stops reading. See `stub/README.md`.

## Licence

`LICENSE.txt` — the FreeTTS licence, retained as required. The Java port keeps the same terms.
