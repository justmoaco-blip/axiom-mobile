# Third-party components and notices for AXIOM MOBILE

GoBal retains the upstream project's [MIT license](LICENSE.md). The following
dependencies retain their respective upstream licenses; they are not
relicensed under the project's MIT license.

| File | Source | License | SHA-256 |
| --- | --- | --- | --- |
| `app/libs/sherpa-onnx-1.13.8.aar` | [sherpa-onnx v1.13.8](https://github.com/k2-fsa/sherpa-onnx/releases/tag/v1.13.8) | [Apache-2.0](licenses/sherpa-onnx-LICENSE.txt) | `633c24321e06b1fe79feafa03ea16cbc0f8a286641e2da3559bac91bdb13bd96` |
| `app/src/main/assets/tessdata/eng.traineddata` | [tessdata_fast](https://github.com/tesseract-ocr/tessdata_fast) | [Apache-2.0](licenses/tessdata-fast-LICENSE.txt) | `7d4322bd2a7749724879683fc3912cb542f19906c83bcc1a52132556427170b2` |
| `app/src/main/assets/tessdata/chi_sim.traineddata` | [tessdata_fast](https://github.com/tesseract-ocr/tessdata_fast) | [Apache-2.0](licenses/tessdata-fast-LICENSE.txt) | `a5fcb6f0db1e1d6d8522f39db4e848f05984669172e584e8d76b6b3141e1f730` |
| Gradle dependency `commons-compress:1.27.1` | [Apache Commons Compress](https://commons.apache.org/proper/commons-compress/) | Apache-2.0 | Dependency metadata and upstream notices retained |
| Downloaded on first voice call: Piper `en_US-john-medium-int8` | [Voice model card](https://huggingface.co/rhasspy/piper-voices/blob/main/en/en_US/john/medium/MODEL_CARD) and [sherpa-onnx release archive](https://github.com/k2-fsa/sherpa-onnx/releases/tag/tts-models) | MIT model implementation; public-domain LibriVox training recordings | The archive is not bundled in the APK. Its `MODEL_CARD` and license notices are retained with the downloaded voice pack. |
| Downloaded on first use: sherpa-onnx streaming Zipformer English 20M ASR | [Official model files](https://huggingface.co/csukuangfj/sherpa-onnx-streaming-zipformer-en-20M-2023-02-17/tree/main) | Apache-2.0 | About 44 MB across four files; each file is checked against its published SHA-256 before installation. Not bundled in the APK. |

The OCR data and the local speech-runtime dependency were compared byte-for-byte
by SHA-256 with upstream downloads when preparing this source publication.
The AAR is not redistributed in this repository: run
`python scripts/fetch_sherpa_onnx.py` to download it directly from the pinned
upstream release. The included sherpa-onnx license applies to that project;
downstream APK distributors must also retain the applicable notices for the
runtime's bundled native dependencies.

The existing llama.cpp notice is preserved at
[`app/src/main/assets/LICENSE-llama.cpp.txt`](app/src/main/assets/LICENSE-llama.cpp.txt).
Cloudflared and ngrok-java remain Git submodules with their own license files.
Gradle-managed dependencies retain the licenses and notices supplied by their authors.


The English John voice is a male US-English voice. Its model card identifies it as a single-speaker male voice and states that its recordings come from LibriVox under the public-domain license. The voice pack is fetched only when the user starts a voice call for the first time; it is separate from the AXIOM language model. The English speech-recognition model is a separate one-time download from Hugging Face.
