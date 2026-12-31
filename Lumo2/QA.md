# LUMO Studio verification

## Private 2.1 preview

See the [LM-003 to LM-007 report](../docs/quality/STUDIO-21.md) for current results, test APK isolation, commands and open hardware checks. The editor requires approval before applying each new command from a watched document. The automatic watch behavior described below belongs to 2.0.

## 2.0 baseline

Tests used an Android 9 API 28 x86_64 emulator running in software, not a physical phone. Playback speed on hardware, MP3 decoder behavior, H.264 support and audio latency can vary. The development APK has no native ABI-specific libraries. Android 8 or newer is required. Signing was verified with Android Build Tools using APK Signature Schemes v2 and v3.

## Speech checks

Five independent short synthetic MP3s contained one voice each. Each clip was decoded with the app's Android MediaExtractor and MediaCodec path, using an instrumentation copy that enabled access to fixture files inside its own cache. The language and timing labels were never supplied to the acoustic path. The files used the bundled voice.bin neural model. The target was the closest one of ten non-rest shape groups at a single approximate point for each speech segment, from the synthesizer's duration head. The comparison counted an acoustically suppressed closure and a predicted MBP as different labels.

| Language | Input duration | Matched estimated centers | Open samples in quiet pads |
| --- | ---: | ---: | ---: |
| Arabic | 6.294 s | 26 / 57 | 0 / 86 |
| English | 4.077 s | 27 / 43 | 0 / 86 |
| Turkish | 4.726 s | 23 / 43 | 0 / 86 |
| French | 3.832 s | 29 / 36 | 0 / 86 |
| Spanish | 3.774 s | 33 / 43 | 0 / 86 |

The total was 138 / 222 on these short phrases only. These are approximate, automatically generated reference labels, with 430 quiet-pad samples across the five files. Results are sensitive to the alignment method, synthesized accent and platform decoder. They do not establish human-rated accuracy or accuracy on other speakers. The prompts were distinct from the training phrases. Some of the French and Spanish synthetic speakers were also used to create other training examples. The sample set informed development and is not an independent benchmark. The app can process other languages without a selector, but their performance is unverified.

The included test/device directory contains the short encoded label sequences collected from the Android instrumentation run and the approximate reference segments. Run `python3 test/device/score.py` from this directory to recompute the table. No external voices are needed for the replay. The optional test/Evaluate.java re-runs inference using local PCM fixtures, which can differ slightly from Android's MP3 decoder.

## Pause handling

Across 17 pause windows in the 33.137 s supplied Turkish Burak voice, 693 interior locations were sampled at 10 ms spacing with 35 ms margins. No sampled jaw aperture was above zero at these locations in the automatic or timed path. The JVM checks exercise 16 gesture names, 11 mouth states, silence precedence, illegal commands, editing bounds, gesture scheduling, timed words, saving and restoring data. They include repeated frame assertions.

## Editor and transport

The local JVM suite passed 21,740 assertions. This count includes repeated observations from audio windows. It covers both actors, 40 scene switches retaining the timeline, zoom bounds, input validation, text and link parsing, Arabic numerals, camera projection, gesture cues and round-tripping saved state.

The initial Android test revealed that an offset seek could be counted as the start of the recording. The playback clock now uses the seek offset plus the consumed samples, releases the exhausted track and rearms playback asynchronously. In an instrumented Android 9 build, six button-driven runs on a two-second excerpt finished at sample 88,200. The test alternated Snow and LUMO, paused and resumed playback, started at 880 ms, and replayed from the end. See test/evidence/replay.log. On the final normal build the 33.13 s Burak timeline reached the end, pressing play restarted it, and a captured frame showed 4.22 s with active animation.

The editor was tested with real taps on a 720 × 1440 emulator. The original floating dialog hung in the test environment, so editor menus were moved to an overlay inside the existing window. Checks included changing the preview to sunset, selecting Snow, tapping full body, picking 9:16, expanding the preview, switching to LUMO with a long press and opening a lumo://scene command from Android. Reviewing and applying it displayed Snow at 50 percent with a green preview. A three-second Snow package was successfully saved via Android's system document picker. Extraction and GLB validation passed. The signature of the update matches 1.0. Device tests used the emulator and cannot establish performance on a physical Samsung phone.

## Files and animation

The two GLBs were exported from the same eight-second Turkish voice excerpt on the Android emulator. The automatic path received only the voice signal for lip motion. Six gestures were supplied independently. Both archives contain the original mono PCM as WAV, checked byte for byte. After adjusting unused joint indices and buffer labels, both models returned zero errors, warnings, information messages or hints in Khronos glTF Validator 2.0.0-dev.3.10. Blender 4.3.2 imported the animation over frames 0 through 240 at 30 fps. Upper-body motion, blink, mouth and jaw weights varied on the timeline. The external preview intentionally shows the models together and separately under studio lighting. The app exports one actor at a time. Its local shaders and the portable GLB materials render differently.

For each of the two actors, 32 RGBA frames were sampled at each of 180 × 320, 240 × 240 and 320 × 180 using a short test track containing all 16 actions. No opaque pixel touched a frame edge at the full-body setting. A separate three-second vertical Snow export produced 72 transparent frames at 720 × 1280 and 24 fps, with an exact WAV copy and alpha in every frame. Both H.264 chroma samples had 36 frames at 720 × 1280. These are sample checks, not guarantees for overlapping gestures or custom zoom settings. Long clips and 1080p were not stress tested.

## Reproduction

The test/android directory holds optional instrumentation builders. Run from the directory above Lumo2 in a disposable workspace with a separate emulator. These create test APK trees under snow. Never distribute a test build. The original replay.py ran six checks. For the current isolated LM-001 build and its separate results see [replay verification](../docs/quality/LM-001.md). For isolated library migration, same-name audio, process death and SQLite storage checks see [LM-002](../docs/quality/LM-002.md). runner.py exports both models. proof.py reads five local MP3 fixtures under lab named ar, en, tr, fr and es, and writes short renderer samples. The fixtures are excluded. The model checker uses Blender and the validator script takes paths to GLBs with gltf-validator available to Node. Reports are under test/evidence.

## Limits

The current acoustic classifier is approximate. Silences, breath, music and speaker variation remain challenging. Manual corrections and genuine per-letter timestamps are available for critical close-ups. There is no authenticated remote connection or hosted AI service. Direct launch, text selection and sharing require support in the originating app. The watched document must be accessible to both sides. This development build includes user-provided private media.
## Android command handoff

An external ACTION_PROCESS_TEXT intent prefilled the editor with a plain command line. A second test selected Director.txt with Android's file picker. The initial contents switched the scene to LUMO, magenta, 1.00 seconds, paused. Rewriting the same document from outside the app then switched it to Snow, sunset, 4.50 seconds, paused. The watch indicator and before/after screens are included in test/evidence. This exercises Android intents and shared-file control. No third-party AI account or assistant service was used to run the test.
After pressing ×, a third external edit did not change the scene or cursor.
