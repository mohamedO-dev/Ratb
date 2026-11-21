# Third-party assets and licenses

## Fonts

Only font binaries and their license texts are bundled as app assets.

| Asset | Source | SHA-256 | License |
|---|---|---|---|
| Amiri Regular | <https://github.com/google/fonts/blob/main/ofl/amiri/Amiri-Regular.ttf> | `ab391c4147d054c48976e98322ad0eefe1427aa0e0502a12a4c75d80a70cfcd7` | SIL Open Font License 1.1 |
| Amiri Bold | <https://github.com/google/fonts/blob/main/ofl/amiri/Amiri-Bold.ttf> | `cfccb794268e7d573d857e6d6a67f89cf8a053e8ffd85dfa0c8ec1bb36fc4827` | SIL Open Font License 1.1 |
| Noto Naskh Arabic (variable) | <https://github.com/google/fonts/blob/main/ofl/notonaskharabic/NotoNaskhArabic%5Bwght%5D.ttf> | `67b5a525a661b607971fbd3f96a81b89d3a768e74534fca84f18ac97e6fab72f` | SIL Open Font License 1.1 |

License texts are stored in:

- `app/src/main/assets/licenses/OFL-Amiri.txt`
- `app/src/main/assets/licenses/OFL-NotoNaskhArabic.txt`

The Noto Naskh Arabic file is a variable font. It is registered at several
weights; platforms that cannot synthesize a requested weight fall back to the
variable font's default weight.

## Icons and UI libraries

- Material Symbols / Material Icons from `androidx.compose.material:material-icons-extended`
  are distributed under the Apache License 2.0 as part of AndroidX.
- Jetpack Compose, AndroidX, Room, Hilt, Kotlin, Kotlin coroutines, and Media3
  retain their respective upstream licenses (Apache 2.0 unless noted upstream).
  A consolidated generated notice will be added before release (M9).
- Text-to-speech uses the voice engine installed on the device. No TTS engine,
  voice data, or model is bundled with the APK.

## ASR engines

| Component | Version | License | Use |
|---|---|---|---|
| `com.alphacephei:vosk-android` | 0.3.75 | Apache 2.0 | On-device streaming recognizer (M5) |
| Vosk / Kaldi native libraries (inside the AAR) | 0.3.75 | Apache 2.0 | Decoder runtime |
| whisper.cpp (`ggml-org/whisper.cpp`) | 1.9.5 | MIT | Evaluated in M5; Android JNI integration lands in M6 |
| OpenAI Whisper GGML models (`ggml-*-q5_1.bin`) | — | MIT | Evaluated in M5; downloaded, never bundled |

Only the Vosk AAR is a Gradle dependency. whisper.cpp is built and run from the
benchmark tooling; the app does not link it yet. `ffmpeg` is used by the
developer-only sample script to convert public MP3s and is not shipped.

## ASR models

ASR models are **not** bundled in the APK. The model manager shows the model
name, size, source URL, and SHA-256 before download, and requires an explicit
user action. No model or sample audio is committed to this repository. Catalog
URLs and checksums are pinned in `AsrModelCatalog` and
[`ASR_EVALUATION.md`](ASR_EVALUATION.md).

## Content

Bundled azkar are content, not third-party code, and follow the separate gate in
[`CONTENT_PIPELINE.md`](CONTENT_PIPELINE.md).

The M2 debug source set contains a 3-zekr sample copied verbatim from
[`asellam/HisnElMuslim`](https://github.com/asellam/HisnElMuslim) (MIT). The
upstream license text is stored beside the asset at
`data/src/debug/assets/content/hisn_al_muslim_sample.LICENSE.txt`; source commit,
checksums, attribution, and unreviewed status are recorded in
[`CONTENT_MANIFEST.md`](CONTENT_MANIFEST.md). Release builds do not include this
sample. The full book is not bundled.
