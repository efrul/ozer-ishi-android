# Open-source offline speech stack for Android (wake word, VAD, streaming ASR, TTS), with a Hebrew focus (state as of 9 Dec 2026)

Scope note: this covers wake word/KWS, VAD/endpointing, ASR, Hebrew ITN/punctuation, contextual biasing, TTS, Hebrew diacritization, and Android integration (ONNX Runtime, execution providers, 16 KB pages, licenses). The app it serves: a Java 17, Android 13+ sideloaded Hebrew assistant that already runs `ivrit-ai/zipformer2-66m-streaming-he` through ONNX Runtime Java, with its own Java fbank and greedy transducer decoder plus energy-threshold endpointing.

Date caveat: the sherpa-onnx GitHub releases page shows dates without a year. The years used below (v2.0.x = Oct–Dec 2026, v1.13.7/8 = Sep 2026) are inferred from today's date (2026-12-09) and the release order.

---

## Q1. What is the best open Hebrew on-device ASR as of December 2026 (streaming and non-streaming), and does sherpa-onnx support it directly with endpointing and hotwords?

### Takeaway
The best open Hebrew model that can actually run on a phone is still `ivrit-ai/zipformer2-66m-streaming-he`, the model the app already uses. It is a 66M-parameter streaming Zipformer2 transducer (CC-BY-4.0), and its int8 files total about 72 MB. Its reported WER on ivrit.ai's benchmarks (5.1% on eval-d1, 8.9% on eval-whatsapp, both measured streaming) is close to ivrit.ai's fine-tuned Whisper-large-v3-turbo (5.3% / 7.1%, measured offline). Whisper-turbo stays the most accurate open non-streaming model on conversational audio, but at 0.8B parameters and a 1.6 GB file it is too heavy for interactive use on mid-range phones. sherpa-onnx loads the zipformer directly: the model repo ships a `sherpa-onnx/` int8 export used with `model_type="zipformer2"`. Endpointing (trailing-blank rules) and hotwords (modified_beam_search with BPE units) are generic sherpa-onnx features for streaming transducers. Nobody has published a test of hotwords on this particular Hebrew model, so that part is unverified.

### Cited Findings

#### The current streaming leader: ivrit-ai/zipformer2-66m-streaming-he
- **What it is.** A streaming Hebrew transducer: Zipformer2, 66M parameters, causal, decoding "in 1.28 s chunks as audio arrives" (64-frame chunk, 256-frame left context). Input is 80-dim fbank at 16 kHz. Vocabulary is 1,493 SentencePiece pieces (500 English + 1,024 Hebrew), blank = 0. — [HF model card](https://huggingface.co/ivrit-ai/zipformer2-66m-streaming-he)
- **Origin.** The original model is by Yakov Kolani (thewh1teagle); ivrit.ai hosts a mirror with extra ONNX exports. It powers on-device (in-browser) transcription at live-transcribe.ivrit.ai, using int8 on WASM. It was trained with icefall (k2-fsa), fine-tuned from icefall's English streaming Zipformer (`Zengwei/icefall-asr-librispeech-streaming-zipformer-2023-05-17`), on about 20k hours of ivrit.ai audio pseudo-labeled by ivrit.ai Whisper models. — [HF model card](https://huggingface.co/ivrit-ai/zipformer2-66m-streaming-he)
- **Files and license.** The repo ships:
  - `sherpa-onnx/` with int8 encoder, decoder, joiner and `tokens.txt`;
  - `onnx/` with fp32 and fp16 exports plus `config.json` (streaming state specs);
  - `model.pt` (icefall checkpoint) and `bpe.model`.

  License: CC-BY-4.0. The base model is Apache-2.0 (icefall), and the training audio is under the ivrit.ai license. — [HF model card](https://huggingface.co/ivrit-ai/zipformer2-66m-streaming-he)
- **Exact sizes of the sherpa-onnx int8 files.** Encoder 70.48 MB, decoder 1.05 MB, joiner 0.77 MB, tokens.txt 17 KB, about 72.3 MB in total. — [HF file tree API](https://huggingface.co/api/models/ivrit-ai/zipformer2-66m-streaming-he/tree/main/sherpa-onnx)
- **Running it in sherpa-onnx.** The card documents `OnlineRecognizer.from_transducer` with `model_type="zipformer2"`, plus a flush step that appends 1.5 s of silence. It says nothing about hotwords, endpointing, or a non-streaming variant. — [HF model card](https://huggingface.co/ivrit-ai/zipformer2-66m-streaming-he)
- **Known limitations, per the card.**
  - English is weak and gets spelled letter by letter.
  - Numbers come out inconsistently, sometimes as words and sometimes as digits.

  — [HF model card](https://huggingface.co/ivrit-ai/zipformer2-66m-streaming-he)
- **Repo date.** The ivrit-ai repo was last modified 2026-10-14. — [HF API listing of ivrit-ai models](https://huggingface.co/api/models?author=ivrit-ai&limit=100&full=true)

#### Hebrew WER comparison (lower is better)
Source for every row: the WER table on the [zipformer card](https://huggingface.co/ivrit-ai/zipformer2-66m-streaming-he), which uses leaderboard normalization. The zipformer was measured streaming; the other models were measured offline (full utterance).

| Model | eval-d1 (podcast) | eval-whatsapp (volunteer phone recordings) | Type | License |
|---|---|---|---|---|
| Soniox (commercial API) | 4.8 | 9.0 | cloud | proprietary |
| **ivrit-ai/zipformer2-66m-streaming-he** | **5.1** (sherpa int8: 5.3) | **8.9** (sherpa int8: 8.8) | streaming, 66M | CC-BY-4.0 |
| ivrit-ai/whisper-large-v3-turbo | 5.3 | 7.1 | offline, 0.8B | Apache-2.0 ([HF API](https://huggingface.co/api/models?author=ivrit-ai&limit=100&full=true)) |
| parakeet-tdt-0.6b-v3-he (origin not identified) | 6.1 | 8.8 | offline, 0.6B | unknown |
| openai/whisper-large-v3-turbo (base, not fine-tuned) | 8.4 | 12.8 | offline | MIT |
| NVIDIA nemotron-3.5-asr-streaming-0.6b | 17.1 | 36.5 | streaming, 0.6B | OpenMDW-1.1 |

- **The benchmarks.**
  - ivrit-ai/eval-d1 is a podcast episode transcribed by hand to a "golden standard".
  - ivrit-ai/eval-whatsapp is freestyle WhatsApp recordings made by volunteers.
  - The leaderboard also includes SASpeech.

  — [leaderboard about.py](https://huggingface.co/spaces/ivrit-ai/hebrew-transcription-leaderboard/raw/refs%2Fpr%2F1/src/about.py)
- **Accuracy on phone-line audio.** A secondary source (a Times of Israel blog, not peer reviewed) says ivrit.ai's whisper-large-v3-turbo scored 4.8% on podcast audio but about 25% on a phone-line test. — [Times of Israel blog](https://blogs.timesofisrael.com/what-ai-really-hears-when-israelis-call/)
- **The ivrit.ai paper.** ivrit.ai's Interspeech 2025 paper describes the crowd-transcribe dataset (built with 2,100 volunteers) and a Hebrew Whisper model. — [Interspeech 2025 paper](https://www.isca-archive.org/interspeech_2025/marmor25_interspeech.pdf)

#### ivrit.ai model and dataset catalog (Dec 2026)
- **Licenses.** The org card says models are Apache-2.0 and datasets are under the "ivrit.ai License v2", which allows broad research and commercial use. — [ivrit-ai org page](https://huggingface.co/ivrit-ai)
- **Model list (23 models).**
  - whisper-v2-d4, plus ct2 and ggml exports (2024–Jan 2025);
  - whisper-large-v3 and whisper-large-v3-turbo, both 2025-05-22, with ct2 (2025-10-27), ggml (2025-05-22) and onnx (2025-12-20) exports;
  - Yiddish Whisper models (yi-whisper-*, 2025–2026);
  - pyannote diarization mirrors;
  - spkrec-ecapa-voxceleb-ggml (2026-11-18);
  - the zipformer.

  No TTS or diacritization models are listed. — [HF API listing](https://huggingface.co/api/models?author=ivrit-ai&limit=100&full=true)
- **Whisper-turbo file size.** The ivrit-ai whisper-large-v3-turbo ggml file is 1,624,555,275 bytes (about 1.62 GB, f16). No quantized variant is in that repo. — [HF file tree](https://huggingface.co/api/models/ivrit-ai/whisper-large-v3-turbo-ggml/tree/main)
- **Whisper-turbo ONNX export.** `ivrit-ai/whisper-large-v3-turbo-onnx` (Dec 2025) has no model card, and its target runtime and quantization are not stated. — [HF card](https://huggingface.co/ivrit-ai/whisper-large-v3-turbo-onnx)
- **Datasets.** They include knesset-plenums(-whisper-training), crowd-transcribe-v4, VoxKnesset, audio-v2 and eval sets. There is also `tts-arena-preferences`, about 1.01 GB, with no dataset card. — [ivrit-ai org page](https://huggingface.co/ivrit-ai); [tts-arena-preferences](https://huggingface.co/datasets/ivrit-ai/tts-arena-preferences)
- **Personalization proof of concept: Hebrish/Gefilte.**
  - It fine-tunes the zipformer with the icefall recipe on one speaker's 4.9 minutes of nikud-read sentences.
  - On 8 held-out takes, WER fell from 21.2% to 13.5% and CER from 7.7% to 3.0%, and a surname that was previously missed was recognized (2 of 2).
  - It ships sherpa-onnx int8 files. License CC-BY-4.0.
  - The author warns the sample is tiny and the result is not a general improvement.

  — [Hebrish/Gefilte](https://huggingface.co/Hebrish/Gefilte)

#### sherpa-onnx: status and the features relevant here
- **Scope.**
  - Streaming and non-streaming ASR, VAD, keyword spotting, TTS, speaker diarization and ID, punctuation, language ID, speech enhancement, forced alignment.
  - Platforms: Android, iOS, HarmonyOS, WASM and desktop.
  - Language bindings: C/C++, Python, Java, Kotlin, Go, C#, JS, Swift, Rust, Dart, Pascal.
  - NPU backends: RKNN, QNN, Ascend, Axera, OpenVINO.

  It lists prebuilt Android APKs for streaming ASR, simulated-streaming ASR, VAD, VAD + non-streaming ASR, two-pass ASR, KWS and a TTS engine. — [sherpa-onnx README](https://raw.githubusercontent.com/k2-fsa/sherpa-onnx/HEAD/README.md)
- **Latest release: v2.0.4 (09 Dec).**
  - Adds w2v-BERT 2.0 CTC, Vosk-to-ONNX export with C++ support for non-streaming Vosk models, and icefall Zapformer transducers.
  - Release assets include an Android AAR, an RKNN AAR, a JVM jar and per-platform native-lib jars.
  - "BPE hotwords are now split only around CJK characters."

  — [sherpa-onnx releases](https://github.com/k2-fsa/sherpa-onnx/releases)
- **Recent release history.**
  - v2.0.2 (19 Nov): "Hotwords can be given as tokens from tokens.txt"; QNN config exposed in the Java/Kotlin bindings; Omnilingual CTC and other new model examples.
  - v2.0.0 (23 Oct): removed espeak-ng and piper-phonemize (PR #4055); added a Kotlin OfflineDiacritization API (PR #3949, language not stated); JNI fixes for non-BMP characters.
  - v1.13.7 (01 Sep): exposes `num_trailing_blanks` in the online result JSON.

  — [releases](https://github.com/k2-fsa/sherpa-onnx/releases); [v2.0.0 release](https://github.com/k2-fsa/sherpa-onnx/releases/tag/v2.0.0)
- **Other AAR sources.** AARs are also hosted on Hugging Face (`csukuangfj/sherpa-onnx-libs`, e.g. 1.12.14, 1.10.35). The docs have a "Java for Android" section, and v1.13.5 added Maven examples for the Java API. — [search summary of HF and docs](https://huggingface.co/csukuangfj/sherpa-onnx-libs/tree/main/android); [Java API docs](https://k2-fsa.github.io/sherpa/onnx/java-api/examples.html)
- **Hotwords — which models.** Only transducer models (online and offline) support hotwords, and only with `modified_beam_search`; "greedy_search … does not support hotwords". — [sherpa-onnx hotwords docs](https://k2-fsa.github.io/sherpa/onnx/hotwords/index.html)
- **Hotwords — file format and options.**
  - One hotword per line, with an optional ` :score` at the end of the line.
  - `hotwords-score` defaults to 1.5.
  - `modeling-unit` is `cjkchar`, `bpe` or `cjkchar+bpe`.
  - BPE models need a `bpe.vocab`, generated from `bpe.model` with `script/export_bpe_vocab.py`, because sherpa-onnx doesn't bundle the sentencepiece C++ code.
  - No retraining is needed. A partial match is boosted, and the boost is cancelled if the full hotword doesn't match.

  — [hotwords docs](https://k2-fsa.github.io/sherpa/onnx/hotwords/index.html)
- **Kotlin API: config defaults.**
  - `OnlineRecognizerConfig`: decodingMethod "greedy_search", maxActivePaths 4, hotwordsFile "", hotwordsScore 1.5, ruleFsts/ruleFars "", blankPenalty 0, enableEndpoint true.
  - `OnlineModelConfig`: modelType, modelingUnit and bpeVocab default to empty; numThreads 1; provider "cpu".

  — [Kotlin OnlineRecognizer.kt](https://raw.githubusercontent.com/k2-fsa/sherpa-onnx/master/sherpa-onnx/kotlin-api/OnlineRecognizer.kt)
- **Kotlin API: signatures.** The constructor is `OnlineRecognizer(assetManager: AssetManager? = null, config)`, so models can load from APK assets or from files. `createStream(hotwords: String = "")` takes hotwords per stream. — [Kotlin OnlineRecognizer.kt](https://raw.githubusercontent.com/k2-fsa/sherpa-onnx/master/sherpa-onnx/kotlin-api/OnlineRecognizer.kt)
- **Java API (desktop jar).** `OnlineRecognizer.createStream()` takes no hotwords argument; the native helper accepts a hotwords string, but the public wrapper passes "". Other methods: isReady, decode (single or batch), isEndpoint, reset, getResult, release. It has no AssetManager constructor. — [Java OnlineRecognizer.java](https://raw.githubusercontent.com/k2-fsa/sherpa-onnx/master/sherpa-onnx/java-api/src/main/java/com/k2fsa/sherpa/onnx/OnlineRecognizer.java)
- **Endpoint rules, as defined.**
  - Rule 1: trailing silence ≥ T1 even if nothing was decoded.
  - Rule 2: trailing silence ≥ T2 after something was decoded.
  - Rule 3: utterance length ≥ T3.
  - Any one rule firing means an endpoint. "Silence" is counted as consecutive trailing **blank tokens from the decoder**, not as energy.

  — [sherpa (ncnn) endpoint docs](https://k2-fsa.github.io/sherpa/ncnn/endpoint.html)
- **Endpoint defaults in the Kotlin API.** rule1 2.4 s (non-silence not required), rule2 1.4 s (non-silence required), rule3 20 s. — [Kotlin OnlineRecognizer.kt](https://raw.githubusercontent.com/k2-fsa/sherpa-onnx/master/sherpa-onnx/kotlin-api/OnlineRecognizer.kt)

#### Other ASR candidates checked (none beats the zipformer on-device for Hebrew)
| Project | Hebrew? | Size | License (code / weights) | Android path | Source |
|---|---|---|---|---|---|
| ivrit-ai Whisper large-v3-turbo | Yes, fine-tuned; best open offline WER on eval-whatsapp | 0.8B; ggml f16 1.62 GB | Apache-2.0 | whisper.cpp (MIT; `examples/whisper.android`, Java bindings), ct2, ONNX | [HF API](https://huggingface.co/api/models?author=ivrit-ai&limit=100&full=true), [whisper.cpp](https://github.com/ggml-org/whisper.cpp) |
| NVIDIA Nemotron 3.5 ASR streaming 0.6B (released 2026-06-04) | Hebrew (he-IL) only in the "Adaptation-ready" tier, which needs fine-tuning; WER 17.1 / 36.5 per the zipformer card | 600M, cache-aware FastConformer RNN-T, chunks of 80–1120 ms | OpenMDW-1.1 | NeMo, Transformers, NeMo-Speech.cpp (GGUF); sherpa-onnx not mentioned | [HF card](https://huggingface.co/nvidia/nemotron-3.5-asr-streaming-0.6b) |
| NVIDIA Parakeet-TDT-0.6B-v3 | No: 25 European languages | 0.6B | see card | NeMo; sherpa-onnx supports Parakeet TDT | [HF card](https://huggingface.co/nvidia/parakeet-tdt-0.6b-v3), [sherpa README](https://raw.githubusercontent.com/k2-fsa/sherpa-onnx/HEAD/README.md) |
| Hebrish Sabich / Jachnun (Parakeet v2 fine-tunes) | English with romanized Hebrew words (code-switching), single speaker, gated | 0.6B | Hebrish terms | ONNX / sherpa builds | [Sabich](https://huggingface.co/Hebrish/Sabich), [Jachnun-ONNX](https://huggingface.co/Hebrish/Jachnun-ONNX) |
| Qwen3-ASR 0.6B / 1.7B | Not among the official 30 languages; community fine-tune `flowty1/qwen-asr-0.6b-he` (Apache-2.0, 0.8B, no WER published) | 0.6B+ | Apache-2.0 | sherpa-onnx supports Qwen3-ASR | [tech report](https://arxiv.org/abs/2601.21337), [flowty1 card](https://huggingface.co/flowty1/qwen-asr-0.6b-he), [releases](https://github.com/k2-fsa/sherpa-onnx/releases) |
| Meta Omnilingual ASR | 1,600+ languages; no Hebrew-specific numbers found | 300M–7B (CTC and LLM variants); 7B LLM is 30 GiB | Apache-2.0 models and code, CC-BY-4.0 data | sherpa-onnx ships a 300M CTC int8 export (2025-11-12) | [Meta blog](https://ai.meta.com/blog/omnilingual-asr-advancing-automatic-speech-recognition/), [HF card](https://huggingface.co/facebook/omniASR-LLM-7B/blob/main/README.md), [sherpa docs](https://csukuangfj.github.io/sherpa/onnx/omnilingual-asr/models.html) |
| Moonshine / Moonshine Voice | No Hebrew; "Flavors" cover Arabic, Chinese, Japanese, Korean, Ukrainian, Vietnamese | tiny/base | Streaming and English models MIT; legacy non-English non-streaming models under the non-commercial Community License | sherpa-onnx supports Moonshine | [license docs](https://moonshine-voice.readthedocs.io/en/latest/license/), [Flavors paper](https://arxiv.org/abs/2509.02523) |
| Vosk | No Hebrew model found in this research; sherpa-onnx v2.0.4 adds Vosk-to-ONNX export | — | Apache-2.0 | — | [releases](https://github.com/k2-fsa/sherpa-onnx/releases) |

- **Whisper memory (whisper.cpp README), disk / RAM.**

  | Model | Disk | RAM |
  |---|---|---|
  | tiny | 75 MiB | ~273 MB |
  | base | 142 MiB | ~388 MB |
  | small | 466 MiB | ~852 MB |
  | medium | 1.5 GiB | ~2.1 GB |
  | large | 2.9 GiB | ~3.9 GB |

  whisper.cpp also supports integer quantization (e.g. q5_0) and Silero-VAD (`--vad`). — [whisper.cpp README](https://github.com/ggml-org/whisper.cpp)
- **Phone speed data point.** Arm's INT8 LiteRT build of Whisper **large-v3** (not turbo) on a flagship vivo X300 (C1-Ultra/Premium/Pro CPU cores, Android 16, XNNPACK + KleidiAI) reaches RTFx 0.88× (0.04× in FP32). That means slower than real time even on a 2025/26 flagship CPU. Model size is 1.49 GB and peak memory 5.6 GB. — [Arm/whisper-large-v3-int8-litert](https://huggingface.co/Arm/whisper-large-v3-int8-litert)
- **Qualcomm.** Qualcomm AI Hub says Whisper large-v3-turbo is "currently not supported on any Mobile chipset", although separate decoder-only profiling jobs exist. — [Qualcomm AI Hub](https://aihub.qualcomm.com/mobile/models/whisper_large_v3_turbo)

#### Hebrew inverse text normalization (spoken numbers → digits) and punctuation
- **Hebrew ITN exists.** NVIDIA's NeMo-text-processing has Hebrew ITN: an `he` directory among 18 ITN languages. Its taggers cover cardinal, date, decimal, measure, ordinal, punctuation, time, whitelist and word. — [NeMo-text-processing ITN dir](https://github.com/NVIDIA/NeMo-text-processing/tree/main/nemo_text_processing/inverse_text_normalization); [he/taggers](https://github.com/NVIDIA/NeMo-text-processing/tree/main/nemo_text_processing/inverse_text_normalization/he/taggers)
- **How NeMo ITN is built and licensed.** The grammars are WFSTs written in Python with Pynini and deployed through the Sparrowhawk C++ framework. The package is Apache-2.0. — [NeMo TN/ITN docs](https://docs.nvidia.com/nemo-framework/user-guide/latest/nemotoolkit/nlp/text_normalization/intro.html); [repo](https://www.github.com/NVIDIA/NeMo-text-processing)
- **sherpa-onnx can apply rule FSTs to streaming output.** The official example builds a streaming `OnlineRecognizer` with `rule_fsts="./itn_zh_number.fst"` to turn Chinese number words into digits. The Kotlin config exposes the same `ruleFsts`/`ruleFars` fields. — [ITN online example](https://raw.githubusercontent.com/k2-fsa/sherpa-onnx/master/python-api-examples/inverse-text-normalization-online-asr.py); [Kotlin config](https://raw.githubusercontent.com/k2-fsa/sherpa-onnx/master/sherpa-onnx/kotlin-api/OnlineRecognizer.kt)

### Inferences
- **Streaming.** The zipformer is the right model to keep. No open Hebrew streaming model published by Dec 2026 beats it. Nemotron 3.5 is far worse on Hebrew until someone fine-tunes it, and Whisper-family models are not streaming.
- **Non-streaming / on-device.** ivrit-ai whisper-large-v3-turbo is the accuracy ceiling for open models. Encoder size, the 1.6 GB file, and Arm's large-v3 figures (slower than real time on a flagship) make it impractical as a primary engine on mid-range phones. It is only realistic as an optional second pass for long dictation on high-end devices, or as a desktop/server tool.
- **sherpa-onnx compatibility.** The model's `sherpa-onnx/` folder is exactly the format sherpa-onnx's OnlineRecognizer expects, so switching from the custom Java decoder needs no re-export.
- **Hotwords.** They should work in principle with `modelingUnit="bpe"` plus a `bpe.vocab` exported from the repo's `bpe.model`, or since v2.0.2 by giving token sequences straight from `tokens.txt`. The v2.0.4 change to BPE hotword splitting suggests non-CJK BPE hotwords were recently being fixed, so test this with Hebrew before relying on it.
- **Per-stream hotwords from Java.** These need the Kotlin-API classes, which Java code can call through the AAR, because the plain Java wrapper drops the hotwords string.
- **Endpoint resolution.** Trailing-blank endpointing is tied to the 1.28 s chunk: the decoder only emits new frames once per chunk. Endpoints therefore land on roughly 1.28 s boundaries, which is coarser than the app's 0.9 s option. A frame-level VAD (Q4) gives finer and more noise-robust timing.
- **ITN path.** Compile NeMo's Hebrew ITN grammar into an FST and load it via `ruleFsts`. Feasibility is untested: NeMo uses a classify+verbalize pipeline, while sherpa's example uses a single rewrite FST. Alternatively, keep or extend a Java number parser; the old app already has `HebNum`.

### Gaps
- No current snapshot of the full ivrit.ai Hebrew leaderboard: the Gradio app didn't render. The WER table comes from the zipformer card, as of its 2026-10-14 update.
- I couldn't identify the origin, license or weights of "parakeet-tdt-0.6b-v3-he" listed on the zipformer card.
- No published RTF, latency or RAM figures for the 66M zipformer (int8) on mid-range Android CPUs, and none for whisper.cpp with large-v3-turbo on phones.
- Unknown whether the zipformer outputs punctuation (its card doesn't say). No open Hebrew punctuation-restoration model for sherpa-onnx was found; sherpa's punctuation models are listed generically and not for Hebrew.
- No official Hebrew Vosk model, and no Hebrew-specific WER for Omnilingual ASR or Meta MMS ASR. MMS ASR's license wasn't verified.
- sherpa-onnx's Whisper runtime doesn't support hotwords (transducers only). Whether it accepts a Whisper initial prompt wasn't verified.

---

## Q2. Is there a usable open-source Hebrew wake word / KWS approach? (incl. always-on feasibility on Android 13–16)

### Takeaway
There is no ready-made open Hebrew wake-word model. Porcupine is not an option: Hebrew isn't among its listed languages, its free tier was announced as discontinued from 30 June 2026, and its SDK won't run without an online-validated AccessKey. Three open paths remain:
- **sherpa-onnx open-vocabulary KWS.** Technically the closest fit, but its pretrained KWS models are only Chinese and English (about 3.3M params). A Hebrew KWS transducer would have to be trained with icefall, or the Hebrew 66M ASR transducer used as an untested, heavy stand-in.
- **openWakeWord or microWakeWord custom models.** These would be trained on synthetic Hebrew TTS clips plus real recordings. The only available Hebrew TTS voices are non-commercial.
- **A VAD-gated "wake phrase" check using the existing zipformer.**

Always-on listening on Android 13–16 is possible for a sideloaded app only as a microphone-type foreground service with a permanent notification and the mic privacy indicator. That service must be started while the app is visible (or from a notification or widget). It can't be started from BOOT_COMPLETED on Android 14+, and the DSP hotword APIs (HotwordDetectionService/AlwaysOnHotwordDetector) are reserved for privileged or preinstalled apps.

### Cited Findings

#### Comparison of wake-word / KWS options
| Option | Status / version | License (code / models) | Hebrew | Android integration | Source |
|---|---|---|---|---|---|
| **sherpa-onnx KWS** | Pretrained models: `kws-zipformer-zh-en-3M-2025-12-20`, `wenetspeech-3.3M-2024-01-01` (zh), `gigaspeech-3.3M-2024-01-01` (en) | Apache-2.0 code; models per k2 | No Hebrew KWS model | Prebuilt KWS APK; Java/Kotlin bindings | [KWS docs](https://k2-fsa.github.io/sherpa/onnx/kws/index.html) |
| **openWakeWord** | Latest listed release v0.6.0, 11 Feb 2024 (stale) | Code Apache-2.0; pretrained models CC BY-NC-SA 4.0 | Officially English only, because the training TTS is English | No official Android library; community Android app "HAwake" uses openWakeWord ONNX | [README](https://raw.githubusercontent.com/dscripka/openWakeWord/HEAD/README.md), [HF models](https://huggingface.co/davidscripka/openwakeword), [HAwake](https://github.com/IT-BAER/hawake-wakeword) |
| **microWakeWord** (OHF-Voice) | Active; targets ESPHome microcontrollers (TFLite Micro) | Apache-2.0 per repo listing (not re-verified) | No; training notebooks generate positives with Piper TTS | No Android path documented; would need the TFLite interpreter | [ESPHome docs](https://esphome.io/components/micro_wake_word.html), [HA Colab thread](https://community.home-assistant.io/t/colab-notebooks-to-train-your-custom-openwakeword-or-microwakeword/1026635) |
| **Porcupine (Picovoice)** | Free tier announced as discontinued 30 Jun 2026 | Proprietary engine; AccessKey required | Listed languages: English, Mandarin, French, German, Italian, Japanese, Korean, Portuguese, Spanish; others "for commercial customers on a case-by-case basis" | Android SDK exists | [GitHub README](https://github.com/Picovoice/porcupine), [HA forum thread](https://community.home-assistant.io/t/fyi-picovoice-confirmed-free-tier-accesskeys-will-stop-working-after-june-30-2026/1012744) |
| **Snowboy** (Kitt.AI) | Service shut down; community forks (seasalt-ai) and a rewrite ("Snowman") | — | — | — | [Snowman README](https://github.com/sveinbjornt/snowman/blob/master/README.md), [MagicMirror forum](https://forum.magicmirror.builders/post/118814) |
| **Mycroft Precise** | Snap listing warns it "might be unmaintained"; an OpenVoiceOS community plugin exists | Apache-2.0 | — | — | [Snapcraft](https://snapcraft.io/install/mycroft-precise/arch), [OVOS plugin](https://github.com/OpenVoiceOS/ovos-wake-word-plugin-precise) |

#### sherpa-onnx KWS details
- **How it works.** "The model itself is actually a tiny ASR" restricted to given keywords, so no retraining is needed for new keywords. It uses a beam-search decoder. — [KWS docs](https://k2-fsa.github.io/sherpa/onnx/kws/index.html)
- **Tuning knobs.** Each keyword has a boosting score (higher triggers more easily) and a trigger threshold between 0 and 1 (lower triggers more easily). — [KWS docs](https://k2-fsa.github.io/sherpa/onnx/kws/index.html)
- **Keywords file format.** One keyword per line, as space-separated tokens with `:score` and `#threshold`, e.g. `▁HE LL O ▁WORLD :1.5 #0.35`. `sherpa-onnx-cli text2token` supports bpe, cjkchar and pinyin token types. — [KWS docs](https://k2-fsa.github.io/sherpa/onnx/kws/index.html)
- **Model internals.** A third-party card describes the KWS model as a streaming Zipformer2 transducer with "context graph + transducer keyword beam search". — [openEuler/sherpa-kws card](https://huggingface.co/openEuler/sherpa-kws)
- **Undocumented points.** The docs don't say whether a general ASR transducer can be used as a KWS model, and they give no guidance on training a KWS model for a new language. — [KWS docs](https://k2-fsa.github.io/sherpa/onnx/kws/index.html)

#### openWakeWord / microWakeWord details
- **openWakeWord architecture.** A fixed ONNX melspectrogram, a frozen shared speech-embedding backbone (Google's), and a small classifier.
- **openWakeWord performance and accuracy.** One Raspberry Pi 3 core runs 15–20 models in real time. The targets are under 5% false rejects and under 0.5 false accepts per hour.
- **openWakeWord training.** Custom models train from synthetic TTS speech; the basic Colab takes under an hour. About 30,000 hours of negative data were used for the official models.

  — [openWakeWord README](https://raw.githubusercontent.com/dscripka/openWakeWord/HEAD/README.md)
- **License of custom openWakeWord models.** Whether they inherit the non-commercial terms is unclear. One community pipeline warns that ACAV100M features are CC-BY-NC-SA. Another says it uses the Apache-2.0 upstream melspectrogram and embedding models. — [search summary of community sources](https://github.com/IT-BAER/hawake-wakeword); [openwakeword-train tool thread](https://community.home-assistant.io/t/tool-openwakeword-train-train-your-own-wake-words-locally-tts-examples-real-mic-negatives-onnx-tflite-export/1026289)
- **Trainer outputs.** Community trainers in 2026 can export openWakeWord models as ONNX or TFLite from TTS examples plus real-microphone negatives. — [HA tool thread](https://community.home-assistant.io/t/tool-openwakeword-train-train-your-own-wake-words-locally-tts-examples-real-mic-negatives-onnx-tflite-export/1026289)

#### Porcupine (Picovoice) status
- **Free tier ended.** A Home Assistant forum thread posted 4 June 2026 reports Picovoice's email: the Free Tier is discontinued on 30 June 2026 and Free-Tier AccessKeys are disabled. A Picovoice reply in the thread says "There is no non-commercial tier planned" and "The SDK does not run without a valid key", which is checked at engine start. — [HA forum thread](https://community.home-assistant.io/t/fyi-picovoice-confirmed-free-tier-accesskeys-will-stop-working-after-june-30-2026/1012744)
- **Conflicting sources.** Picovoice's pricing page reportedly still advertises a "Forever-Free Plan". A Picovoice blog post claims Porcupine covers 17 languages, against 9 in the README. — [pricing](https://picovoice.ai/pricing); [Picovoice blog](https://picovoice.ai/blog/multilingual-voice-user-interfaces)
- **Online validation.** Picovoice engines call home to validate the AccessKey and enforce plan limits, even though recognition itself runs offline. — [Picovoice FAQ (via search summary)](https://picovoice.ai/docs/faq/general)

#### Always-on listening on Android 13–16
- **Background start limits.** Apps targeting Android 12+ can't start foreground services from the background except in listed cases. Even within those cases, a service that needs a *while-in-use* permission (camera, microphone, location) can't be *created* while the app is in the background. — [Android FGS background-start restrictions](https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start)
- **Android 14+ check.** On Android 14+, creating a `microphone`-type FGS checks that RECORD_AUDIO is currently held. If the app is in the background, that throws a SecurityException. — [same page](https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start)
- **Exemptions from while-in-use limits.** The service is started by a system component; through app-widget or notification interaction; by a PendingIntent from a visible app; by a device-owner DPC; **by an app that provides the `VoiceInteractionService`**; or by an app holding START_ACTIVITIES_FROM_BACKGROUND. — [same page](https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start)
- **Boot.** Apps targeting Android 14 (API 34)+ can't start a microphone FGS from a BOOT_COMPLETED receiver. Android 15 extends this to camera, mediaPlayback and phoneCall. — [Android 15 FGS type changes](https://developer.android.com/about/versions/15/changes/foreground-service-types)
- **User-visible privacy controls.** On Android 12+, a status-bar icon appears whenever an app uses the microphone or camera, and users can turn off microphone access for all apps from Quick Settings. — [Android 12 behavior changes](https://developer.android.com/about/versions/12/behavior-changes-all)
- **Low-power hotword APIs are closed to third parties.**
  - `MANAGE_HOTWORD_DETECTION` is "internal|preinstalled", and configuring HotwordDetectionService is limited to preinstalled apps.
  - Binding HotwordDetectionService requires a signature-level permission.
  - AlwaysOnHotwordDetector requires CAPTURE_AUDIO_HOTWORD.

  — [AOSP CTS commit](https://android.googlesource.com/platform/cts/+/2758cc212a2%5E%21); [/e/OS framework commit (AOSP-derived)](https://gitlab.e.foundation/e/os/android_frameworks_base/-/commit/0a169c615d58e49f8e9441105339648bf4f4592e); [AOSP VoiceInteractionService sample README](https://android.googlesource.com/platform/development/+show/443c89032/samples/VoiceInteractionService/README.md)

### Inferences
- **Most practical near-term Hebrew wake path, with no training: VAD-gated phrase check.**
  - Keep a cheap VAD running in a microphone FGS (Silero: under 1 ms per 32 ms chunk; TEN VAD: RTF about 0.05 on low-end phones; see Q4).
  - Only when speech is detected, run the existing streaming zipformer for 1–2 chunks and check whether the transcript starts with the wake phrase.
  - CPU is near zero during silence. The costs are about 1.3–2.6 s of latency for the 1.28 s chunks, and false accepts that a confidence check would have to control.
- **Most "proper" open path: train a small Hebrew KWS transducer.**
  - Use icefall's KWS-style recipe on ivrit.ai data, whose ivrit.ai License v2 permits commercial use, and run it with sherpa-onnx's KeywordSpotter.
  - This keeps the open-vocabulary benefit: users can rename the wake word without retraining.
  - The effort is significant, and no public recipe for Hebrew was found.
- **Using the 66M Hebrew ASR transducer as a KWS model.** Its architecture is the same family (Zipformer2 transducer) as the KWS models, so this may load. It is about 20× larger than the 3.3M KWS models, so it suits always-on use poorly unless VAD-gated. Untested.
- **openWakeWord/microWakeWord for a fixed Hebrew phrase.** Feasible, but synthetic positives would come from the non-commercial Hebrew TTS voices (Phonikud/Piper, Kokoro-Hebrew, MMS-TTS heb; see Q3). Add real user recordings for robustness. openWakeWord upstream has been stale since Feb 2024.
- **Becoming the default digital assistant.** The FGS rules exempt services started by "an app which provides the VoiceInteractionService". If the user sets the app as default digital assistant, it might restart a mic FGS from the background, for example after process death. Whether a sideloaded app can be picked as default assistant and gain this exemption on Android 13–16 needs device testing. The privileged hotword APIs stay unavailable either way.
- **Boot.** A mic FGS can't come up at boot (Android 14+). After a reboot, listening must resume from a user action: a notification action, widget, QS tile, or opening the app.

### Gaps
- No measured battery-drain numbers were found for always-on wake word on Android phones, whether openWakeWord, sherpa KWS or VAD gating.
- No official Picovoice notice was found. The shutdown evidence is a forum thread quoting Picovoice's email and reply, and the pricing page conflicts with it.
- The microWakeWord license and repo status weren't re-verified directly.
- There is no published Hebrew wake-word dataset or model and no Hebrew KWS recipe. False-accept/false-reject rates for any Hebrew approach are unknown.

---

## Q3. Is there a usable open-source Hebrew TTS that runs offline on Android — quality, size, license?

### Takeaway
Yes technically, but not with permissive licensing. The strongest open on-device-class Hebrew TTS is the Phonikud project (Interspeech 2026): a Hebrew G2P that adds diacritics plus stress and vocal-shva marks, then outputs IPA. It comes with Piper-format ONNX voices of about 63.5 MB each ("shaul", "michael") and heavier StyleTTS2-light checkpoints. A Kokoro-82M Hebrew fine-tune also exists. All of these voices are **non-commercial**, because they are trained on SASPEECH or ILSpeech, which are NC. The Phonikud diacritizer ONNX is about 308 MB, which dominates the footprint. Meta's MMS-TTS Hebrew is also CC-BY-NC. sherpa-onnx's TTS engine APKs don't include Hebrew, and sherpa-onnx has no Hebrew G2P. For a sideloaded personal app, "system TTS by default + optional Phonikud/Piper voice download" is feasible. For anything commercial, no open Hebrew voice qualifies.

### Cited Findings

#### Hebrew TTS options
| Project | What it is | Size | License | Android / offline | Source |
|---|---|---|---|---|---|
| **Phonikud G2P** (Kolani, Melichov, Calev, Alper; arXiv 2506.12311 v1 Jun 2025, v4 2 Jul 2026; Interspeech 2026) | Text → diacritics incl. stress and vocal shva → IPA → audio. Works with real-time TTS such as Piper. Runs "on a Raspberry Pi and other edge devices", with "low-latency screen reader support, even offline". TTS can be fine-tuned "with as little as 2 hours of data". | Diacritizer `phonikud-1.0.int8.onnx` = 307.8 MB | Code CC BY 4.0 (GitHub README); HF `phonikud-onnx` tagged MIT (inconsistent) | Python + ONNX; no Android or sherpa mention | [project page](https://phonikud.github.io/), [arXiv](https://arxiv.org/abs/2506.12311), [GitHub](https://github.com/phonikud/phonikud), [HF tree](https://huggingface.co/api/models/Phonikud/phonikud-onnx/tree/main), [HF models API](https://huggingface.co/api/models?author=Phonikud&limit=100) |
| **Phonikud TTS checkpoints** | `shaul.onnx`, `michael.onnx`, `model.onnx`, `shaul_whisper_heb_ipa1.onnx` (+ `model.config.json`); StyleTTS2-light `.pth` checkpoints (saspeech, ranspeech) | ~63.5 MB per ONNX voice; StyleTTS2-light 1.6 GB `.pth` | "non commercial (cc-nc)" | ONNX | [HF card](https://huggingface.co/Phonikud/phonikud-tts-checkpoints), [HF tree](https://huggingface.co/api/models/Phonikud/phonikud-tts-checkpoints/tree/main) |
| **Kokoro Hebrew** (`avris/kokoro-hebrew-saspeech`; ONNX export `thewh1teagle/kokoro-hebrew-nc`) | Kokoro-82M fine-tuned on SASPEECH (~20 h automatic subset, then ~4 h gold subset); phonikud G2P; voice `he_shaul` | MLX quant 164 MB; ONNX size not stated | Non-commercial (SASPEECH terms; also bans political or broadcast use) | kokoro-onnx compatible | [avris card](https://huggingface.co/avris/kokoro-hebrew-saspeech), [thewh1teagle export](https://huggingface.co/thewh1teagle/kokoro-hebrew-nc) |
| **MMS-TTS heb** (Meta) | VITS, character-based (one of about 1,100 MMS-TTS languages) | small (VITS) | CC-BY-NC-4.0 | Repack "pre configured … for use with sherpa-onnx" exists | [facebook/mms-tts-heb](https://huggingface.co/facebook/mms-tts-heb/commits/main), [thewh1teagle/mms-tts-heb](https://huggingface.co/thewh1teagle/mms-tts-heb) |
| Other community Hebrew TTS | Matcha-TTS Hebrew+English (IPA input, 22.05 kHz); Mixer-TTS Hebrew/English IPA fine-tune; voxtream2-he | — | not verified | ONNX (Matcha) | [matcha-tts](https://huggingface.co/thewh1teagle/matcha-tts), [mixer-tts](https://huggingface.co/thewh1teagle/mixer-tts), [voxtream2-he](https://huggingface.co/flowty1/voxtream2-he) |
| **HebTTS** (HUJI, Interspeech 2024) | Language-model (discrete-token) Hebrew TTS that needs no diacritics | not verified (project page returned 503) | not verified | Unlikely on-device (LM-based) | [arXiv 2407.12206](https://arxiv.org/abs/2407.12206), [project page](https://pages.cs.huji.ac.il/adiyoss-lab/HebTTS) |

- **Datasets: all speech data is NC.** ILSpeech and SASPEECH are non-commercial. phonikud-data (nikud and phonetics) and phonikud-phonemes-data are "CC-4.0". — [phonikud GitHub](https://github.com/phonikud/phonikud)
- **SASPEECH.** A roughly 30-hour single-speaker Hebrew corpus. — [SASPEECH paper, Interspeech 2023](https://www.isca-archive.org/interspeech_2023/sharoni23_interspeech.pdf); [search summary](https://huggingface.co/thewh1teagle/kokoro-hebrew-nc)
- **Renikud (IEEE SLT 2026).** A follow-up audio-supervised Hebrew G2P trained on 1.52M sentences from about 1.7k hours of speech. It predicts consonant, vowel and stress per letter and reports improvements over prior baselines (no numbers on the page). Code is at github.com/thewh1teagle/renikud; license and size aren't stated. — [renikud.github.io](https://renikud.github.io/)
- **ivrit.ai Hebrew TTS arena.** ivrit.ai runs one (Space `ivrit-ai/TTS-Arena-Hebrew`) and publishes vote data (`tts-arena-preferences`). The model list and rankings couldn't be retrieved. — [dataset](https://huggingface.co/datasets/ivrit-ai/tts-arena-preferences); [Space](https://huggingface.co/spaces/ivrit-ai/TTS-Arena-Hebrew)

#### Hebrew diacritization (nikud), which drives TTS quality
- **Dicta's nikud model.** `dicta-il/dictabert-large-char-menaked` is an open BERT-based model that adds nikud. License CC BY 4.0. It is not intended for Biblical, Rabbinic, premodern or poetic Hebrew. A third-party `dicta-onnx` exists, not affiliated with Dicta. — [HF card](https://huggingface.co/dicta-il/dictabert-large-char-menaked)
- **Phonikud and Dicta.** Phonikud's README credits Dicta's diacritics model; its diacritizer is an ONNX model of about 308 MB. — [phonikud GitHub](https://github.com/phonikud/phonikud); [HF tree](https://huggingface.co/api/models/Phonikud/phonikud-onnx/tree/main)

#### sherpa-onnx TTS and Android system engines
- **What sherpa-onnx TTS supports.** Piper (VITS), Matcha, Kokoro, Kitten, Supertonic, ZipVoice and Pocket TTS. Its TTS-engine APK list covers dozens of languages; no Hebrew ("heb") appeared in the portion read. — [README](https://raw.githubusercontent.com/k2-fsa/sherpa-onnx/HEAD/README.md); [TTS engine APK page](https://k2-fsa.github.io/sherpa/onnx/tts/apk-engine.html)
- **Recent sherpa-onnx TTS changes.**
  - v2.0.0 removed espeak-ng and piper-phonemize from sherpa-onnx.
  - v2.0.4 added a Vietnamese Piper lexicon and a text-normalization FST.
  - v2.0.3 made the "Pali" engine work as system TTS.

  — [v2.0.0](https://github.com/k2-fsa/sherpa-onnx/releases/tag/v2.0.0); [releases](https://github.com/k2-fsa/sherpa-onnx/releases)
- **System engines with Hebrew.**
  - Samsung's TTS engine offers a downloadable Hebrew voice.
  - Organic Maps' FAQ lists Hebrew under Vocalizer (Nuance).
  - Google's Hebrew status wasn't confirmed: a 2022 Google post covers 67 languages without naming Hebrew, and an undated forum post says Google lacks Hebrew.

  — [Samsung support](https://www.samsung.com/us/support/answer/ANS00092523/); [Organic Maps FAQ](https://organicmaps.app/faq/text-to-speech-android-tts/); [Google blog 2022](https://android-developers.googleblog.com/2022/09/listen-to-our-major-text-to-speech-upgrades-for-64-bit-devices.html); [MIT App Inventor forum](https://community.appinventor.mit.edu/t/hebrew-text-to-speech-request/18206)

### Inferences
- **Likely architecture of the Phonikud voices.** The ~63.5 MB ONNX voices with `model.config.json` match Piper "medium" VITS in size and format, consistent with the project's "works with … Piper" claim. That makes them runnable with ONNX Runtime Java directly: feed phoneme IDs from the config, get 22.05 kHz audio.
- **The real cost is the front end.** Raw Hebrew needs the about 308 MB diacritizer before G2P. With a Piper voice that is about 370 MB of models and several hundred MB of RAM. That is likely acceptable on 8 GB+ devices but heavy on mid-range ones, and it competes with the ASR model for memory.
- **Licensing for distribution.** Every open Hebrew voice found is NC. Shipping one inside an APK distributed to others is legally constrained. The safest pattern is an optional, user-initiated download labelled "personal/non-commercial use", keeping system TTS as the default.
- **sherpa-onnx for Hebrew TTS.** It is not a turnkey path. espeak-ng was removed in v2.0.0 (and espeak's Hebrew without nikud is poor anyway), Hebrew isn't in the engine APKs, and no Hebrew G2P is built in. Hebrew would need the app to do G2P itself (Phonikud ONNX) and pass phonemes or IDs to the model. Whether the new Kotlin OfflineDiacritization API targets Hebrew is unknown; see Gaps.
- **Diacritizer licenses.** DictaBERT-char-menaked (CC BY 4.0) is the permissively licensed diacritizer. Phonikud's code is CC BY 4.0 too. The non-commercial restriction comes from the **voices**, not the G2P.

### Gaps
- No measured on-device latency, RTF or RAM for Phonikud + Piper on Android.
- No MOS or arena rankings retrieved for open Hebrew voices against system voices (Samsung, Google, Vocalizer, "Aharon").
- HebTTS details (weights, license, size) weren't verified because the page returned 503.
- eSpeak NG's Hebrew quality and RHVoice's Hebrew availability weren't researched. A lightweight diacritizer (for example "Nakdimon", much smaller than 308 MB) wasn't researched.
- The language and model behind sherpa-onnx's Kotlin `OfflineDiacritization` API (PR #3949) are unknown.
- ILSpeech's size in hours wasn't found.

---

## Q4. Concrete improvements for the app: VAD-based endpointing, contact-name biasing, partial results, hybrid ASR (plus integration: VAD choice, ORT EPs, 16 KB pages, memory, licenses)

### Takeaway
The best-value changes, in order:
1. Replace the energy-threshold endpoint with a neural VAD. Silero VAD v6.x (MIT, about 2 MB, under 1 ms per chunk) is the default choice; TEN VAD (about 0.3 MB) has a restrictive "Apache-2.0 + conditions" license. Combine the VAD with the decoder's trailing blanks.
2. Add contact- and app-name biasing through transducer hotwords (modified_beam_search with an Aho-Corasick context graph). Get there either by adopting sherpa-onnx's AAR (Kotlin API, per-stream hotwords) or by porting modified beam search and the context graph into the existing Java decoder.
3. Surface partial results per 1.28 s chunk.
4. Add Hebrew ITN using NeMo's Hebrew grammars, or extend the app's own number parser.
5. Keep hybrid ASR simple: the zipformer as the primary engine, the system SpeechRecognizer as a fallback, and an optional heavy offline second pass only on high-end devices.

### Cited Findings

#### VAD comparison
| VAD | Version / date | License | Size | Frame | Speed | Android | Source |
|---|---|---|---|---|---|---|---|
| **Silero VAD** | v6.0 (2025-08-25), v6.2 (2025-12-10, "ifless" ONNX), **v6.3 (2026-11-23)**, which removes `silero_vad_half.onnx` and others | MIT | ~260K params; JIT ~2 MB; ONNX 2.22 MB | 30+ ms chunks (512 samples at 16 kHz); 8/16 kHz | under 1 ms per chunk on one CPU thread; trained on 6,000+ languages | Via ORT; community Java example; android-vad library | [wiki versions](https://github.com/snakers4/silero-vad/wiki/Version-history-and-Available-Models), [README](https://github.com/snakers4/silero-vad), [TEN size table](https://github.com/TEN-framework/ten-vad) |
| **TEN VAD** (Agora) | ONNX released Jun 2025; integrated in sherpa-onnx Jul 2025; Java Nov 2025 | **Apache 2.0 "with additional conditions"**: may not be deployed "in a way that competes with Agora's offerings"; only for "your benefit and the benefit of your direct End Users"; derivative works stay under this license | ONNX 315 KB; Android lib 373 KB (v7a) / 532 KB (v8a) | 10 or 16 ms hops (160/256 samples), 16 kHz | RTF 0.057 (Galaxy J6+), 0.049 (Oppo A3s), 0.005 (iPhone 8); claims better precision than Silero and WebRTC and faster speech-to-silence transitions | arm64-v8a and armeabi-v7a, C and Java API | [GitHub](https://github.com/TEN-framework/ten-vad), [LICENSE](https://raw.githubusercontent.com/TEN-framework/ten-vad/main/LICENSE), [HF](https://huggingface.co/TEN-framework/ten-vad) |
| **WebRTC VAD** | (GMM) | BSD | 158 KB (in android-vad) | 10/20/30 ms | Fast; less accurate in noise | android-vad (API 21+) | [android-vad](https://github.com/gkonovalov/android-vad) |
| **android-vad** (wrapper library) | v2.0.10 | MIT | — | WebRTC / Silero (512/1024/1536 samples at 16 kHz) / Yamnet | Silero speed "very close to WebRTC" | JitPack `com.github.gkonovalov.android-vad:{webrtc,silero,yamnet}:2.0.10`; Silero needs API 24 | [GitHub](https://github.com/gkonovalov/android-vad) |

- **Silero's latency at transitions.** TEN VAD's README says Silero has a delay of "several hundred milliseconds" at speech-to-non-speech transitions and can miss short pauses. This is a competitor's claim. — [TEN VAD README](https://github.com/TEN-framework/ten-vad)
- **Recommended timing defaults.** android-vad recommends Silero at 16 kHz with 512-sample frames, NORMAL mode, 300 ms silence and 50 ms speech. — [android-vad](https://github.com/gkonovalov/android-vad)
- **VAD inside sherpa-onnx.** The README names only Silero VAD; TEN VAD's repo says it was integrated into sherpa-onnx in July 2025. v2.0.2 fixed "VAD flush dropping samples", and v2.0.0 fixed a long-stream VAD crash. — [sherpa README](https://raw.githubusercontent.com/k2-fsa/sherpa-onnx/HEAD/README.md); [TEN VAD](https://github.com/TEN-framework/ten-vad); [releases](https://github.com/k2-fsa/sherpa-onnx/releases)
- **Decoder-side endpointing.** sherpa-onnx's endpoint rules are decoder-based (trailing blanks): rule2 defaults to 1.4 s after speech and rule1 to 2.4 s with no speech. `num_trailing_blanks` is exposed in online results since v1.13.7. — [endpoint docs](https://k2-fsa.github.io/sherpa/ncnn/endpoint.html); [Kotlin config](https://raw.githubusercontent.com/k2-fsa/sherpa-onnx/master/sherpa-onnx/kotlin-api/OnlineRecognizer.kt); [releases](https://github.com/k2-fsa/sherpa-onnx/releases)

#### Contextual biasing for contacts and app names
- **Engine support.** Hotwords work only with transducers plus modified_beam_search, with per-hotword scores (`:score`) and a global `hotwordsScore` (default 1.5). Kotlin `createStream(hotwords)` sets hotwords per stream. Since v2.0.2 hotwords can be given as token sequences from tokens.txt. — [hotwords docs](https://k2-fsa.github.io/sherpa/onnx/hotwords/index.html); [Kotlin API](https://raw.githubusercontent.com/k2-fsa/sherpa-onnx/master/sherpa-onnx/kotlin-api/OnlineRecognizer.kt); [releases](https://github.com/k2-fsa/sherpa-onnx/releases)
- **Fine-tuning as an alternative.** Fine-tuning on a few minutes of one speaker taught the zipformer an unseen surname (0 of 2 → 2 of 2 on held-out takes). This shows adaptation works but is heavy compared with runtime hotwords. — [Hebrish/Gefilte](https://huggingface.co/Hebrish/Gefilte)

#### Hybrid and two-pass in sherpa-onnx
- **Prebuilt patterns.** sherpa-onnx ships Android APKs for **two-pass ASR** (a streaming first pass with a non-streaming second pass), **VAD + non-streaming ASR**, and **simulated-streaming ASR**. — [README APK links](https://raw.githubusercontent.com/k2-fsa/sherpa-onnx/HEAD/README.md)
- **Whisper language selection.** Whisper per-stream language support was added in v2.0.2. — [releases](https://github.com/k2-fsa/sherpa-onnx/releases)

#### Integration: ONNX Runtime on Android
- **XNNPACK.** The XNNPACK EP ships in the Maven `onnxruntime-android` package, but it must be registered explicitly. Recommended setup: XNNPACK threads = physical cores, ORT intra-op pool = 1, intra-op spinning disabled (benchmark if many ops fall back to CPU). It accelerates Conv, Gemm, MatMul and some QLinear ops. — [ORT XNNPACK EP docs](https://onnxruntime.ai/docs/execution-providers/Xnnpack-ExecutionProvider.html)
- **NNAPI.** NNAPI was deprecated in Android 15. Google points developers to LiteRT (TFLite) in Play services with the GPU delegate. — [NNAPI migration guide](https://developer.android.com/ndk/guides/neuralnetworks/migration-guide)
- **QNN.** sherpa-onnx exposes QNN (Qualcomm NPU) configuration in its Java/Kotlin bindings for QNN-capable models (v2.0.2) and lists QNN among supported NPUs. — [releases](https://github.com/k2-fsa/sherpa-onnx/releases); [README](https://raw.githubusercontent.com/k2-fsa/sherpa-onnx/HEAD/README.md)
- **16 KB pages: requirement.** Apps targeting Android 15+ must support 16 KB pages on 64-bit devices. The fix for native libs is `-Wl,-z,max-page-size=16384` (NDK r27+ has a flexible option). The page reportedly says Play updates lacking support are blocked from 1 Feb 2027; this deadline matters for Play, not for sideloading. — [Android 16 KB docs](https://developer.android.com/guide/practices/page-sizes); [16kb-page-size](https://developer.android.com/16kb-page-size)
- **16 KB pages: ONNX Runtime.** A fix making `libonnxruntime4j_jni.so` 16 KB-compatible on ARM64 was merged (PR #24947). No official ORT release note naming the first compliant version was found. — [PR #24947](https://app.semanticdiff.com/gh/microsoft/onnxruntime/pull/24947/overview)

#### License summary (code vs. models)
| Component | Code license | Model / data license | Source |
|---|---|---|---|
| ivrit-ai zipformer2-66m-streaming-he | icefall Apache-2.0 | **CC-BY-4.0** (attribution required) | [card](https://huggingface.co/ivrit-ai/zipformer2-66m-streaming-he) |
| ivrit-ai Whisper models | — | Apache-2.0 (org: models Apache-2.0; datasets ivrit.ai License v2, commercial OK) | [org](https://huggingface.co/ivrit-ai), [API](https://huggingface.co/api/models?author=ivrit-ai&limit=100&full=true) |
| sherpa-onnx | Apache-2.0 (per project; README fetch didn't restate it) | per model | [repo](https://github.com/k2-fsa/sherpa-onnx) |
| whisper.cpp | MIT | per model | [repo](https://github.com/ggml-org/whisper.cpp) |
| Silero VAD | MIT | MIT | [repo](https://github.com/snakers4/silero-vad) |
| TEN VAD | Apache-2.0 + Agora conditions | same | [LICENSE](https://raw.githubusercontent.com/TEN-framework/ten-vad/main/LICENSE) |
| openWakeWord | Apache-2.0 | pretrained CC BY-NC-SA 4.0 | [README](https://raw.githubusercontent.com/dscripka/openWakeWord/HEAD/README.md) |
| Porcupine | SDK open, engine proprietary | AccessKey required; free tier ended 30 Jun 2026 (per forum) | [HA thread](https://community.home-assistant.io/t/fyi-picovoice-confirmed-free-tier-accesskeys-will-stop-working-after-june-30-2026/1012744) |
| Phonikud G2P | CC BY 4.0 (README) / MIT (HF tag) | voices "cc-nc"; ILSpeech and SASPEECH NC | [GitHub](https://github.com/phonikud/phonikud), [checkpoints](https://huggingface.co/Phonikud/phonikud-tts-checkpoints) |
| Kokoro Hebrew | MIT (Kokoro) | NC (SASPEECH) | [card](https://huggingface.co/avris/kokoro-hebrew-saspeech) |
| MMS-TTS heb | — | CC-BY-NC-4.0 | [HF](https://huggingface.co/facebook/mms-tts-heb/commits/main) |
| DictaBERT-char-menaked | — | CC BY 4.0 | [HF](https://huggingface.co/dicta-il/dictabert-large-char-menaked) |
| NeMo-text-processing (Hebrew ITN) | Apache-2.0 | — | [repo](https://www.github.com/NVIDIA/NeMo-text-processing) |
| Nemotron 3.5 ASR | — | OpenMDW-1.1 | [card](https://huggingface.co/nvidia/nemotron-3.5-asr-streaming-0.6b) |
| Omnilingual ASR | Apache-2.0 | Apache-2.0 models; CC-BY-4.0 corpus | [Meta blog](https://ai.meta.com/blog/omnilingual-asr-advancing-automatic-speech-recognition/) |
| Moonshine | MIT | streaming and English MIT; legacy non-English NC | [license docs](https://moonshine-voice.readthedocs.io/en/latest/license/) |

### Inferences
Each item below is a recommendation derived from the findings above.

1. **VAD endpointing.**
   - Run Silero VAD v6.x (2.2 MB ONNX, MIT) through the ONNX Runtime Java session the app already has, on 512-sample (32 ms) frames.
   - Declare end of speech when VAD-silence reaches the user's setting (0.9/1.5/2.5 s) **and** at least one non-blank token has been decoded. That matches sherpa's rule2 semantics and avoids cutting off before any speech.
   - Keep a no-speech timeout (like rule1, about 2.4–5 s) and a maximum utterance length (like rule3).
   - VAD also lets the app skip zipformer inference during silence, saving CPU, and trim leading silence before decoding.
   - Avoid TEN VAD unless its Agora "non-competing use" condition is acceptable. WebRTC VAD is a tiny fallback but weak in noise.
2. **Contact and app-name biasing.**
   - **Option A: adopt the sherpa-onnx AAR.** Use the Kotlin-API `OnlineRecognizer` from Java with `decodingMethod="modified_beam_search"`, `maxActivePaths` 4, `modelingUnit="bpe"` plus `bpeVocab` (or token-sequence hotwords).
     - Call `createStream(hotwords)` per request, with context-dependent lists: contact names and nicknames for "call/SMS" flows, installed app labels and user command names for "open" flows.
     - Start hotword scores around the 1.5 default and tune per word (`:2.0`) to limit false insertions.
     - This brings endpointing, VAD, KWS, rule-FST ITN and the two-pass API too.
     - The trade-offs are native libraries in the APK (size not measured), losing the pure-Java decoder, and a Kotlin stdlib dependency.
   - **Option B: stay pure Java.** Port icefall/sherpa's modified beam search and Aho-Corasick ContextGraph into the existing decoder; beam search over a 1,493-token vocab is modest work.
   - **In either case,** keep post-ASR fuzzy matching against contacts as a second safety net (the old app already does approximate name matching).
3. **Partial results.** The zipformer emits tokens every 1.28 s chunk. Render partial hypotheses in the UI and allow early intent detection, for example showing "מתקשר ל..." while the name is still being spoken. With beam search, show the best hypothesis and expect it to be revised.
4. **ITN.** Either compile NeMo-text-processing's Hebrew ITN (cardinal, ordinal, decimal, date, time, measure) into an FST for sherpa-onnx `ruleFsts`, or extend the existing Java number parser.
   - Watch for the zipformer's own inconsistency: it sometimes already outputs digits.
   - Apply ITN only on final results, not partials.
5. **Hybrid ASR.**
   - Primary: the zipformer (offline, streaming, best Hebrew accuracy per MB).
   - Fallback: the system SpeechRecognizer when the user prefers it or the local model fails.
   - Optional second pass only for long dictation on capable devices: re-decode the VAD-segmented audio with ivrit-ai Whisper-turbo (ggml q5 via whisper.cpp, or sherpa-onnx Whisper). It costs about 0.5–1.6 GB extra download and multi-GB RAM, so it is impractical on mid-range phones (see the Arm large-v3 data). Don't use Whisper for commands.
6. **Memory budget for several ONNX models in one app.**
   - zipformer int8: about 72 MB on disk.
   - Silero: about 2 MB.
   - KWS model: about 3–15 MB.
   - Optional Phonikud diacritizer: about 308 MB.
   - Optional Piper voice: about 63 MB.

   Load TTS and second-pass models lazily, release ORT sessions when idle, and avoid holding the 308 MB diacritizer resident alongside ASR on low-RAM devices.
7. **Execution providers.** Stay on the CPU EP with int8 models, or try XNNPACK (bundled in onnxruntime-android). Don't build on NNAPI, which is deprecated in Android 15. QNN is only worth it for Qualcomm-specific builds.
8. **16 KB pages.** Use an ORT and/or sherpa-onnx build whose `.so` files are 16 KB-aligned, i.e. include the JNI fix from PR #24947. Verify with `zipalign`/`readelf` in CI, since newer devices may ship 16 KB kernels.
9. **Attribution.** Show CC-BY-4.0 credit for the zipformer (Yakov Kolani / ivrit.ai), as the old app already does for its ASR model. Add Apache-2.0 and MIT notices for sherpa-onnx, ORT and Silero if adopted.

### Gaps
- No measured APK size increase from sherpa-onnx's Android native libs, and no RAM figures for running zipformer + VAD + KWS concurrently on a mid-range phone.
- No published evaluation of hotword biasing quality (recall gain versus false insertions) for Hebrew names with this model.
- The exact first ORT release with 16 KB-aligned Android libraries wasn't confirmed.
- Whether NeMo's Hebrew ITN grammars compile cleanly into a single sherpa-compatible rule FST is untested.
- Google on-device `SpeechRecognizer` Hebrew offline availability (`createOnDeviceSpeechRecognizer`, API 31+) wasn't researched here.
