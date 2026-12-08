# Third-party assets and licenses

## Fonts

Only font binaries and their license texts are bundled as app assets.

| Asset | Source | SHA-256 | License |
|---|---|---|---|
| IBM Plex Sans Arabic Regular | <https://github.com/google/fonts/blob/main/ofl/ibmplexsansarabic/IBMPlexSansArabic-Regular.ttf> | `6f611412270a132bbac838da9259d4c68569b4175f3b3b8fa3fa36a30b56dab9` | SIL Open Font License 1.1 |
| IBM Plex Sans Arabic Medium | <https://github.com/google/fonts/blob/main/ofl/ibmplexsansarabic/IBMPlexSansArabic-Medium.ttf> | `b8363ab9f733dfa4f8e96b8b2102c24b5cf4110fb96d1d3d9a9412f6fb49cf74` | SIL Open Font License 1.1 |
| IBM Plex Sans Arabic SemiBold | <https://github.com/google/fonts/blob/main/ofl/ibmplexsansarabic/IBMPlexSansArabic-SemiBold.ttf> | `597bd5502e5997be4414e4c9c88834b30ff3784250c84f20bce2b20e53ebd467` | SIL Open Font License 1.1 |
| IBM Plex Sans Arabic Bold | <https://github.com/google/fonts/blob/main/ofl/ibmplexsansarabic/IBMPlexSansArabic-Bold.ttf> | `691e0c891a38637ae6bbdb69700f8042cb0724a137bee615068ffdb92244f61f` | SIL Open Font License 1.1 |
| Amiri Regular | <https://github.com/google/fonts/blob/main/ofl/amiri/Amiri-Regular.ttf> | `ab391c4147d054c48976e98322ad0eefe1427aa0e0502a12a4c75d80a70cfcd7` | SIL Open Font License 1.1 |
| Amiri Bold | <https://github.com/google/fonts/blob/main/ofl/amiri/Amiri-Bold.ttf> | `cfccb794268e7d573d857e6d6a67f89cf8a053e8ffd85dfa0c8ec1bb36fc4827` | SIL Open Font License 1.1 |

License texts are stored in:

- `app/src/main/assets/licenses/OFL-IBMPlexSansArabic.txt`
- `app/src/main/assets/licenses/OFL-Amiri.txt`

IBM Plex Sans Arabic is the UI face (regular, medium, semibold, bold); Amiri is
used for zekr text (regular and bold). Each weight is a separate static file.

## Icons and UI libraries

- Material Symbols / Material Icons from `androidx.compose.material:material-icons-extended`
  are distributed under the Apache License 2.0 as part of AndroidX.
- Jetpack Compose, AndroidX, Room, Hilt, Kotlin, Kotlin coroutines, and Media3
  retain their respective upstream licenses (Apache 2.0 unless noted upstream).
  A consolidated generated notice will be added before release (M9).

## ASR engines

| Component | Version | License | Use |
|---|---|---|---|
| `com.alphacephei:vosk-android` | 0.3.75 | Apache 2.0 | On-device streaming recognizer (M5) |
| Vosk / Kaldi native libraries (inside the AAR) | 0.3.75 | Apache 2.0 | Decoder runtime |
| `com.microsoft.onnxruntime:onnxruntime-android` | 1.32.0 | MIT | Nawah TDT graphs; packages `arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64` |

Vosk and ONNX Runtime are Gradle dependencies. `ffmpeg` is used by the
developer-only sample script to convert public MP3s and is not shipped.

Vosk is no longer selectable in Settings, but the dependency and catalog entries
remain for rollback. Removing them is a follow-up cleanup.

## ASR models

ASR models are **not** bundled in the APK. The model manager shows the model
name, size, source URL, and SHA-256 before download, and requires an explicit
user action. No model or sample audio is committed to this repository. Catalog
URLs and checksums are pinned in `AsrModelCatalog` and
[`ASR_EVALUATION.md`](ASR_EVALUATION.md).

The Nawah-ASR-60M ONNX bundle
([`oddadmix/Nawah-ASR-60M-Max-Arabic-ONNX`](https://huggingface.co/oddadmix/Nawah-ASR-60M-Max-Arabic-ONNX))
is downloaded as five files whose SHA-256 values are pinned per file. The model
card declares **no license**, and the Hugging Face API reports no license
metadata for either the ONNX export or the base checkpoint. It is not
redistributed: the app fetches it from Hugging Face only when the user chooses
the download. Confirm the license with the model author before shipping the
engine as a default or in a paid build.

The bundled fbank graph (`data/src/main/assets/nawah/fbank.onnx`, 344 KB) was
exported from `torchaudio.compliance.kaldi.fbank` for this app; it contains no
third-party model weights.

## Content

Bundled azkar are content, not third-party code, and follow the separate gate in
[`CONTENT_PIPELINE.md`](CONTENT_PIPELINE.md).

The main asset set contains the full Hisn al-Muslim bundle (132 chapters,
322 azkar) converted from
[`asellam/HisnElMuslim`](https://github.com/asellam/HisnElMuslim) (MIT). The
upstream license text is stored beside the assets at
`data/src/main/assets/content/hisn_al_muslim.LICENSE.txt`; source commit,
checksums, attribution, and unreviewed status are recorded in
[`CONTENT_MANIFEST.md`](CONTENT_MANIFEST.md). The bundle is included in debug and
release builds, but it is still unreviewed, so publishing a release requires the
content gate to pass or the asset to be removed from the release source set.
