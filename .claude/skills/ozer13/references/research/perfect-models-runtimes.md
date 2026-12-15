# On-device Hebrew language understanding for "עוזר": models, runtimes, phone speed, OOS, fine-tuning (update of the 9.12.2026 notes; state 14.12.2026)

Scope and method: this note updates `on-device-llm-tool-calling.md` and the "מודל שפה במכשיר" section of `report.md` and does not repeat them. Model licenses, languages and quantized file sizes were read from the Hugging Face API and model cards. Artifact versions come from `maven-metadata.xml` on Maven Central and Google Maven. Runtime AARs (libraries, not models) were downloaded and inspected statically (file list, manifest, ELF alignment). No model was downloaded or run. "Prior" marks a figure already in the 9.12 notes and repeated only for comparison. "Derived" marks arithmetic on cited numbers. "Abstract-level" marks a claim read only from an abstract or search summary.

## 1. Generative small LMs (~0.2–2B, ≤ ~1.1 GB at 4-bit): Hebrew evidence, tool calling, size, license

### Takeaway
No small LM has a published Hebrew tool-calling score. Within the ~1.1 GB budget and a shippable license, only **DictaLM-3.0-1.7B-Instruct** (Apache-2.0, community Q4_0 GGUF 1,054 MB) has measured Hebrew ability and Hebrew tool-call training. Qwen3-0.6B/1.7B and Qwen3.5-0.8B are the permissive general alternatives. FunctionGemma is the smallest (242–289 MB), but it falls under the Gemma Terms, and even a 41k-example Arabic full fine-tune reached only 62–76% function-name accuracy. Gemma 4 E2B is Apache-2.0, but every published download is over 2 GB; the "1 GB" QAT claim is about memory, not download size. The strongest small tool-caller, LFM3-1.7B (BFCL-V4 71.4, vendor-reported), has no Hebrew and a revenue-capped license.

### Cited Findings

#### Candidate table (sizes are file sizes of the named quantization)
| Model (release) | Params | 4-bit download | License (shipping status) | Hebrew evidence | Tool-calling evidence |
|---|---|---|---|---|---|
| DictaLM-3.0-1.7B-Instruct (HF weights 1 Dec 2025) | 1.7B, initialized from Qwen3-1.7B-Base | bf16 3.44 GB; official quantizations only W4A16/FP8 (vLLM formats); official GGUF only for the *Thinking* 1.7B; community Q4_0 GGUF **1,054 MB** | **Apache-2.0**: ships ([HF API/card](https://huggingface.co/dicta-il/DictaLM-3.0-1.7B-Instruct); [dicta-il models](https://huggingface.co/dicta-il); [community GGUF](https://huggingface.co/Aminadaven/DictaLM-3.0-1.7B-Instruct-GGUF/tree/main)) | Hebrew-specialized (prior: Hebrew base avg 51.5 vs 43.3 for Qwen3-1.7B-Base) | Hermes `<tool_call>` format, served with `--tool-call-parser hermes` ([card](https://huggingface.co/dicta-il/DictaLM-3.0-1.7B-Instruct)); Instruct SFT includes 65k Toucan tool-use conversations translated to Hebrew (the Thinking variant used 50k from Toucan's OSS subset); **no tool-calling evaluation** ([arXiv 2602.02104](https://arxiv.org/html/2602.02104)) |
| Qwen3-0.6B (Apr 2025) | 0.6B | Q4_K_M 397 MB; Q4_0 382 MB ([GGUF](https://huggingface.co/unsloth/Qwen3-0.6B-GGUF/tree/main)); LiteRT-LM int4 328 MiB ([LiteRT card](https://huggingface.co/litert-community/Qwen3-0.6B)) | Apache-2.0 ([HF](https://huggingface.co/Qwen/Qwen3-0.6B)) | Hebrew listed (prior); INCLUDE (a benchmark whose language list includes Hebrew): 34.4 non-thinking / 35.9 thinking | **BFCL v3 44.1 non-thinking / 46.4 thinking** ([Qwen3 report](https://arxiv.org/html/2505.09388v1)) |
| Qwen3-1.7B | 1.7B | Q4_0 1,057 MB; Q4_K_M 1,107 MB; IQ4_XS 1,010 MB ([GGUF](https://huggingface.co/unsloth/Qwen3-1.7B-GGUF/tree/main)) | Apache-2.0 | INCLUDE 42.6 non-thinking / 51.8 thinking; near-zero Hebrew summarization/translation (prior) | **BFCL v3 52.2 / 56.6** ([Qwen3 report](https://arxiv.org/html/2505.09388v1)) |
| Qwen3.5-0.8B (28 Feb 2026) | 0.8B; 18 GatedDeltaNet (linear-attention) + 6 attention layers ([LiteRT card](https://huggingface.co/litert-community/Qwen3.5-0.8B)) | Q4_K_M 533 MB; IQ4_XS 493 MB ([GGUF](https://huggingface.co/unsloth/Qwen3.5-0.8B-GGUF/tree/main)); LiteRT-LM mixed 4/8-bit 464 MiB ([card](https://huggingface.co/litert-community/Qwen3.5-0.8B)) | Apache-2.0 ([HF](https://huggingface.co/Qwen/Qwen3.5-0.8B)) | "201 languages" (Hebrew not individually confirmed, prior) | BFCL-V4 25.3 (prior) |
| Qwen3.5-2B (28 Feb 2026) | 2B | Q4_K_M 1,281 MB; Q4_0 1,215 MB; IQ4_XS 1,173 MB ([GGUF](https://huggingface.co/unsloth/Qwen3.5-2B-GGUF/tree/main)); LiteRT int8 text-only 1.97 GB ([card](https://huggingface.co/litert-community/Qwen3.5-2B)) | Apache-2.0 | as above | BFCL-V4 43.6 (prior) |
| FunctionGemma 270M (Dec 2025) | 270M | Q4_0 242 MB; Q8_0 292 MB ([GGUF](https://huggingface.co/unsloth/functiongemma-270m-it-GGUF/tree/main)); `.litertlm` 288–289 MB ([google repo](https://huggingface.co/google/functiongemma-270m-it/tree/main), [litert-community](https://huggingface.co/litert-community/functiongemma-270m-ft-mobile-actions/tree/main)) | **Gemma Terms of Use**: HF license tag `gemma`, gated ([HF](https://huggingface.co/google/functiongemma-270m-it)). Flag; obligations below | none | prior BFCL; Arabic fine-tune results in section 6 |
| Gemma 3 270M / 1B | 270M / 1B | 270M Q4_0 242 MB; 1B Q4_0 722 MB, Q4_K_M 806 MB ([1B GGUF](https://huggingface.co/unsloth/gemma-3-1b-it-GGUF/tree/main)) | Gemma Terms (flag) | 1B: near-zero Hebrew chat (prior) | Gemma-3-1B-IT **BFCL v3 16.3** ([Qwen3 report Table 20](https://arxiv.org/html/2505.09388v1)) |
| Gemma 3n E2B | 2B effective | LiteRT-LM int4: **3,656 MB** generic, 3,038 MB web, 4,330 MB MediaTek MT6993 ([HF](https://huggingface.co/google/gemma-3n-E2B-it-litert-lm/tree/main)) | Gemma Terms (flag) | – | – |
| Gemma 4 E2B (released 2 Apr 2026, prior; QAT builds Jun 2026) | 2.3B effective / 5.1B with per-layer embeddings (PLE) | LiteRT-LM: **2,588 MB** CPU, 2,341 MB GPU, 2,008 MB web, 3,206 MB Tensor G5 ([HF](https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/tree/main)). QAT-mobile ONNX text path: 995 MB decoder + **1,297 MB PLE table** ([HF](https://huggingface.co/onnx-community/gemma-4-E2B-it-qat-mobile-ONNX/tree/main)). QAT GGUF UD-Q2_K_XL 2,186 MB ([HF](https://huggingface.co/unsloth/gemma-4-E2B-it-qat-mobile-GGUF/tree/main)) | **Apache-2.0** ([HF](https://huggingface.co/google/gemma-4-E2B-it)) | "35+ languages out of the box, pre-trained on 140+"; Hebrew not named ([QAT card](https://huggingface.co/google/gemma-4-E2B-it-qat-mobile-ct)) | native function calling (card); tau2 24.5 (prior) |
| LFM3-1.7B (23 Oct 2026) | 1.7B; 24 layers (13 short-conv, 5 sliding-window, 6 global); 128k vocab; 256K context | Q4_K_M 1,100 MB; QAD-Q4_0 1,050 MB ([GGUF](https://huggingface.co/LiquidAI/LFM3-1.7B-GGUF/tree/main)) | **LFM Open License v1.0** (custom). Flag: below | 16 languages, **no Hebrew** ([card](https://huggingface.co/LiquidAI/LFM3-1.7B)) | **BFCL V4 71.39** vs Qwen3.5-4B 55.12 and Gemma 4 E4B 48.25; ToolSandbox 80.36 (vendor-reported); "deferred tools" / tool search ([card](https://huggingface.co/LiquidAI/LFM3-1.7B)) |
| LFM2 / LFM2.5 (350M–1.2B, incl. LFM2-1.2B-Tool) | 0.35–1.2B | LFM2.5-1.2B Q4_0 696 MB ([GGUF](https://huggingface.co/LiquidAI/LFM2.5-1.2B-Instruct-GGUF/tree/main)) | LFM Open License v1.0 (flag) | 8 languages, no Hebrew ([LFM2-1.2B-Tool](https://huggingface.co/LiquidAI/LFM2-1.2B-Tool), [LFM2.5 card](https://huggingface.co/LiquidAI/LFM2.5-1.2B-Instruct)) | dedicated tool variant (LFM2-1.2B-Tool) |
| Granite 4.0 nano (350M, H-350M, 1B, H-1B; Oct 2025) | 350M and 1B classes | H-350M Q4_0 216 MB; 1B Q4_0 975 MB ([GGUF](https://huggingface.co/ibm-granite/granite-4.0-1b-GGUF/tree/main)) | Apache-2.0 | 12 languages, **no Hebrew** ([card](https://huggingface.co/ibm-granite/granite-4.0-1b)) | card reports BFCL v3 39.32 / 43.32 (which model each figure belongs to is unverified) |
| SmolLM3-3B | 3B (bf16 6.15 GB) | over budget | **Apache-2.0** (fills prior gap) ([HF](https://huggingface.co/HuggingFaceTB/SmolLM3-3B)) | 6 core languages (8 HF language tags), no Hebrew | – |
| Hammer2.1-0.5b / 1.5b | 0.5 / 1.5B | – | **CC-BY-NC-4.0**: learn only ([HF](https://huggingface.co/MadeAgents/Hammer2.1-1.5b)) | – | trained incl. xlam-function-calling-60k; "Enhanced Irrelevant Information Inspection" |
| xLAM-2-1b-fc-r | 1B | – | **CC-BY-NC-4.0**, English, "research release": learn only ([HF](https://huggingface.co/Salesforce/xLAM-2-1b-fc-r)) | – | – |
| Llama 3.2 1B | 1B | – | Llama 3.2 Community License (flag) ([HF](https://huggingface.co/meta-llama/Llama-3.2-1B-Instruct)) | 8 languages, no Hebrew | – |
| Phi-4-mini | 3.8B (bf16 7.67 GB) | over budget | MIT | Hebrew among the card's 24 language tags (the 9.12 notes counted 23) ([HF](https://huggingface.co/microsoft/Phi-4-mini-instruct)) | BFCL v3 31.3 ([Qwen3 report](https://arxiv.org/html/2505.09388v1)) |
| NVIDIA Nemotron-3.5-Bolt-E2B (18 Nov 2026) | "E2B" | Q4_K_M **4,094 MB** | OpenMDW-1.1 | 34 languages, no Hebrew ([HF](https://huggingface.co/nvidia/NVIDIA-Nemotron-3.5-Bolt-E2B-2GB)) | – |
| Cohere Tiny Aya Global (Feb 2026) | 3.35B (bf16 6.7 GB) | over budget | **CC-BY-NC-4.0**: learn only ([HF](https://huggingface.co/CohereLabs/tiny-aya-global)) | 67 language tags incl. Hebrew | – |

- Other 2026 releases checked: the Qwen 3.6 / 3.8 / 4 open models are 27B or 35B-A3B and larger, so the smallest current Qwen models are still Qwen3.5-0.8B and 2B ([Qwen org](https://huggingface.co/Qwen)). IBM's Granite 4.1 (Apr 2026) and 4.2 (Aug 2026) text models come in 3B, 8B and 30B ([HF API search](https://huggingface.co/api/models?author=ibm-granite&search=granite-4.2)). Google's HF organization has a single FunctionGemma repo, `functiongemma-270m-it` ([HF API search](https://huggingface.co/api/models?author=google&search=functiongemma))
- The Gemma 4 QAT launch blog (5 Jun 2026) says QAT "reduced the memory footprint of Gemma 4 E2B to 1GB", and that the text-only E2B "without Per-Layer Embeddings, requires less than 1 GB of memory". It gives no download size and no phone speeds — [Google blog](https://blog.google/innovation-and-ai/technology/developers-tools/quantization-aware-training-gemma-4/). The mobile format uses "targeted 2-bit decoding layers, optimized KV caches, and static activations" — [QAT card](https://huggingface.co/google/gemma-4-E2B-it-qat-mobile-ct)

#### License obligations for the flagged families
- **Gemma Terms of Use** (last modified 1 Apr 2026; covers Gemma 1–3n, FunctionGemma and EmbeddingGemma 1, but not Gemma 4):
  - The app must ship a "Notice" file with the exact text "Gemma is provided under and subject to the Gemma Terms of Use found at gemma.ai/resources/terms".
  - The Section 3.2 use restrictions (the Prohibited Use Policy) must appear as an enforceable provision in the app's terms, recipients get a copy of the agreement, and modified files must be marked.
  - "Google reserves the right to restrict (remotely or otherwise) usage".
  - "Model Derivatives" include fine-tunes and any model trained by "distillation methods" or on "synthetic data Outputs by Gemma". Outputs themselves are not derivatives.
  - Source: [Gemma Terms](https://gemma.ai/resources/terms/)
- **LFM Open License v1.0**: commercial use is licensed only while the user's entity has annual revenue under **US$10,000,000** (non-profits are exempt for research). Distributions must carry a copy of the license, mark changed files, and keep NOTICE attributions — [LICENSE](https://huggingface.co/LiquidAI/LFM3-1.7B/blob/main/LICENSE)

#### Hebrew tokenizer efficiency (tokens per word drive prefill time)
- The Mistral tokenizer needs **5.78–5.81 tokens per Hebrew word**. Adding 1,000 Hebrew tokens cut this to **2.76**, and the original DictaLM's own tokenizer reached ~1.3. A 35B-word Hebrew corpus came to 95B tokens with the extended tokenizer vs ~204B with Mistral's — [DictaLM 2.0 card](https://huggingface.co/dicta-il/dictalm2.0), [arXiv 2407.07080](https://arxiv.org/abs/2407.07080) (abstract-level via search; the card's and paper's baselines differ: 5.78 vs 5.81)
- DictaLM 3.0 did not change its base tokenizers. It only added chat and tool special tokens, and says the base models were chosen for "a good ratio" without giving numbers. DictaLM-1.7B therefore tokenizes Hebrew exactly like Qwen3 — [arXiv 2602.02104](https://arxiv.org/html/2602.02104)
- NeoDictaBERT cards state the context in Hebrew words: 4,096 tokens ≈ 3,200 words for the Hebrew-only tokenizer, and ≈ 2,700 Hebrew words for the bilingual 128k tokenizer. That is **~1.28 and ~1.52 tokens/word** (derived) — [neodictabert](https://huggingface.co/dicta-il/neodictabert), [neodictabert-bilingual](https://huggingface.co/dicta-il/neodictabert-bilingual)
- The CLEAR tokenizer study, as summarized by The Batch, graded the Gemini/Gemma tokenizer family best ("B"). It put Qwen3's max/min token-count ratio across FLORES-200 languages at 10.5× and Qwen 3.6's at 13.1× — [The Batch](https://www.deeplearning.ai/the-batch/how-the-token-tax-hurts-non-english-users) (secondary; original not found)

#### Other Hebrew-relevant evidence
- MMMLU (14 languages) does not include Hebrew; INCLUDE does. MMMLU scores quoted for Gemma or Qwen therefore say nothing about Hebrew — [Qwen3 report language lists](https://arxiv.org/html/2505.09388v1)
- When users write in Arabic while the tools stay in English, tool-calling accuracy drops 5–10% on average — [arXiv 2601.05101](https://arxiv.org/abs/2601.05101) (abstract-level). This is the closest published proxy for Hebrew queries against English tool names.

### Inferences
- **Size fit at ≤ ~1.1 GB with a shippable license:**
  - Qwen3-0.6B (0.40 GB), Qwen3.5-0.8B (0.49–0.53 GB), Qwen3-1.7B and DictaLM-1.7B (1.01–1.11 GB), and Granite nano (no Hebrew).
  - FunctionGemma, Gemma 3 and Gemma 3n need the Gemma Terms notice and policy pass-through.
  - Gemma 4 E2B, Gemma 3n, Qwen3.5-2B at Q4_K_M, Phi-4-mini, Tiny Aya and Nemotron-Bolt exceed the download budget. Gemma 4's "1 GB" is a memory figure; the per-layer embedding table (1.3 GB in the ONNX build) still has to be downloaded.
- **The only candidate with all three properties** (Hebrew evidence, Hebrew tool-call training, Apache-2.0) is DictaLM-3.0-1.7B-Instruct. Because it uses the Qwen3 tokenizer and architecture, its phone speed should match Qwen3-1.7B's. Qwen3.5-0.8B is the speed candidate (linear-attention layers), but its Hebrew is unmeasured.
- **"Near-perfect" generative tool calling at ≤2B is reported only in narrow, in-distribution settings:**
  - Octopus v2: 20 APIs, ~99.5% (section 6).
  - Broader settings after fine-tuning: FunctionGemma 85% on Mobile Actions (prior), 76.5% on an extended 15-category set (prior), and 62–76% function-name accuracy in Arabic (section 6).
  - So a small LM should be a guarded tier, not the sole interpreter.
- **Measure tokenizer fertility locally first.** Count tokens per word with each `tokenizer.json` on MASSIVE he-IL. It is cheap and decides prefill cost: Qwen (151k vocab) vs Gemma (256k) vs DictaLM-tokenizer encoders (~1.3 tokens/word).

### Gaps
- No Hebrew tool-calling evaluation exists for any model, DictaLM included.
- The list of Gemma 4's "35+ out-of-the-box" languages, and whether Hebrew is in it, was not found.
- Hebrew fertility for the Qwen, Gemma, LFM and Granite tokenizers was not found in primary sources.
- Not examined: Microsoft Aion-1.0-Instruct-2.3B (MIT, Nov 2026). Tiny Aya's Hebrew quality is unmeasured (it is NC-licensed and over budget anyway).

## 2. Encoder classifiers, slot taggers and sentence embeddings: Hebrew evidence, MASSIVE he-IL, int8 sizes, latency

### Takeaway
For a closed set of ~40–60 intents, a small encoder remains the cheapest and best-evidenced route:
- **Accuracy:** base-size multilingual encoders reach about 86% intent accuracy on MASSIVE he-IL with Hebrew training (prior).
- **Size:** permissive multilingual small encoders are 98–118 MB as int8 ONNX.
- **New Hebrew-native options:** dictabert-tiny (~45M params), NeoDictaBERT (2025) and a Hebrew-English embedding model (Feb 2026), all CC-BY-4.0.

Google's new **MediaPipe Decision Maker** (Java API, Oct 2026) packages "embedding + fitted head + calibration" with EmbeddingGemma 2 (Apache-2.0). It requires minSdk 28 and documents no Hebrew validation. No new MASSIVE he-IL results and no measured phone latency for small encoders were found.

### Cited Findings

#### Hebrew-native encoders (Dicta; all weights CC-BY-4.0)
- **dictabert-tiny**: 4 layers, hidden 312, 12 heads, FFN 1,200, vocab 128,000, max length 512 ([config](https://huggingface.co/dicta-il/dictabert-tiny/blob/main/config.json)). Its fp32 file is 180.9 MB ([HF](https://huggingface.co/dicta-il/dictabert-tiny)).
  - Derived: about 45M params, of which ~40M are the embedding table and only ~4.5M sit in the transformer layers.
  - The 9.12 notes found no tiny/mobile variant on the base DictaBERT card. Tiny variants exist as separate repos (also dictabert-tiny-parse).
- **dictabert-tiny-joint**: a single tiny model for prefix segmentation, morphological disambiguation, lemmatization, dependency parsing and NER — [card](https://huggingface.co/dicta-il/dictabert-tiny-joint), [arXiv 2403.06970](https://arxiv.org/abs/2403.06970)
- **NeoDictaBERT / NeoDictaBERT-bilingual** (Sep / Oct 2025):
  - Architecture: 28 layers at width 768, 4,096-token context; the bilingual version has a new 128k WordPiece tokenizer ([arXiv 2510.20386](https://arxiv.org/html/2510.20386)).
  - Training: 612B + 122B tokens for the bilingual model; the fp32 file is 922 MB ([card](https://huggingface.co/dicta-il/neodictabert-bilingual)).
  - Loading needs `trust_remote_code` (custom code) ([embed card](https://huggingface.co/dicta-il/neodictabert-bilingual-embed)).
  - Results: on the Hebrew benchmark table the bilingual row reads 82.30 / 87.49 / 90.38 / 92.32 / 88.90 / 89.62 / 90.43, vs DictaBERT 70.35 / 77.04 / 80.34 / 90.52 / 86.54 / 89.79 / 87.01. The column headers were garbled in extraction, so which task each number belongs to is uncertain ([arXiv 2510.20386](https://arxiv.org/html/2510.20386)).
- **neodictabert-bilingual-embed** (2 Feb 2026): a 768-d sentence-transformers model trained on 40,680 pairs with CachedMultipleNegativesRankingLoss. It ranked #10 in the Hebrew Semantic Retrieval National Challenge; its file is 725 MB ([card](https://huggingface.co/dicta-il/neodictabert-bilingual-embed)). In the NeoDictaBERT paper's own retrieval experiment, NDCG@20 was 0.404 vs 0.397 for a multilingual-e5-base baseline, a small gain ([arXiv 2510.20386](https://arxiv.org/html/2510.20386)).
- **Older Hebrew encoders**:
  - AlephBERT-base: Apache-2.0 ([HF](https://huggingface.co/onlplab/alephbert-base)).
  - alephbertgimmel-base: CC0-1.0 ([HF](https://huggingface.co/dicta-il/alephbertgimmel-base)).
  - alephbertgimmel-small (315 MB fp32): no license tag ([HF](https://huggingface.co/dicta-il/alephbertgimmel-small)).
  - HeRo: no license tag ([HF](https://huggingface.co/HeNLP/HeRo)).

#### Multilingual encoders and embedders (int8 sizes from the repos' ONNX folders)
| Model | Params | License | Hebrew listed | int8 ONNX | Notes |
|---|---|---|---|---|---|
| multilingual-e5-small | 118M (≈96M embeddings + ≈21M transformer, derived) | MIT | yes | **118 MB** (also q4f16 205 MB) ([intfloat](https://huggingface.co/intfloat/multilingual-e5-small/tree/main/onnx), [Xenova](https://huggingface.co/Xenova/multilingual-e5-small/tree/main/onnx)) | 384-d |
| multilingual-e5-base | 278M | MIT | yes | 279 MB ([HF](https://huggingface.co/intfloat/multilingual-e5-base/tree/main/onnx)) | Hebrew retrieval baseline above |
| paraphrase-multilingual-MiniLM-L12-v2 | 118M | Apache-2.0 | yes (50 languages) | **118.4 MB, official `qint8_arm64`** ([HF](https://huggingface.co/sentence-transformers/paraphrase-multilingual-MiniLM-L12-v2/tree/main/onnx)) | ARM-specific int8 |
| granite-embedding-97m-multilingual-r2 (20 Apr 2026) | 97M | **Apache-2.0** | yes (52) | **98 MB** quint8 (fp32 390 MB) ([HF](https://huggingface.co/ibm-granite/granite-embedding-97m-multilingual-r2/tree/main)) | new in 2026 |
| snowflake-arctic-embed-m-v2.0 | ~305M | Apache-2.0 | yes (74) | 311 MB ([HF](https://huggingface.co/Snowflake/snowflake-arctic-embed-m-v2.0/tree/main)) | – |
| LaBSE | 471M | Apache-2.0 | yes (110) | only fp32 ONNX, 1.88 GB ([HF](https://huggingface.co/sentence-transformers/LaBSE)) | too big |
| EmbeddingGemma 300M | 308M | **Gemma Terms** (in the Terms' appendix) | 100+ languages | ONNX q4 197 MB / int8 309 MB ([HF](https://huggingface.co/onnx-community/embeddinggemma-300m-ONNX/tree/main/onnx)); MediaPipe `.task` **183.8 MB** (int4+int8, 512 tokens, 768-d) ([HF](https://huggingface.co/litert-community/MediaPipe-TextEmbedder-EmbeddingGemma-300M)) | "<15ms ... (256 input tokens) on EdgeTPU", "sub-200MB" RAM ([Google blog](https://developers.googleblog.com/en/introducing-embeddinggemma/)) |
| **EmbeddingGemma 2** (14 Sep 2026) | 740M total; **text backbone 270M** (130M transformer + 140M embedder); vision and audio encoders load separately | **Apache-2.0** | "100+ languages" | not checked | 768-d with MRL down to 128-d; 8K context; MTEB multilingual v2 61.36 vs 61.15 for v1 ([card](https://huggingface.co/google/embeddinggemma-2)) |
| mmBERT-small / base | – | MIT | yes (as `heb`; 1,811 language tags) | – ([HF](https://huggingface.co/jhu-clsp/mmBERT-small)) | basis of the Laya cross-encoder |
| potion-multilingual-128M (Model2Vec static) | 128M static | MIT | yes (as `iw`; 102 language tags) | fp32 ONNX 512 MB ([HF](https://huggingface.co/minishlab/potion-multilingual-128M)) | no transformer; basis of OVOS m2v |
| Qwen3-Embedding-0.6B | 0.6B | Apache-2.0 | – | bf16 1.19 GB ([HF](https://huggingface.co/Qwen/Qwen3-Embedding-0.6B)) | heavy |
| XLM-R base / mDeBERTa-v3-base / mBERT | 278M / 278M / 178M | MIT / MIT / Apache-2.0 | yes / not tagged (trained on CC-100) / yes | – ([XLM-R](https://huggingface.co/FacebookAI/xlm-roberta-base), [mDeBERTa](https://huggingface.co/microsoft/mdeberta-v3-base), [mBERT](https://huggingface.co/google-bert/bert-base-multilingual-cased)) | MASSIVE baselines used XLM-R (prior) |

#### MediaPipe Decision Maker (new: closed-set decisions from Java, without text generation)
- What it does: evaluates "categorical choices, boolean conditions, and rubric scores in a single forward pass, without autoregressive text generation". It returns calibrated probabilities, a `confidence` value derived from margin and entropy, and a 90% conformal `predictionSet`. There is no built-in "none of the above"; the docs recommend adding an explicit option such as "insufficient" — [docs](https://developers.google.com/edge/mediapipe/solutions/decision/decision_maker)
- Models: EmbeddingGemma 2 (Text 270M, Text+Vision 440M, all 740M), EmbeddingGemma 300M, Gemma 4 E2B/E4B as scorers, and the cross-encoders Laya (149M, mmBERT-base) and GLiNER2.5-Decide (166M) — [docs](https://developers.google.com/edge/mediapipe/solutions/decision/decision_maker)
- **Fitted heads from labeled examples**:
  - Accuracy: fitted heads beat description-only setups from about 4–8 examples per class, and ~10+ per class "works well".
  - Cost: 10 classes / 100 examples on EmbeddingGemma 2 took an 11.7 s prewarm (Linux CPU). An exported `.head` file is 34 KB and loads in 145 ms the first time, 0.3 ms afterwards.
  - Export: Android can load heads but not export them (export runs in Python, Web or Flutter).
  - Source: [docs](https://developers.google.com/edge/mediapipe/solutions/decision/decision_maker)
- Calibration: temperature is auto-calibrated (≈0.045 for EmbeddingGemma, 1.0 for Gemma 4 and Laya). ECE is 0.048 with auto-calibration vs >0.30 at T = 1 — [docs](https://developers.google.com/edge/mediapipe/solutions/decision/decision_maker)
- Artifact: `com.google.mediapipe:tasks-decision`, first version 1.1.0 (6 Oct 2026), latest 1.3.0 (3 Dec 2026). The AAR is 27.3 MB with a 13.8 MB arm64 JNI library, 16 KB-aligned, **minSdk 28** — [Google Maven metadata](https://dl.google.com/android/maven2/com/google/mediapipe/tasks-decision/maven-metadata.xml) (AAR inspected). The Java classes are `DecisionMaker`, `DecisionMakerOptions`, `ChoiceQuestion`, `BooleanQuestion` and `ChoiceResult` ([docs](https://developers.google.com/edge/mediapipe/solutions/decision/decision_maker); AAR).
- The docs name no supported languages. The Laya bundle (678 MB fp16) is "validated" only for English and Japanese ([HF](https://huggingface.co/litert-community/MediaPipe-DecisionMaker-Laya)). GLiNER2.5-Decide is English (981 MB) ([HF](https://huggingface.co/litert-community/MediaPipe-DecisionMaker-GLiNER2.5-Decide)).

#### MASSIVE he-IL and comparable "real phrasing" evidence
- No per-locale he-IL results newer than the MASSIVE paper (in the prior notes) were found. The MMNLU-22 competition's per-locale tables were not accessible — [MMNLU-22](https://ar5iv.labs.arxiv.org/html/2212.06346)
- **OVOS multilingual Model2Vec intent classifier** (Apache-2.0; base potion-multilingual-128M; 221 intents; 4,952,006 templated training rows from 53 locales):
  - Held-out templates: **0.9838**.
  - Real "gold" sentences: **0.8464** on 12,908 rows.
  - The int8 copy is 148 MB and scores 0.8458.
  - he-IL has only 9 gold rows, so there is no Hebrew figure.
  - Sources: [card](https://huggingface.co/OpenVoiceOS/ovos-m2v-intents-multilingual)
- The English-only OVOS model scores 0.9923 on held-out data but 0.9145 on 117 "golden" rows — [card](https://huggingface.co/OpenVoiceOS/ovos-m2v-intents-en)

### Inferences
- **Speed:** encoder inference cost is dominated by the transformer layers, not the embedding table. Per 15-token utterance (derived, ≈2 × params × tokens):
  - dictabert-tiny (~4.5M transformer params): ≈0.14 GFLOP.
  - e5-small / MiniLM (~21M): ≈0.6 GFLOP.
  - Base models (~85M): ≈2.6 GFLOP.
  - At an assumed 20–100 GFLOP/s effective on a phone CPU, that is roughly 1–7 ms, 6–32 ms and 26–128 ms. These are estimates, not measurements.
- **Shortlist to measure on the Hebrew test set** (all run on the ONNX Runtime the app already ships):
  1. multilingual-e5-small int8 (MIT, 118 MB).
  2. granite-embedding-97m-multilingual-r2 (Apache-2.0, 98 MB).
  3. paraphrase-multilingual-MiniLM-L12-v2 (Apache-2.0, arm64 int8 118 MB).
  4. dictabert-tiny with a fine-tuned intent head (CC-BY-4.0, ~45 MB int8 derived; Hebrew-native WordPiece).
  5. NeoDictaBERT-bilingual(-embed) (CC-BY-4.0; ONNX export of its custom code unverified).
  6. EmbeddingGemma 2 Text via Decision Maker (Apache-2.0; only on API 28+, so Android 8 devices would need the ORT path).
- **Slots:** keep the existing rule, HebNum and DateTalk parsers. dictabert-tiny-joint could supply lemmas (collapsing verb inflections), prefix segmentation and person/place NER spans for slot candidates.
- **"Held-out" scores are optimistic.** OVOS shows a ~14-point gap between template hold-outs and real sentences. The blind set must contain real user phrasing and ASR output, not templates.
- **License note:** Dicta's encoder weights are CC-BY-4.0 (attribution required). The owner's list names CC-BY "for data", so shipping model weights under CC-BY needs an explicit owner decision plus an entry on the licenses screen.

### Gaps
- No measured Android latency or energy for e5-small, MiniLM, Granite-97M, dictabert-tiny or EmbeddingGemma via ONNX Runtime.
- No new MASSIVE he-IL results (post-2022). No Hebrew results for EmbeddingGemma 2, Granite-97M-r2 or mmBERT.
- The NeoDictaBERT parameter count is not stated on the cards (file sizes: 922 MB bilingual fp32, 725 MB embed). Whether it exports to ONNX was not verified.
- When Decision Maker's built-in heads and calibration were introduced, beyond the Maven dates, is unknown. Its Hebrew behaviour is untested.

## 3. Out-of-scope detection and confidence calibration that work with small models

### Takeaway
Out-of-scope (OOS) requests are the weak spot of every small model. On HINT3, a plain SetFit classifier recalls only 0.38 of OOS queries and even large LLMs reach only 0.60–0.64. The methods that move the numbers are:
- an explicit OOS class trained on synthetic near-misses (+11 points OOS recall);
- uncertainty signals (MC-dropout disagreement, distance or reconstruction error in embedding space) to abstain or escalate;
- temperature calibration (ECE 0.30 → 0.05 in MediaPipe);
- conformal prediction sets that trigger a clarifying question;
- testing on real sentences, not template hold-outs.

### Cited Findings
- **Amazon, "Intent Detection in the Age of LLMs":**
  - Datasets: HINT3 (SOFMattress, Curekart, PowerPlay11) and internal sets.
  - SetFit (MPNet) F1 is 0.600, rising to **0.658** with negative augmentation. LLMs reach ≈0.735 (Haiku 0.736 at 1.697 s; Claude v2 0.737 at 11.8 s; Mistral Large 0.735), but Mistral 7B only 0.597.
  - SetFit is **≈56× faster** (0.030 s).
  - Negative augmentation: KeyBERT keywords are removed or replaced by random strings and the result is labeled OOS; the augmentation set is 0.2 × the training set size.
  - **OOS recall:** SetFit 0.378, with augmentation 0.489, Haiku 0.601, Mistral Large 0.641.
  - A two-step method using LLM internal representations raised OOS recall by 25–74.5 points, but in-scope accuracy fell on one dataset (0.689 → 0.411).
  - Source: [arXiv 2410.01627](https://arxiv.org/html/2410.01627v1)
- **UDRIL (2025):**
  - Setup: DistilBERT with focal loss. Uncertainty is the EC-NNK-Means reconstruction error of the [CLS] embedding, with thresholds 0.05–0.15. Uncertain cases go to a LoRA-fine-tuned Llama-3.1-8B that sees only **k = 3 candidate intents** and was trained on **5 utterances per intent**.
  - Routing: 70–98% of OOS and 40–97% of misclassified in-scope queries are routed.
  - Accuracy: average HINT3 F1 is 0.761, vs 0.752 for Mistral-7B two-step and 0.745 for Haiku. On BookData the fine-tuned LLM's OOS recall rose from 0.403 to 0.698 and its in-scope accuracy from 0.768 to 0.856.
  - Source: [arXiv 2507.01541](https://arxiv.org/html/2507.01541v1)
- The original CLINC150 paper's best system reached 66% OOS recall — [arXiv 1909.02027](https://arxiv.org/abs/1909.02027) (abstract-level). Energy-score OOS detection is "comparable" to strong baselines on CLINC150 and SNIPS, and better with an energy-gap objective — [arXiv 2107.12542](https://arxiv.org/abs/2107.12542) (abstract-level)
- **MediaPipe Decision Maker** offers auto temperature calibration (ECE 0.048 vs >0.30 uncalibrated), a margin- and entropy-based `confidence`, and a 90% conformal `predictionSet`. For abstention it recommends an explicit "insufficient" option — [docs](https://developers.google.com/edge/mediapipe/solutions/decision/decision_maker)
- FunctionGemma's BFCL Irrelevance score is 73.7 (prior), so about a quarter of irrelevant prompts still produce a function call before fine-tuning.
- Template hold-outs overstate accuracy: OVOS gets 0.984 on held-out templates vs 0.846 on gold sentences — [card](https://huggingface.co/OpenVoiceOS/ovos-m2v-intents-multilingual)

### Inferences
- **Recommended stack for "say I can't" instead of guessing:**
  1. Add an explicit `OOS` label trained on (a) keyword-perturbed copies of in-scope commands (the Amazon recipe), (b) real out-of-domain Hebrew requests (weather, news, chit-chat) and (c) near-miss "stealing" phrases from the test plan.
  2. Fit a temperature on the dev split, then set **per-intent thresholds** that hit the target false-action rate (e.g., <0.5%). Risky intents (call, send, delete) get stricter thresholds and always keep confirmation.
  3. Add a margin test (top-1 minus top-2) and a nearest-example distance test, the k-NN analogue of UDRIL's reconstruction error. MC dropout is impractical in ORT inference.
  4. Use a conformal set or margin band: one label means act; 2–3 labels means show "התכוונת ל..." chips; an empty set or OOS means an honest "I can't do that".
  5. Escalate to a generative model only on uncertainty, and only with the top-k candidates (UDRIL's k = 3).
- Because published OOS recall is poor even for LLMs, Hebrew OOS performance must be measured on the blind set. A model's own confidence should never authorize a risky action.

### Gaps
- No Hebrew OOS benchmark. No OOS numbers for Hebrew encoders.
- The exact CLINC150 numbers for energy, Mahalanobis and k-NN with small encoders were not extracted (only abstracts read).
- Decision Maker's conformal calibration data and method are undocumented.

## 4. Android runtimes callable from Java with prebuilt artifacts (no own NDK build)

### Takeaway
Without our own NDK build there are five realistic routes:
1. **ONNX Runtime** (already shipped; Maven 1.32.0) for encoders and classifier heads.
2. **ORT GenAI**, whose **prebuilt `onnxruntime-genai-android-*.aar` exists on GitHub Releases** (through v0.20.0). This corrects "build from source". It has a Java API, LoRA adapters and constrained decoding since v0.16, but it is not on Maven, adds INTERNET permission and telemetry, and ships one 4 KB-aligned library.
3. **LiteRT-LM 0.20.1**: Kotlin API callable from Java via callbacks, 16 KB-ready, CPU/GPU/NPU and tool calling, but no constrained decoding on Android.
4. **ExecuTorch 1.5.1**: Java `LlmModule` (experimental), with QNN and Vulkan AAR variants on Maven Central.
5. **MediaPipe Decision Maker**: Java, minSdk 28, a zero-decoding classifier.

Ruled out: MLC needs NDK + TVM + Rust; MNN has no Maven AAR; java-llama.cpp ships an Android `.so` but is stale (June 2025) and 4 KB-aligned; Gemini Nano now has a stable Java API (1.0.0) but no documented Hebrew and device and foreground limits.

### Cited Findings

#### Comparison table (versions from maven-metadata.xml; sizes and alignment from inspecting the published AARs)
| Runtime | Java API | Prebuilt artifact (latest, date) | AAR / arm64 native size | minSdk | 16 KB ELF alignment | Model format | Constrained decoding | Acceleration | License |
|---|---|---|---|---|---|---|---|---|---|
| ONNX Runtime | yes (`ai.onnxruntime`) | `com.microsoft.onnxruntime:onnxruntime-android` **1.32.0** (13 Nov 2026) ([Maven](https://repo1.maven.org/maven2/com/microsoft/onnxruntime/onnxruntime-android/maven-metadata.xml)); `onnxruntime-android-qnn` **1.29.0** (12 Aug 2026) ([Maven](https://repo1.maven.org/maven2/com/microsoft/onnxruntime/onnxruntime-android-qnn/maven-metadata.xml)) | not inspected | – | – | `.onnx` | n/a | CPU, NNAPI; QNN AAR for the Snapdragon NPU | MIT |
| ORT GenAI | **yes**: `ai.onnxruntime.genai.{Model, Generator, GeneratorParams, Tokenizer, TokenizerStream, SimpleGenAI, Adapters, ...}` (AAR classes.jar) | **GitHub release asset** `onnxruntime-genai-android-0.20.0.aar` (also 0.19.0, 0.16.0, 0.12.0, 0.8.1) ([v0.20.0 asset](https://github.com/microsoft/onnxruntime-genai/releases/download/v0.20.0/onnxruntime-genai-android-0.20.0.aar)); **not on Maven Central** ([Maven 404](https://repo1.maven.org/maven2/com/microsoft/onnxruntime/onnxruntime-genai-android/maven-metadata.xml)) | 9.27 MB AAR; arm64: `libonnxruntime-genai.so` 6.9 MB + JNI 0.96 MB + `libmat.so` 2.9 MB; needs `onnxruntime-android` separately | 24 | GenAI libs 0x4000 (OK); **`libmat.so` 0x1000 (4 KB, not 16 KB-ready)** | ONNX + `genai_config.json` | **"Tool calling and constrained decoding"** added in v0.16.0 (22 Sep 2026); v0.20.0 (14 Nov 2026) "strengthens constrained-generation length enforcement" ([releases](https://github.com/microsoft/onnxruntime-genai/releases)) | CPU (QNN/others via ORT EPs) | MIT (prior) |
| LiteRT-LM | Kotlin classes (`Engine`, `Conversation`, `Session`, `ToolSet`, `OpenApiTool`); `MessageCallback` / `ResponseCallback` are usable from Java, alongside suspend/`Flow` variants (AAR inspection); README lists Kotlin "Stable", not Java ([GitHub](https://github.com/google-ai-edge/LiteRT-LM)) | `com.google.ai.edge.litertlm:litertlm-android` **0.20.1** (3 Dec 2026) ([Google Maven](https://dl.google.com/android/maven2/com/google/ai/edge/litertlm/litertlm-android/maven-metadata.xml)) | 10.07 MB AAR; arm64 `liblitertlm_jni.so` 10.9 MB | 24 | 0x4000 (OK) | `.litertlm` | **none in the Android API** (no constraint/grammar classes; the docs describe only tool schemas) ([Android guide](https://developers.google.com/edge/litert-lm/android)); the repo carries `BUILD.llguidance` (C++ only, undocumented) ([GitHub](https://github.com/google-ai-edge/LiteRT-LM)) | CPU, GPU (OpenCL; manifest `uses-native-library`), NPU (`Backend.NPU(nativeLibraryDir)`); MTP speculative decoding on GPU | Apache-2.0 |
| MediaPipe Decision Maker | **yes** (Java example; `DecisionMaker`, `ChoiceQuestion`, ...) | `com.google.mediapipe:tasks-decision` **1.3.0** (3 Dec 2026; first 1.1.0 on 6 Oct 2026) | 27.3 MB AAR; arm64 JNI 13.8 MB | **28** | 0x4000 (OK) | `.task` bundles; `.head` files | n/a (closed choices) | CPU/GPU delegate options | Apache-2.0 (model bundles vary) |
| MediaPipe LLM Inference (`tasks-genai`) | yes | 0.10.35, last updated 27 Apr 2026 ([Google Maven](https://dl.google.com/android/maven2/com/google/mediapipe/tasks-genai/maven-metadata.xml)) | – | – | – | `.task` | – | – | deprecated on Android (prior) |
| ExecuTorch | **yes, Java**: `org.pytorch.executorch.extension.llm.{LlmModule, LlmCallback, LlmModuleConfig, LlmGenerationConfig}`, "experimental and subject to change" ([docs](https://docs.pytorch.org/executorch/stable/llm/run-on-android.html)) | `org.pytorch:executorch-android` **1.5.1** (1 Oct 2026), plus **`executorch-android-qnn`** and **`-vulkan`** 1.5.1 ([Maven](https://repo1.maven.org/maven2/org/pytorch/executorch-android/maven-metadata.xml)) | 7.58 MB AAR; arm64 `libexecutorch.so` 9.06 MB; LLM runner included | 23 | 0x4000 (OK) | `.pte` (export per model) | not documented | XNNPACK CPU; Vulkan GPU and QNN NPU via the separate AARs | BSD-style (not re-verified) |
| java-llama.cpp (kherud) | yes (Java; has `JsonParameters`) | `de.kherud:llama` **4.2.0** (20 Jun 2025; stale) ([Maven](https://repo1.maven.org/maven2/de/kherud/llama/maven-metadata.xml)) | 12.2 MB JAR incl. `Linux-Android/aarch64/libjllama.so` 5.2 MB | – | **0x1000 (4 KB)** | GGUF | llama.cpp grammars (via parameters; not verified) | CPU | **MIT** (POM) |
| Kotlin llama.cpp wrappers / SDKs | Kotlin | `io.github.ljcamargo:llamacpp-kotlin` 0.4.0 (Apr 2026), `com.llamatik:library` 1.10.1 (Aug 2026), `ai.nexa:core` 0.0.24 (Feb 2026), `com.cactuscompute:cactus` 1.4.3-beta (Feb 2026) (Maven Central metadata) | not inspected | – | not inspected | GGUF / vendor | – | – | not verified |
| MLC LLM | `tvm4j` binding | **no Maven AAR**; `mlc_llm package` compiles model libraries and needs **NDK 27, CMake, Rust, TVM** ([docs](https://llm.mlc.ai/docs/deploy/android.html)) | – | – | – | compiled model lib | – | GPU (OpenCL) | – |
| MNN | – | no `com.alibaba.mnn` on Maven Central (probe) | – | – | – | – | – | – | Apache-2.0 (prior) |
| LiteRT (classic models on the NPU) | Kotlin `CompiledModel` documented, Java not mentioned | `com.google.ai.edge.litert:litert` **2.4.2** (10 Dec 2026); since 2.3.0 vendor NPU runtimes ship as Maven packages (e.g., `litert-npu-runtime-google-tensor`) ([NPU docs](https://developers.google.com/edge/litert/next/npu)); Qualcomm `qnn-litert-delegate` / `qnn-runtime` 2.53.0 (9 Dec 2026) on Maven Central | – | – | – | `.tflite` | – | NPU: Google Tensor, Qualcomm (HTP v65–v81), MediaTek NeuroPilot (v8, v9), Intel, Samsung Exynos; AOT recommended, JIT for small models (not on Tensor) | Apache-2.0 |
| ML Kit GenAI Prompt API (Gemini Nano) | **yes**: `GenerativeModelFutures` / `ListenableFuture` in `com.google.mlkit.genai.prompt.java` ([get started](https://developers.google.com/ml-kit/genai/prompt/android/get-started)) | `com.google.mlkit:genai-prompt` **1.0.0** (7 Dec 2026) ([Google Maven](https://dl.google.com/android/maven2/com/google/mlkit/genai-prompt/maven-metadata.xml)) | system model (AICore) | 26 | n/a | system | structured output and function calling "Experimental" ([overview](https://developers.google.com/ml-kit/genai/prompt/android)) | AICore-managed | ML Kit terms |

#### Details that matter for "offline, Java, no NDK"
- **ORT GenAI AAR manifest**: it adds `INTERNET` and `ACCESS_NETWORK_STATE` permissions, a `TelemetryInitializer` content provider, and `com.microsoft.applications.events.*` classes (the 1DS telemetry SDK, whose native library is `libmat.so`) — [v0.20.0 AAR](https://github.com/microsoft/onnxruntime-genai/releases/download/v0.20.0/onnxruntime-genai-android-0.20.0.aar) (inspected)
- **ORT GenAI architectures by release**:
  - v0.14.0 (29 May): LFM2, Gemma 4 multimodal, Qwen3.5-MoE.
  - v0.15.0 (30 Jul): Gemma 4 `per_layer_inputs` support.
  - v0.16.0 (22 Sep): Granite, Qwen3.5 dense and MoE, tool calling and constrained decoding.
  - v0.17.0 (28 Sep): LFM2-VL, LFM2.5-VL, LFM2-MoE.
  - Source: [releases](https://github.com/microsoft/onnxruntime-genai/releases)
- **LiteRT-LM**:
  - Engine initialization can take up to about 10 seconds.
  - Tools come from `@Tool`-annotated `ToolSet`s or hand-written `OpenApiTool` JSON. `automaticToolCalling = false` gives the app control of execution.
  - GPU use needs `uses-native-library` entries for `libvndksupport.so` and `libOpenCL.so` in the manifest; MTP speculative decoding is recommended on GPU.
  - Source: [Android guide](https://developers.google.com/edge/litert-lm/android)
- **ExecuTorch on the NPU**: the Llama 3 3B Qualcomm tutorial requires "A Qualcomm device with 16GB RAM" and adds "We are continuing to optimize our memory usage to ensure compatibility with lower memory devices" — [ExecuTorch docs](https://docs.pytorch.org/executorch/stable/llm/build-run-llama3-qualcomm-ai-engine-direct-backend.html)
- **Gemini Nano**:
  - Context is about 4,000 tokens.
  - Requires API 26+ and is not supported on devices with an unlocked bootloader.
  - The model must be downloaded on first use, which needs a network connection.
  - The fetched pages list no supported languages, and Hebrew is still undocumented. An English-and-Korean "validated" claim appears only in search snippets and could not be confirmed on the page.
  - Sources: [get started](https://developers.google.com/ml-kit/genai/prompt/android/get-started), [overview](https://developers.google.com/ml-kit/genai/prompt/android)

### Inferences
- **Generative tier with minimal new surface: the ORT GenAI AAR.** It is the same ONNX ecosystem as the ASR, has a Java API, `Adapters` for LoRA hot-swap, and grammar/JSON constraints for closed tool sets. Before adopting it:
  - (a) check version compatibility with the app's ORT (1.22 today; current Maven 1.32.0);
  - (b) remove the telemetry provider and network permissions with manifest-merger `tools:node="remove"` (standard Gradle, no NDK);
  - (c) test whether `libmat.so`'s 4 KB alignment breaks loading on 16 KB-page devices. That is a potential blocker for future Android devices, not tested.
- **LiteRT-LM** is the best-maintained runtime for Gemma and Qwen `.litertlm` files with GPU and NPU support. From Java 17 it is usable through `MessageCallback`, at the cost of pulling in the Kotlin stdlib and coroutines. Without constrained decoding, every tool call must be validated after generation.
- **ExecuTorch** is the only route with Java-native LLM classes and a prebuilt Qualcomm NPU AAR. Each model must be exported to `.pte` in Python, and the API is marked experimental.
- **java-llama.cpp** is easy (plain Java, GGUF, grammars) but stale: its June 2025 llama.cpp likely lacks Qwen3.5, Gemma 4 and LFM3 architectures, and its `.so` is 4 KB-aligned and would have to be copied into `jniLibs`. It is fine for desktop experiments, not recommended for shipping.

### Gaps
- `onnxruntime-android` 1.32.0 and `-qnn` were not inspected for 16 KB alignment.
- Version compatibility between ORT GenAI 0.20 and ORT 1.22 was not checked.
- Not determined: whether the ORT GenAI telemetry is on by default and what it sends, and whether LiteRT-LM's Android NPU path supports mid-range chips beyond the listed HTP and NeuroPilot versions.
- Qualcomm Genie (C/C++ only) and MediaTek NeuroPilot SDK licensing were not researched. Both need JNI, so they are out of scope.

## 5. Measured phone performance (prefill, decode, TTFT, RAM, energy) for 0.3–2B models

### Takeaway
On a 2026 flagship CPU, 0.6–0.8B models decode at 22–45 tok/s and a 2B model (int8) at about 23 tok/s. On mid-range parts (Tensor G3, and a budget TECNO phone whose SoC is not stated) a 0.6B model decodes at 9–13 tok/s on CPU, and a 1.2B model needs **4.9–7.0 s before the first token** for a 263-token prompt on CPU (1.4 s on GPU). Prefill, not decode, is the bottleneck for tool prompts. Cold GPU engine init took 71–122 s with int8 files (1.7–2.4 s with a GPU-composite build), and reported peak memory ranges from 0.7 to 4.7 GB depending on file, backend and context settings. Energy is small per request (≈0.3–0.9 J per generated token for 1.5B 4-bit), and decode energy dominates.

### Cited Findings

#### LiteRT-LM (uploader measurements on retail devices, from the litert-community model cards)
- **Qwen3-0.6B** (int4, 328 MiB, 4K context) — [card](https://huggingface.co/litert-community/Qwen3-0.6B):
  - Galaxy S26: CPU 231 / 21.9 tok/s (prefill / decode); GPU 3,442 / 81.4.
  - **Pixel 8a (Tensor G3): CPU 98 / 13.0; GPU 723 / 43.3.**
  - Samsung SM-S937U1: CPU 212 / 13.0, TTFT 1.28 s, peak 2,697 MB.
  - **TECNO LJ9 (budget): CPU 95 / 9.3, TTFT 2.8 s; GPU 254 / 12.1, TTFT 1.09 s, peak 4,283 MB.**
  - vivo V2502A on the MediaTek MT6993 NPU file: 1,472 / 36.
- **Qwen3.5-0.8B** — [card](https://huggingface.co/litert-community/Qwen3.5-0.8B):
  - Galaxy S26 (SM8850), 256-token prefill: CPU 729 / 44.5 tok/s, TTFT 0.375 s, cold init 11.8 s, peak 2,043 MB; GPU 488 / 31.1, TTFT 0.555 s, **cold init 89.5 s**, 4,723 MB.
  - Galaxy S26, 1,024-token prefill (LiteRT-LM v0.19.0): int8 file on CPU 508 / 42.2, TTFT 2.09 s, init 4.4–4.8 s, 2.3 GB; int8 on GPU 430 / 29.6, TTFT 2.42 s, **init 71–122 s**, 3.4 GB; GPU-composite file on GPU 792 / 55.1, TTFT 1.31 s, init 1.7–2.4 s, **1.0 GB** (on CPU 248 / 46.7, TTFT 4.14 s, 2.7 GB).
  - Galaxy S25 Ultra (8 Elite), 1,024 tokens: GPU 1,569 / 67.2, TTFT 0.67 s, 684 MB; **CPU 146 / 46.1, TTFT 7.05 s**, 1,337 MB.
  - Pixel 9 (Tensor G4) GPU: 432 / 32.8, TTFT 2.40 s.
- **Qwen3.5-2B** (int8, Galaxy S26, 256 tokens): CPU 567 / 22.9, TTFT 0.50 s, init 19 s, peak 3.16 GB; GPU 308 / 19.2, init 93 s, 4.22 GB — [card](https://huggingface.co/litert-community/Qwen3.5-2B)
- **LFM2.5-1.2B** on a Pixel 8a (Tensor G3), 263-token prompt — [card](https://huggingface.co/litert-community/LFM2.5-1.2B-Instruct):
  - GPU: prefill 188–193 tok/s, decode 21 tok/s, **TTFT 1.41–1.44 s**.
  - CPU: prefill 38–54, decode 15–24, **TTFT 4.9–7.0 s**.
  - In Google's AI Edge Gallery on the same phone's CPU, int4 decodes at ~31 tok/s vs ~19 for int8.
- **Gemma 4 E2B** with MTP speculative decoding on S26 Ultra GPU: decode rises from 51.5 to 91.7 tok/s on summarization — [card](https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm)

#### Other runtimes, energy and thermals
- ExecuTorch, quantized Llama 3.2 1B on a OnePlus 12 (XNNPACK + KleidiAI): **50.2 tok/s decode, 260 tok/s prefill** — [PyTorch blog](https://pytorch.org/blog/executorch-beta/) (via search summary)
- **Energy, Qwen2.5-1.5B 4-bit on a Huawei Mate 40 Pro (Kirin 9000)**:
  - llama.cpp: 10.2 tok/s, 8.8 W, **860 mJ/token**.
  - MNN: 21.7 tok/s, 8.7 W, **403 mJ/token**.
  - MNN-AECS: 300 mJ/token.
  - "Decode energy is 16× to 26× more than prefill" (Xiaomi 15 Pro).
  - 20 ShareGPT conversations used 6,031 J on a Xiaomi 15 Pro and 10,438 J on the Mate 40 Pro.
  - Source: [arXiv 2506.19884](https://arxiv.org/html/2506.19884v1)
- **Thermal throttling**:
  - Galaxy S24 Ultra (MLC, GPU): GPU clock floored to 231 MHz by iteration 6, at 78.3 °C.
  - iPhone 16 Pro: throughput down 37.3% when warm and 44.1% when hot.
  - MLC prefill of 258 tokens took 25.1 s on the S24 Ultra.
  - Android's Battery Manager power readings were unreliable under GPU load.
  - Source: [arXiv 2603.23640](https://arxiv.org/html/2603.23640v1)

### Inferences
- **Prefill budget**: a prompt carrying 40–60 tool schemas (~1,500+ tokens) would cost 15–40 s on a Tensor G3-class CPU (38–98 tok/s prefill). Even 3–5 retrieved tools plus a Hebrew utterance (~250 tokens) cost 2.5–7 s on CPU and ~1.3–1.4 s on GPU. The generative tier therefore needs candidate restriction, a prefix-cached system prompt, GPU where available, and a warm engine.
- **Pick 0.6–0.8B over 1.7–2B for the interactive path.** On the Galaxy S26 CPU, Qwen3.5-0.8B decodes about 1.9× faster than Qwen3.5-2B (44.5 vs 22.9 tok/s) and prefills about 1.3× faster (729 vs 567 tok/s). DictaLM-1.7B's Hebrew advantage must be worth the latency, and only the measurement can tell.
- **Memory on the owner's 8 GB phone**: a 1 GB model plus KV cache plus the ~70 MB ASR model fits easily. Keep context at ≤1,024 tokens and export few prefill signatures, as the 4K-context peaks of 2–4.7 GB show. Running ASR and the LM sequentially avoids the CPU contention reported in the prior notes.
- **Energy per request** (derived): 30 generated tokens × 0.3–0.86 J ≈ 9–26 J for a 1.5B model, ≈0.013–0.037% of a typical 5,000 mAh / 3.85 V battery (~69 kJ, assumed capacity). 200 LM requests a day would use about 2.6–7.5%. A 0.6B model should cost roughly 2–3× less. Keeping a model resident costs RAM, not battery.

### Gaps
- No measurements for DictaLM-1.7B, FunctionGemma on mid-range phones, or any model on Snapdragon 7-series or Dimensity 7000/8000 CPUs with the exact quantizations above. The owner's phone SoC is unknown.
- No energy figures for 0.3–0.8B models or for encoders on phones.
- No NPU (QNN) tok/s for 0.6–2B models through ExecuTorch or ORT QNN.

## 6. Fine-tuning recipes and data sizes; feasibility on a 4-core, 15 GB, CPU-only box

### Takeaway
- **Encoders and heads** are trivially trainable on CPU (minutes): ~10+ labeled examples per intent already "work well" for fitted heads, and the Amazon OOS augmentation adds 20%.
- **Small generative tool callers** need thousands to tens of thousands of examples and full fine-tuning, and still plateau around 62–85% outside narrow settings. Arabic FunctionGemma reached 0.62–0.76 function-name accuracy after 41k examples; Octopus v2 reached ~99.5% only on 20 fixed APIs with ~1k examples each.
- **On CPU**, a 270M full fine-tune is an overnight job per epoch (estimate); a ≥1B model is impractical without a GPU.
- **Synthetic Hebrew data** works when translated or generated and then schema-validated (Dicta, AISA). Synthetic data from Gemma 1–3n models makes the trained model a Gemma derivative under the Gemma Terms.

### Cited Findings
- **Google FunctionGemma tutorial**:
  - Setup: TRL `SFTTrainer`, no PEFT config (i.e., full fine-tuning), 8 epochs, lr 5e-5 constant, batch 4, max length 512.
  - Data: **20 training examples**, 2 functions.
  - Result: test accuracy **10% → 80%** (2/20 → 16/20, derived), after about a minute of training (GPU not specified).
  - Source: [gemma.ai fine-tuning](https://gemma.ai/models/functiongemma/fine-tuning/)
- The Mobile Actions dataset is CC-BY-4.0, a 25.7 MB JSONL with a train/eval split field — [HF](https://huggingface.co/datasets/google/mobile-actions)
- **Arabic FunctionGemma (AISA-AR-FunctionCall, Mar 2026)**:
  - Data: **50,810 samples (41,104 train / 4,568 val / 5,079 test)**; 36 tools pruned to 27; 5 tool declarations per example; 5 dialects; 8 domains.
  - Training: **full-parameter SFT** of 268M weights with completion-only masking, **2 epochs, lr 2e-5 cosine, effective batch 32**, 8-bit AdamW, bf16, gradient checkpointing, max length 2,048.
  - Parse failures: 80.7% → 0.76%.
  - **Function-name accuracy**: MSA 0.086 → 0.761; Gulf 0.053 → 0.697; Egyptian 0.049 → 0.683; Levantine 0.063 → 0.695; Maghrebi 0.045 → 0.616.
  - Data and model licenses: not stated.
  - Source: [arXiv 2603.16901](https://arxiv.org/html/2603.16901)
- **Octopus v2** (Gemma 2B; weights CC-BY-NC-4.0, learn only):
  - Method: "functional tokens" turn function selection into single-token classification.
  - Data: 20 Android APIs, ~1,000 samples per API (secondary summary).
  - Result: 99.524% on the authors' evaluation set.
  - Sources: [arXiv 2404.01744](https://arxiv.org/abs/2404.01744), [HF card](https://huggingface.co/NexaAIDev/Octopus-v2)
- **Non-English tool-calling data**:
  - Bulgarian TUCAN: 10,035 bilingual function-calling examples, up to +28.75% accuracy on BgGPT 2.6B–27B ([arXiv 2506.23394](https://arxiv.org/abs/2506.23394), abstract-level).
  - Arabic: Glaive and xLAM data translated by an LLM to tune Fanar ([arXiv 2509.20957](https://arxiv.org/abs/2509.20957), abstract-level).
  - mAPICall-Bank: 11 languages built with an LLM translation pipeline ([arXiv 2604.13286](https://arxiv.org/abs/2604.13286), abstract-level).
  - ITC: 3,571 APIs and 17,540 tasks across 40 countries; fine-tuning helps non-English queries ([arXiv 2603.05515](https://arxiv.org/abs/2603.05515), abstract-level).
- **Dicta's Hebrew tool-call data**: Toucan conversations translated to Hebrew, with post-processing so each tool-call JSON "is valid and matches the expected schema" — [arXiv 2602.02104](https://arxiv.org/html/2602.02104)
- **Small-data LLM routing**: UDRIL LoRA-tuned an 8B model on 5 utterances per intent with k = 3 candidates in the prompt — [arXiv 2507.01541](https://arxiv.org/html/2507.01541v1)
- **LFM3** ships fine-tuning notebooks for SFT, DPO and GRPO, one titled "Call the right tools in a 108-tool phone app" — [card](https://huggingface.co/LiquidAI/LFM3-1.7B)
- **Encoder and head data sizes**:
  - Decision Maker heads: ≥4–8 examples per class beat descriptions; ~10+ per class "works well". The docs suggest generating synthetic examples with Gemma 4 E4B (Apache-2.0) ([docs](https://developers.google.com/edge/mediapipe/solutions/decision/decision_maker)).
  - OVOS Model2Vec classifier: 4.95M templated rows, AdamW lr 1e-3, batch 512, 3 epochs ([card](https://huggingface.co/OpenVoiceOS/ovos-m2v-intents-multilingual)).
  - Amazon OOS augmentation: 0.2 × the training set ([arXiv 2410.01627](https://arxiv.org/html/2410.01627v1)).
  - MASSIVE he-IL: 11,514 / 2,033 / 2,974 utterances (train/dev/test), CC BY 4.0 — [HF dataset](https://huggingface.co/datasets/AmazonScience/massive).
- **CPU-only evidence**: one blog fine-tuned a 0.5B model with LoRA on an Intel NUC (64 GB RAM; core count not stated) in about 10 minutes for 50 examples — [blog](https://blog.bjdean.id.au/2025/06/fine-tuning-small-language-models-on-a-basic-desktop-pc/). No measured CPU training time for 270M–2B models was found.
- **Gemma Terms**: "Model Derivatives" include models trained via "synthetic data Outputs by Gemma" — [Gemma Terms](https://gemma.ai/resources/terms/)

### Inferences
- **Training cost** (derived, ≈6 × trainable-path params × tokens, assuming 0.1–0.3 TFLOPS effective on 4 CPU cores, which was not measured):
  - **Encoder head plus full fine-tune** (e5-small, ~21M transformer params; 20k utterances × 16 tokens): ~4×10¹³ FLOPs, about **minutes**. dictabert-tiny takes seconds. SetFit-style contrastive tuning multiplies this by the number of pairs: still under an hour.
  - **FunctionGemma 270M full fine-tune** (20k examples × 200 tokens = 4M tokens; ~1.6 GFLOP/token including the 256k-vocab LM head): ~6×10¹⁵ FLOPs, about **6–18 h per epoch**. LoRA saves about a third. Feasible overnight but slow to iterate.
  - **1.7B LoRA** (≈4 × params × tokens): ≈2.7×10¹⁶ FLOPs, about 4× the 270M job, i.e. roughly 1–3 days per epoch. A borrowed or free GPU (e.g., a hosted notebook) is the practical route if the owner allows one.
- **Recipe for the generative tier**, should one be built:
  - Data: Hebrew utterances for each of the ~40–60 tools (≥200–1,000 per tool, following Octopus and AISA), from the app's own templates plus paraphrases. Validate each tool call against the schema and keep stable English tool identifiers.
  - Hard examples: OOS and near-miss negatives, plus multi-turn corrections.
  - Training: full fine-tune for 270M; LoRA for 0.6–1.7B. Evaluate on the blind real-phrase set.
  - Generator: Gemma 4, Qwen or Claude as the paraphrase generator avoids the Gemma 1–3n derivative clause. Owner rules on outside services still apply.
- **Encoder recipe**: a joint model with an intent head on [CLS], optionally a BIO slot head, and an explicit OOS class, trained on MASSIVE he-IL mapped to the app's intents plus the app's own examples. Cross-entropy with label smoothing, 3–10 epochs. Calibrate on the dev split.

### Gaps
- No published measured CPU training times for 0.27–2B models. AISA did not report its hardware or time.
- No Hebrew fine-tuning results for any small tool-caller.
- The Mobile Actions example count was not extracted.
- The AISA data and model licenses are not stated.
- Octopus v2's per-API data count rests on a secondary summary.

## 7. Hybrid architectures (rules → classifier/embeddings → LLM): accuracy/latency trade-offs and guarding against wrong actions

### Takeaway
Published hybrids show that a cheap classifier plus uncertainty-gated escalation gets within ~2–4 F1 points of an LLM-only system at ~45–57% lower latency (Amazon). An escalation LLM restricted to 3 candidate intents can beat larger LLMs (UDRIL). The OVOS pipeline adds a static-embedding classifier next to its deterministic matchers rather than replacing them. Google now ships the "embedding + fitted head + calibrated, conformal output" layer as a Java task (Decision Maker). Hybrids keep small-model errors from triggering actions with a closed label set, calibrated abstention, candidate restriction, constrained decoding, and deterministic confirmation for risky actions.

### Cited Findings
- **Amazon hybrid** (SetFit with negative augmentation; MC dropout p = 0.1 with M = 20 samples, and a query whose sampled labels disagree goes to an LLM): F1 0.697 vs 0.736 for Haiku alone (0.740 vs 0.760 excluding one dataset) at **0.549× Haiku's latency**; with Mistral Large, 0.701 vs 0.735 at 0.428× latency — [arXiv 2410.01627](https://arxiv.org/html/2410.01627v1)
- **UDRIL**: a classifier handles most queries; reconstruction-error uncertainty routes to an LLM restricted to k = 3 candidates; average HINT3 F1 is 0.761 vs 0.745 for Haiku and 0.752 for Mistral-7B two-step (the two papers report different Haiku figures). Latency is not reported — [arXiv 2507.01541](https://arxiv.org/html/2507.01541v1)
- **OVOS**: the manual presents the m2v classifier as an addition to the Adapt and Padatious matchers, not a replacement, and says the three together recognize best — [OVOS manual](https://openvoiceos.github.io/ovos-technical-manual/m2v_pipeline) (via search summary). Its multilingual classifier scores 0.846 on gold sentences — [card](https://huggingface.co/OpenVoiceOS/ovos-m2v-intents-multilingual)
- **LFM3** supports deferred tools and tool search (`defer_loading=True`), so not every tool has to be placed in the prompt up front — [card](https://huggingface.co/LiquidAI/LFM3-1.7B). This is the ToolRAG pattern built into the model's tool format (details as named on the card, not tested).
- **Constrained output**: ORT GenAI has tool calling and constrained decoding since v0.16.0 ([releases](https://github.com/microsoft/onnxruntime-genai/releases)). LiteRT-LM's Android API has none and relies on manual tool execution ([guide](https://developers.google.com/edge/litert-lm/android)).
- **Calibrated closed-set decisions without generation**: Decision Maker returns a calibrated probability, a confidence value and a conformal set — [docs](https://developers.google.com/edge/mediapipe/solutions/decision/decision_maker)

### Inferences
- **Target architecture for "perfect"** (to be validated by the main session's measurements):
  - **T0 Modes and pending confirmations**: unchanged.
  - **T1 Rules**: the current ordered regex rules, with high precision. Each rule's verdict is logged with its rule ID.
  - **T2 Closed-set classifier**: an encoder or embedding head over all intents plus OOS, calibrated. When confident and the slots parse, act. In the middle band, show 2–3 chips. On OOS, answer honestly. This tier should resolve most of what T1 misses.
  - **T3 Optional generative tier**: only for multi-slot or compound requests and T2's uncertain band. It sees the top-3 to top-5 intents' schemas, emits grammar-constrained JSON (ORT GenAI) or validated tool calls (LiteRT-LM), and is re-validated by the same slot parsers.
  - **Disagreement rule**: if T2 and T3 disagree on a risky intent, ask; never act.
- **Guardrails** (unchanged from 9.12, now with numbers):
  - Risky intents always need deterministic confirmation.
  - Thresholds are tuned to keep the false-action rate under 0.5% on the blind set.
  - Untrusted text (notifications, SMS, ZIM) never enters a prompt that can call tools.
- **Latency budget**: T1 and T2 respond in milliseconds. T3 costs about 1.3–7 s on mid-range phones (section 5), so it must be rare (target <5–10% of requests) and show an immediate "thinking" UI.

### Gaps
- No published hybrid evaluation in Hebrew.
- No production numbers on the share of requests escalated to an LLM in a phone assistant.
- The OVOS manual statement comes via a search summary; the page was not fetched.
- No primary data on how often conformal prediction sets trigger clarifications in voice UIs.
