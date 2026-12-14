# Open Hebrew language and speech resources for an offline Hebrew voice assistant on Android (state as of 14 Dec 2026)

Scope: morphology, prefix segmentation, spelling variation, named entities and gazetteers, number/date/time normalization, diacritization, and what changed in Hebrew ASR/TTS since the 9 Dec 2026 research. This file builds on `.claude/skills/ozer13/references/research/offline-voice-stack.md`, `skills-intents-architectures.md` and `report.md` and does not repeat them, except where a finding there is now contradicted or sharpened. Items marked **(measured here)** are counts I computed on 14 Dec 2026 from the downloaded public data at the cited URL. Usage-path labels: **on-device** (Java / data table / ONNX on the app's ONNX Runtime), **precompute** (run offline on a PC or in CI, ship a compact table), **learn-only** (license blocks shipping).

---

## Q1. Morphology for command understanding: analyzers, lemmatizers, lexicons, and a full verb-conjugation table

### Takeaway
No permissively licensed Hebrew morphological lexicon exists. Hspell and HebMorph are AGPL, including their word lists. MILA's lexicon is GPL or non-commercial per secondary sources. YAP's code is Apache-2.0, but its lexicon is excluded. UniMorph, Wiktionary/kaikki and the IAHLT UD treebanks are share-alike, and UD-HTB is also non-commercial. Dicta's neural analyzers (DictaBERT-joint, -lex, -seg, -morph; CC BY 4.0) are the best permissive option, but they are 45M–185M-parameter BERTs with custom heads and no official ONNX export. A downloadable conjugation table does exist: kaikki.org's Hebrew extract of English Wiktionary has 2,153 verbs with full past/present/future/imperative tables and binyan codes, and all 49 typical assistant verbs I checked are in it. But its forms are mostly vocalized, infinitives sit under a parser-error tag, and the data is CC BY-SA 4.0. For about 300 command verbs, the efficient path is a small rule-based conjugator per binyan (original code), with kaikki and DictaBERT used only offline as oracles to generate and verify a compact surface-form table.

### Cited Findings

#### Dicta's neural morphology models (all CC BY 4.0)
- **Release dates.**
  - dictabert-lex: 2026-10-25.
  - dictabert-joint: 2026-09-30.
  - dictabert-seg, dictabert-morph, dictabert-syntax and dictabert-large-char-menaked: 2026-09-15.
  - dictabert-tiny-joint and dictabert-tiny-parse: 2024-04-04; dictabert-tiny: 2024-06-05.
  - DictaLM-3.0 (1.7B/24B, Apache-2.0) and neodictabert-bilingual-embed (2026-02-02) are also in the org.

  — [HF API, dicta-il models](https://huggingface.co/api/models?author=dicta-il&limit=200&full=true)
- **Model sizes (fp32 safetensors) and custom code.**

  | Model | Size | Custom heads (trust_remote_code) |
  |---|---|---|
  | dictabert-joint | 744.1 MB | `BertForJointParsing.py`, `BertForMorphTagging.py`, `BertForPrefixMarking.py`, `BertForSyntaxParsing.py` |
  | dictabert-lex | 737.9 MB | adds `BertForLexPrediction.py` |
  | dictabert-seg | 739.8 MB | `BertForPrefixMarking.py` |
  | dictabert-morph | 737.6 MB | `BertForMorphTagging.py` |
  | dictabert-tiny-joint | 180.9 MB | — |
  | dictabert-tiny | 179.6 MB | — |

  — HF file trees: [joint](https://huggingface.co/api/models/dicta-il/dictabert-joint/tree/main), [lex](https://huggingface.co/api/models/dicta-il/dictabert-lex/tree/main), [seg](https://huggingface.co/api/models/dicta-il/dictabert-seg/tree/main), [morph](https://huggingface.co/api/models/dicta-il/dictabert-morph/tree/main), [tiny-joint](https://huggingface.co/api/models/dicta-il/dictabert-tiny-joint/tree/main)
- **dictabert-tiny-joint card.**
  - 45.2M parameters.
  - One model does prefix segmentation, morphological disambiguation, lemmatization ("lex"), dependency parsing and NER.
  - Output formats are `json`, `ud` and `iahlt_ud`. Each token has `seg` (e.g. "בשנת" → ["ב", "שנת"]), `lex`, `morph` (prefixes tagged ADP/CCONJ/DET under `morph.prefixes`, plus a suffix and `suffix_feats`) and `syntax`. NER comes out as `ner_entities`.
  - Unneeded heads can be switched off (`do_lex=False`, etc.).
  - The card says the base joint model is "more precise", but it gives no accuracy numbers and no ONNX or speed information.
  - Paper: "MRL Parsing Without Tears: The Case of Hebrew" (arXiv 2403.06970).

  — [dictabert-tiny-joint card](https://huggingface.co/dicta-il/dictabert-tiny-joint)
- **No ONNX for the analyzers.** A Hugging Face search for "dictabert" finds third-party ONNX exports only for NER (`onnx-community/dictabert-ner-ONNX`) and the nikud model (`onnx-community/dictabert-large-char-menaked-ONNX`). None exists for joint, lex, seg or morph. There are also "handler" repackagings (`Hiveurban/dictabert-joint-handler`) and an IAHLT NER baseline. — [HF search](https://huggingface.co/api/models?search=dictabert&limit=100)

#### Lexicon-based analyzers and lexicons (licenses)
| Resource | What it is | License | Usage path | Source |
|---|---|---|---|---|
| **Hspell** 1.4 (June 2017, last release) | Spell checker plus morphological analyzer listing every reading (prefix + inflected base); word lists generated from noun stems and verb roots | AGPLv3; proprietary use requires negotiating with the authors | learn-only | [Hspell FAQ](https://hspell.sourceforge.net/about.html) (the main site hspell.ivrix.org.il returned 503) |
| **HebMorph** | Search-oriented Hebrew analyzer built on Hspell | AGPLv3; "not only the programs … but also the dictionary files and the generated word lists, are licensed under the AGPL" | learn-only | [HebMorph README](https://github.com/synhershko/HebMorph) |
| **MILA lexicon / analyzer** (Technion) | About 25,000 lexicon items; analyzer for undotted text returning all analyses | Secondary sources: lexicon "GPLv3, free for non-commercial use", analyzer GPLv3. Official site not reached | learn-only until verified | [resources list](https://github.com/mnikahava/Resources); [LREC 2006 paper](https://www.mpi.nl/lrec/2006/pdf/rix13-itai-paper.pdf) |
| **YAP** (ONLP Lab) | Lexicon-based morphological analysis (HEBLEX), disambiguation and dependency parsing | Code Apache-2.0, but "The Apache license does not apply to the BGU Lexicon" (owned by MILA; contact for licensing); needs 6 GB RAM | learn-only | [YAP README](https://github.com/OnlpLab/yap) |
| **UniMorph heb** | Wiktionary-derived inflection tables in `heb` (unvocalized), `heb-voc` (with nikud) and `from_UD_unvoc` files; "partially verified by native speakers" | CC BY-SA 3.0 (share-alike) | precompute, with share-alike on the derived table | [unimorph/heb](https://github.com/unimorph/heb) |
| **UD Hebrew-HTB** | 6,143 sentences / 160,195 words, news | **CC BY-NC-SA 4.0** (non-commercial) | research only | [README and stats](https://github.com/UniversalDependencies/UD_Hebrew-HTB) |
| **UD Hebrew-IAHLTwiki** | 5,039 sentences / 140,961 words, wiki, manual lemmas | CC BY-SA 4.0 | precompute (share-alike) | [README and stats](https://github.com/UniversalDependencies/UD_Hebrew-IAHLTwiki) |
| **UD Hebrew-IAHLTknesset** | 2,883 sentences / 67,007 words, "government spoken", manual lemmas | CC BY-SA 4.0 | precompute (share-alike) | [README and stats](https://github.com/UniversalDependencies/UD_Hebrew-IAHLTknesset) |
| **Stanza** | Hebrew default package "combined", plus IAHLT-based entries (`iahlt_charlm`, `iahlt_xlm-roberta-lora`) and an AlephBertGimmel option | Python/PyTorch; not on-device | precompute | [default_packages.py](https://github.com/stanfordnlp/stanza/blob/main/stanza/resources/default_packages.py) |

#### Downloadable conjugation tables
- **kaikki.org Hebrew (wiktextract over English Wiktionary).**
  - Extracted on 2026-10-30 from the enwiktionary dump of 2026-10-01.
  - `kaikki.org-dictionary-Hebrew.jsonl` is about 57.4 MB and marked "DEPRECATED".
  - The page lists 14,397 distinct words and per-part-of-speech counts (5,056 verbs, 12,447 nouns; these look like sense counts, since the JSONL has 3,720 verb entries, see below).
  - The page names no license; it asks for citation of the wiktextract paper (LREC 2022).

  — [kaikki.org Hebrew](https://kaikki.org/dictionary/Hebrew/index.html)
- **Wiktionary's license.** The underlying Wiktionary text is "dual-licensed … under both the Creative Commons Attribution-ShareAlike 4.0 International License (CC-BY-SA) and the GNU Free Documentation License (GFDL)". — [Wiktionary:Copyrights](https://en.wiktionary.org/wiki/Wiktionary:Copyrights)
- **What the kaikki JSONL actually contains (measured here).**
  - **Coverage.** 3,720 entries have pos=verb, and 2,153 of them carry a conjugation table. Each table has past, present, future and imperative forms tagged by person, gender and number. Negative imperative appears as "אַל + Second person future tense".
  - **Binyan.** 2,694 verbs have a binyan code in the `he-verb` head template: pi 853, pa 736, hif 387, hit 275, pu 216, nif 151, huf 70.
  - **Spelling of the forms.** Tensed forms are mostly vocalized: 62,286 forms with nikud against 12,848 without. Where both exist they come in pairs, e.g. "תיהנה / תֵּהָנֶה" or "ניהנה / נֵהָנֶה".
  - **Infinitives.** 1,981 verbs have an infinitive, but only 81 verbs have a form properly tagged `infinitive`; 1,968 carry it as a form tagged `error-unrecognized-form`, which is a parser quirk (e.g. "לְהַדְלִיק", "לְהִתְקַשֵּׁר", "לְבַטֵּל", "לשלוח / לִשְׁלֹחַ"). Verbal nouns (`noun-from-verb`) exist for 1,964 verbs.
  - **Command verbs.** All 49 command verbs I tested are present, with 28–74 tensed forms each: הדליק, כיבה, שלח, התקשר, חייג, פתח, סגר, הזכיר, קבע, מחק, הפעיל, הפסיק, עצר, ביטל, הגביר, הנמיך, כתב, רשם, קרא, ניווט, נסע, צילם, הקליט, שמע, ניגן, חיפש, מצא, אמר, סיפר, תרגם, חישב, הוסיף, הוריד, העלה, שינה, עבר, החליף, השתיק, הראה, הציג, השמיע, ענה, התחיל, המשיך, חזר, שמר, זכר, הזמין, כיוון.
  - **Unvocalized imperatives.** Among the 49, they appear only for some pa'al verbs (סגור, מחוק, עצור, כתוב, רשום, שמור, זכור, אמור, עבור, חזור). For the hif'il and pi'el command verbs, the imperative is given only with nikud.

  — [kaikki Hebrew JSONL](https://kaikki.org/dictionary/Hebrew/kaikki.org-dictionary-Hebrew.jsonl)
- **Pealim.** I found no terms of use or license for pealim.com's tables. The related iOS app is "© Daniil Skrobov". — [pealim.com/about](https://pealim.com/about); [App Store listing](https://apps.apple.com/app/id1471873887)

### Inferences
- **The licensing landscape forces a choice.** No Hebrew lexicon can ship in a non-GPL app without either share-alike (CC BY-SA: UniMorph, kaikki, IAHLT) or a rights negotiation (Hspell, MILA, BGU). Dicta's CC BY 4.0 models are the only permissive *source of analyses*. Tables generated by running them are derived data that can ship with attribution.
- **Recommended path for about 300 command verbs (precompute + on-device table).**
  1. **Write a Java conjugator per binyan and weak-root class** (original code). It generates the forms commands actually use, in standard unvocalized spelling: imperative m/f/pl, future 2nd person m/f/pl (the polite imperative "תדליק / תדליקי / תדליקו"), infinitive, 1st-person future ("אני אתקשר"), and the verbal noun ("הדלקה", "ביטול"). Infinitives are mostly derivable from the future: יסגור→לסגור, יחפש→לחפש, יתקשר→להתקשר, ידליק→להדליק (hif'il needs ה), ייכנס→להיכנס.
  2. **Verify every generated form in a JVM test against kaikki's tables** (and optionally UniMorph), with kaikki used only as an un-shipped test oracle. That keeps CC BY-SA off the APK.
  3. **Emit a surface→(lemma, binyan, mood/tense, person, gender, number) table.** Roughly 300 verbs × about 15 command-relevant forms × about 1.3 spelling variants gives about 6,000 rows, well under 100 KB. Template rules then name a lemma (`<lemma:הדליק>`) instead of hand-listing alternations like HA's `(הדלק|הדליקי|הדלקה|להדליק|תדליק[י])`.
- **Getting standard spellings out of vocalized forms.** kaikki and Dicta mostly give vocalized forms, so a small nikud→ktiv-male converter is needed (see Q3). Alternatively, take only the unvocalized variants kaikki already provides.
- **Use DictaBERT-joint or -lex offline as a discovery tool.** Lemmatize MASSIVE he-IL, HA's Hebrew sentences and the assistant's own failure logs, then rank which verbs and nouns matter. This is a CI/PC job with Python and PyTorch; its outputs are CC BY 4.0-derived and need attribution.
- **On-device neural morphology is possible but not first.** An int8 export of dictabert-tiny-joint would be roughly 45–50 MB (estimated at 1 byte per parameter). It needs:
  - a custom ONNX export of the heads;
  - a WordPiece tokenizer in Java;
  - Java re-implementations of each head's decoding.

  Justify it only if the failure analysis (plan stage 0) shows morphology errors that a table cannot fix.

### Gaps
- No accuracy figures for dictabert-tiny-joint against the base model, and no latency on any phone CPU.
- MILA's current official license wasn't verified (site not reached). Pealim's terms weren't found.
- Wikidata lexemes (CC0) could be a share-alike-free source of Hebrew forms, but my SPARQL count of Hebrew lexemes and forms failed, so coverage is unknown.
- Trankit's Hebrew support wasn't checked.

---

## Q2. Prefix segmentation (ו/ה/ב/כ/ל/מ/ש and combinations), the definite article inside multi-word names, and ambiguity handling

### Takeaway
About a third of Hebrew surface tokens carry prefixes or clitics: 30–34% are multiword tokens across all three UD Hebrew treebanks. Neural segmenters (dictabert-seg/-joint, Stanza, YAP) are accurate but heavy, so for short spoken commands the right design is lexicon-gated stripping:
1. try the unsegmented word first;
2. then strip only legal proclitic sequences;
3. accept a split only when the remainder matches something known (a verb-form table entry, a device list, a template slot).

Fold the article ה on **every** word of multi-word names, including the ה hidden after ב/ל/כ. Use the neural segmenters offline to build and validate the lexicon and test sets.

### Cited Findings
- **UD Hebrew conventions.** Prefixes ב, ל, כ, מ, ו, ה and ש are annotated as separate syntactic words, and pronominal clitics are split off. — [UD Hebrew documentation](https://universaldependencies.org/he/index.html)
- **How common multiword tokens are** (counts from UD stats; percentages computed here):
  - HTB: 36,783 of 114,648 tokens (32%).
  - IAHLTwiki: 34,692 of 103,395 (34%).
  - IAHLTknesset (spoken): 15,377 of 50,499 (30%).

  — [HTB stats](https://github.com/UniversalDependencies/UD_Hebrew-HTB); [IAHLTwiki stats](https://github.com/UniversalDependencies/UD_Hebrew-IAHLTwiki); [IAHLTknesset stats](https://github.com/UniversalDependencies/UD_Hebrew-IAHLTknesset)
- **Dicta segmenters.** dictabert-tiny-joint outputs `seg` splits such as "בשנת" → ["ב", "שנת"] and tags prefixes as ADP/CCONJ/DET. dictabert-seg is a separate 739.8 MB model with a `BertForPrefixMarking` head. — [tiny-joint card](https://huggingface.co/dicta-il/dictabert-tiny-joint); [dictabert-seg tree](https://huggingface.co/api/models/dicta-il/dictabert-seg/tree/main)
- **The app today.**
  - `HebText` treats "הובכלמשד" as prefix letters.
  - `prefixVariants` generates article and prefix variants plus acronym forms (e.g. "רמבם" → רמב"ם).
  - `Txt.dropShin` strips a leading ש from message bodies ("שאני מאחר" → "אני מאחר").

  — `/home/user/ozer-ishi-android/ozer13/app/src/main/java/il/ozer/assistant/core/HebText.java`; `/home/user/ozer-ishi-android/ozer13/app/src/main/java/il/ozer/assistant/core/Txt.java`
- **Official name lists vary in article and abbreviation.** Jerusalem's official street name "שד הרצל" has the synonyms "הרצל שד" and "שדרות הרצל". In Beit Shemesh, "הרצל" has the synonyms "הרצל ש" and "ב שמש הרצל". — [data.gov.il streets-with-synonyms, datastore query](https://data.gov.il/api/3/action/datastore_search?resource_id=bf185c7f-1a4e-4662-88c5-fa118a244bda&q=%D7%94%D7%A8%D7%A6%D7%9C&limit=6)

### Inferences
- **Algorithm for short commands (on-device, pure Java).**
  - **Candidates.** For each token *w*, the readings are *w* itself plus every split *p* + *r*, where *p* comes from a closed list of legal proclitic sequences. Single prefixes: ו, ה, ב, כ, ל, מ, ש. Common combinations: וה, וב, ול, ומ, וש, שה, שב, של, שמ, כש, מש, לכש, וכש, ומה, שכש. *r* must be at least 2 letters.
  - **Acceptance.** A stripped reading counts only if *r* is in a lexicon: the verb-form table from Q1, a function-word list, or a slot list built from the device (contacts, nicknames, apps, places, user commands, note titles).
  - **Ranking.**
    1. Exact match of the unsegmented token.
    2. The shortest prefix that yields a list or slot match.
    3. Template position: a slot expecting a destination prefers stripping ל/ל+ה.
  - **Ties.** Return all candidates to the matcher, as hassil-style matching does, instead of choosing early.
- **Examples where gating prevents errors.** "שלמה" (a name, or ש+למה), "מלאכי" (a name, or מ+לאכי), "בלה" (a name, or ב+לה), "הדס" (a name starting with a root ה). Contact and nickname lists decide these.
- **The article after ב/ל/כ.** Spoken "לסלון" or "בטלוויזיה" can hide ל+ה+סלון. When a ב/ל/כ prefix is stripped, match the remainder against list values both with and without their leading ה.
- **Multi-word names.** Hebrew marks definiteness on the noun *and* its adjectives ("האור הראשי"), but only on the last noun of a construct chain ("בית הספר"). Folding a leading ה off every word on both sides (query and list value) covers both cases. Keep the unfolded form for an exact-match bonus and for display. The risk is merging names that differ only by an initial ה ("הדר" / "דר"), which is rare; rank exact unfolded matches first.

### Gaps
- No published accuracy for Hebrew segmentation of short spoken commands or ASR output. Treebank numbers are on news, wiki and Knesset text.
- No phone latency for dictabert-seg or tiny-joint.

---

## Q3. Spelling variation (כתיב מלא/חסר): normalization approaches, the Academy's rules, common misspellings

### Takeaway
The Academy of the Hebrew Language's 2017 rules define the standard unvocalized spelling. Real inputs still vary, though: ASR output, contact names, app labels, official street names and Wikidata aliases all disagree (וואטסאפ / ווטסאפ / ואטסאפ). The cheap, robust technique is two-stage matching:
1. a **skeleton key** that neutralizes matres lectionis (ו/י), doubled וו/יי, geresh variants, final letters and nikud, used to *generate* candidates;
2. full-form edit distance plus list membership to *rank* them.

Variant tables can be precomputed from the street-synonyms file, Wikidata aliases and kaikki's paired vocalized/unvocalized forms. I found no permissively licensed Hebrew spelling normalizer.

### Cited Findings
- **The Academy's 2017 rules** (per a search summary; the PDF itself blocked automated download with HTTP 403):
  - They are a new version of the rules for unvocalized spelling and no longer derive from the vocalized-spelling rules.
  - They set the "main spelling of Hebrew today", the full (standard) spelling.
  - The Academy prefers the term "הכתיב חסר הניקוד" over "כתיב מלא".

  — [Academy rules PDF, 2017](https://hebrew-academy.org.il/wp-content/uploads/klalei-haktiv-2017.pdf)
- **Wikidata (CC0) records variant Hebrew spellings of app names as aliases** (checked here):
  - WhatsApp: label "וואטסאפ", aliases "ווטסאפ", "ואטסאפ".
  - YouTube: "יוטיוב", aliases "יו-טיוב", "יו טיוב", "יוטוב".
  - Spotify: "ספוטיפיי", alias "ספוטיפי".
  - Telegram: "טלגרם".
  - Waze: the Hebrew label is the Latin "Waze", with alias "וייז".

  — [WhatsApp Q1049511](https://www.wikidata.org/wiki/Q1049511); [YouTube Q866](https://www.wikidata.org/wiki/Q866); [Spotify Q689141](https://www.wikidata.org/wiki/Q689141); [Telegram Q15616276](https://www.wikidata.org/wiki/Q15616276); [Waze Q942327](https://www.wikidata.org/wiki/Q942327); license: "Wikidata requires a CC0 license" — [Wikidata:Licensing](https://www.wikidata.org/wiki/Wikidata:Licensing)
- **The official streets file has 2.4 rows per street.** It has 152,882 rows against 64,027 official streets. Each row is marked `official` or `synonym of <code>`, with abbreviation and word-order variants such as "שד הרצל", "הרצל שד" and "שדרות הרצל". — [streets with synonyms (data.gov.il)](https://data.gov.il/dataset/israel-streets-synom); [official streets](https://data.gov.il/dataset/321)
- **kaikki pairs unvocalized with vocalized spellings for some verb forms** (e.g. תיהנה / תֵּהָנֶה). The split is 12,848 unvocalized against 62,286 vocalized tensed forms (measured here). — [kaikki Hebrew JSONL](https://kaikki.org/dictionary/Hebrew/kaikki.org-dictionary-Hebrew.jsonl)
- **The first-names file contains raw spelling noise.** It is the Population Authority's 116,673-row list, and its first rows include entries like "אאברהם". — [data.gov.il first names](https://data.gov.il/dataset/firs-name)

### Inferences
- **The skeleton key (on-device).**
  1. Strip nikud.
  2. Unify geresh and gershayim ("׳" and "'"; "״" and '"').
  3. Map final letters to medial ones (HebText already does this).
  4. Collapse וו→ו and יי→י.
  5. Remove ו/י that are not word-initial.

  Examples: "תוכנית" and "תכנית" both become "תכנת"; "חייג" and "חיג" become "חג"; "וואטסאפ", "ווטסאפ" and "ואטסאפ" become "ואטסאפ". The skeleton over-merges (שיר / שר, דוד / דד), so it should only produce candidates, which are then ranked by full-form edit distance and by membership in a device list.
- **Converting nikud to standard spelling.** A small rule converter is needed to turn vocalized Dicta or kaikki forms into standard spelling: hiriq in an open syllable becomes י, holam and kubutz become ו, consonantal ו becomes וו inside a word, and consonantal י becomes יי. Its rules should be checked against the Academy PDF, which wasn't readable here.
- **Precomputed variant tables.**
  - Streets: synonym lists per official code, which also teach abbreviation patterns (שד׳ = שדרות, רח׳ = רחוב).
  - Apps: Wikidata labels and aliases for the apps installed on typical Israeli phones, refreshed at build time.
  - Verbs: the forms table from Q1 in both spellings.

### Gaps
- The Academy PDF couldn't be read (403), so specific rule numbers and exceptions are not quoted.
- No corpus of common Hebrew user misspellings, and no open Hebrew spell-normalizer with a permissive license, was found. Hspell is AGPL.

---

## Q4. Named entities and gazetteers: Hebrew NER, official locality and street lists, first names, transliterated brand and app names

### Takeaway
For commands, gazetteers beat NER. Official Israeli lists on data.gov.il are open, small and updated weekly:
- 1,327 localities;
- 64,027 streets, plus 152,882 rows with synonyms;
- a localities file in Hebrew, English, Arabic and Russian;
- 468 junction names under CC-BY;
- 116,673 first names, last refreshed 2021.

Hebrew NER exists (DictaBERT-NER, 13 entity types including TIMEX and INFORMAL, CC BY 4.0) with an int8 ONNX export of 185 MB. That is too heavy to run per utterance for the value it adds, so it is best used offline to mine names. Wikidata (CC0) supplies Hebrew spellings of foreign brand and app names. The app today matches places only against the Zmanim city list, and contacts only by edit distance ≤ 1.

### Cited Findings

#### Official lists on data.gov.il (CKAN API, checked 14 Dec 2026)
| Dataset (publisher) | Rows | Fields | Format / size | Update | License field | Source |
|---|---|---|---|---|---|---|
| רשימת ישובים בישראל (Population and Immigration Authority) | 1,327 | locality code, Hebrew name, Latin name, subdistrict, bureau, regional council | CSV 80 KB (Hebrew or English headers); XML | weekly (last 2026-12-13) | "Other (Open)" | [dataset](https://data.gov.il/dataset/citiesandsettelments); [sample](https://data.gov.il/api/3/action/datastore_search?resource_id=5c78e9fa-c2e2-4771-93ff-7f400a12f7ba&limit=4) |
| יישובים ומדינות (National Digital Agency) | 1,256 | Hebrew, English, Arabic, Russian names; ITM X/Y; distances to borders | CSV 121 KB (resource dated 2025-03-04) | irregular | "Other (Open)" | [dataset](https://data.gov.il/dataset/unified); [sample](https://data.gov.il/api/3/action/datastore_search?resource_id=e9701dcb-9f1c-43bb-bd44-eb380ade542f&limit=4) |
| רשימת רחובות ישראל (Population Authority) | 64,027 | locality code and name, street code and name | CSV 1.9 MB; XML 8.2 MB | weekly (last 2026-12-13) | empty | [dataset](https://data.gov.il/dataset/321); [sample](https://data.gov.il/api/3/action/datastore_search?resource_id=9ad3862c-8391-4b2f-84a4-2d4c68625f4b&limit=4) |
| רשימת רחובות - קובץ עם סינונימיים (Population Authority) | 152,882 | region, city, street code and name, `official` or `synonym of N` | CSV 9.3 MB; XML 47 MB | weekly | empty | [dataset](https://data.gov.il/dataset/israel-streets-synom) |
| שמות פרטיים בישראל (Population Authority) | 116,673 | first name only (no counts, gender or year) | CSV 1.5 MB (resource 2021-06-21) | "Year", but not refreshed since | "Other (Open)" | [dataset](https://data.gov.il/dataset/firs-name); [sample](https://data.gov.il/api/3/action/datastore_search?resource_id=c4fb2685-381f-4e99-a88e-b9b7ed703117&limit=4) |
| שמות צמתים ומחלפים (Ministry of Transport) | 468 | Hebrew, Arabic and Latin names, roads, status, ITM X/Y | CSV 70 KB (2025-07-28) | irregular | **CC-BY** | [dataset](https://data.gov.il/dataset/zmt_names); [sample](https://data.gov.il/api/3/action/datastore_search?resource_id=09bbc3b7-7289-4beb-97c7-a10ebc4973c6&limit=4) |
| מספרי דרכים ארציות (Ministry of Transport) | — | road numbers | CSV 305 KB; SHP | irregular (2026-11-25) | CC-BY | [dataset](https://data.gov.il/dataset/roadnumbers) |

- **The "Other (Open)" license.**
  - data.gov.il's license list defines `other-open` = "אחר (פתוח)" with no license URL. It also offers cc-by, cc-by-sa, cc-zero, odc-odbl and others. — [license_list API](https://data.gov.il/api/3/action/license_list)
  - A gov.il publication guideline says data.gov.il datasets are published under an open license that permits re-use, including derivative works, without royalties, and points to data.gov.il/terms. This is per a search summary; I did not read the terms page itself. — [gov.il data publication standards](https://www.gov.il/BlobFolder/policy/data_publication_standards_and_guidelines/he/Data%20publication%20%E2%80%93%20standards%20and%20guidlines.pdf)
  - An OpenStreetMap forum post quotes data.gov.il terms as requiring services to state "the names of the site and the datasets that have been used and the date they were updated". This is secondhand. — [OSM community thread](https://community.openstreetmap.org/t/new-gov-data-source/61963)

#### Hebrew NER models
- **dictabert-ner.** CC BY 4.0. Its labels are ANG, DUC, EVE, FAC, GPE, INFORMAL, LOC, MISC, ORG, PER, TIMEX, TTL, WOA. The fp32 model is 735 MB. — [config.json](https://huggingface.co/dicta-il/dictabert-ner/raw/main/config.json); [tree](https://huggingface.co/api/models/dicta-il/dictabert-ner/tree/main)
- **ONNX export** (`onnx-community/dictabert-ner-ONNX`, CC BY 4.0, 2025-01-06):

  | Variant | Size |
  |---|---|
  | int8 / uint8 / quantized | 185.0 MB |
  | q4f16 | 245.8 MB |
  | fp16 | 367.9 MB |
  | fp32 | 735.4 MB |

  — [ONNX file tree](https://huggingface.co/api/models/onnx-community/dictabert-ner-ONNX/tree/main/onnx)
- **Other Hebrew NER.** dictabert-large-ner (CC BY 4.0) exists. dictabert-tiny-joint also emits `ner_entities` (45.2M params), and IAHLT publishes an NER baseline on DictaBERT (`iahlt/ner-baseline-dictabert-he`, CC BY 4.0). — [dicta-il listing](https://huggingface.co/api/models?author=dicta-il&limit=200&full=true); [tiny-joint card](https://huggingface.co/dicta-il/dictabert-tiny-joint); [iahlt baseline](https://huggingface.co/iahlt/ner-baseline-dictabert-he)

#### Transliterated brand and app names
- **Wikidata (CC0)** has Hebrew-script labels or aliases for WhatsApp, YouTube, Telegram and Spotify, and only an alias for Waze; details in Q3. — [Wikidata:Licensing](https://www.wikidata.org/wiki/Wikidata:Licensing); entities as in Q3.

#### The app today
- `Places.cities()` returns the city list from `Zmanim.cityNames()`. `People.score` accepts full or partial word matches and an edit distance ≤ 1 on words of 3 or more letters, plus a user nickname map. — `/home/user/ozer-ishi-android/ozer13/app/src/main/java/il/ozer/assistant/core/Places.java`; `/home/user/ozer-ishi-android/ozer13/app/src/main/java/il/ozer/assistant/core/People.java`

### Inferences
- **What to ship in the APK** (precompute in CI from data.gov.il, with an attribution line naming site, dataset and update date):
  - all 1,327 localities with English names, under 40 KB folded;
  - the 468 junction names (CC-BY), for navigation commands like "סע לצומת…";
  - the multilingual localities file, which maps ASR outputs in English or Russian to the same place.
- **Streets as an optional download.** About 2 MB raw, or around 0.5 MB compressed (an estimate), or only the user's frequent cities. The synonyms file should be mined in CI for abbreviation rules, not shipped whole.
- **First names.** Use them only as a weak "looks like a first name" feature, e.g. to tell "תתקשר לרון" from "תתקשר לרונית בבית". The list has no frequencies and contains noise.
- **NER vs. gazetteers.** On-device NER (185 MB int8, BERT-base) mainly tells *that* a span is a person or place. Commands need *which* contact or place, and device lists answer that directly. Use DictaBERT-NER offline to harvest named entities from MASSIVE he-IL and logs, and to build test sets.
- **App names.** Build a build-time table of English app name → Hebrew spellings (Wikidata labels and aliases plus hand additions such as "וייז" and "מוביט"). At run time, add the app's own localized label. Pair this with the phonetic matcher in Q8.

### Gaps
- I didn't retrieve the authoritative text of data.gov.il/terms, so the attribution and commercial wording is secondhand. The streets datasets have an empty license field.
- I didn't check the CBS localities file with populations, which would help rank ambiguous names, or CBS first-name frequency tables.
- GeoNames and OpenStreetMap (ODbL, share-alike for databases) weren't checked in this pass.
- No on-phone latency for DictaBERT-NER int8.

---

## Q5. Hebrew text normalization for TTS (written → spoken) and inverse normalization for ASR output

### Takeaway
Android already contains Hebrew number spell-out with gender, construct and ordinal forms: CLDR's Hebrew RBNF rules, exposed through ICU4J's `android.icu` package on API 24+ (the app's minimum is API 26). Java can therefore read numbers aloud with correct agreement with no download and no new dependency. NeMo-text-processing has Hebrew **ITN only**, no TN. The new MIT-tagged BlueV3 TTS bundle includes a Hebrew text normalizer (numbers, dates, currency, acronyms, URLs) worth studying. For ITN of ASR output, keep `HebNum`/`DateTalk`: CLDR's Hebrew RBNF has no lenient-parse rules, so ICU parsing is not a reliable alternative.

### Cited Findings
- **CLDR Hebrew RBNF rule sets** (`common/rbnf/he.xml`):
  - `%spellout-numbering-year`, `%spellout-numbering`;
  - `%spellout-cardinal-masculine`, `%spellout-cardinal-feminine` and their `-standalone` variants;
  - `%spellout-construct-masculine`, `%spellout-construct-feminine`;
  - `%spellout-ordinal-masculine`, `%spellout-ordinal-feminine`;
  - `%digits-ordinal`.

  Examples:
  - 2 is "שני" masculine and "שתי" feminine.
  - 3 is "שלושה" in masculine cardinal, "שלוש" in feminine, and "שלושת" in masculine construct.
  - 20 is "עשרים" followed by an and-masculine or and-feminine tail.
  - Construct forms such as שלושת, ארבעת and שמונת go before counted nouns.

  The file has **no** lenient-parse rule set. Header: "Copyright © 1991-2026 Unicode, Inc.", terms at unicode.org/copyright.html. — [CLDR he.xml](https://github.com/unicode-org/cldr/blob/main/common/rbnf/he.xml)
- **ICU4J on Android.** "For Android 7.0 (API level 24) and higher, the Android platform exposes a subset of the ICU4J APIs for app developers to use under the android.icu package." — [Android internationalization guide](https://developer.android.com/guide/topics/resources/internationalization)
- **NeMo has no Hebrew TN.** `text_normalization` covers ar, de, en, es, fr, hi, hu, hy, it, ja, ko, pt, ru, rw, sv, vi, zh. Hebrew exists only under inverse normalization (already noted on 9 Dec). — [NeMo TN directory](https://github.com/NVIDIA/NeMo-text-processing/tree/main/nemo_text_processing/text_normalization)
- **BlueV3's Hebrew front end.** Hebrew uses "RenikudPlus 0.5.0 … after the Hebrew text normaliser (numbers, dates, currency, acronyms, URLs)". The bundle's card is tagged MIT. — [LifeAi-dev/BlueV3-onnx card](https://huggingface.co/LifeAi-dev/BlueV3-onnx)
- **What the app already has.** `Txt.minutesText`, `secondsText`, `inMinutes`, `hm`, `speakable` (digit-by-digit phone numbers), `HebNum` (spoken numbers) and `DateTalk` (spoken dates). — `/home/user/ozer-ishi-android/ozer13/app/src/main/java/il/ozer/assistant/core/Txt.java`

### Inferences
- **On-device TN with ICU.** Construct `RuleBasedNumberFormat(ULocale("he"), RuleBasedNumberFormat.SPELLOUT)` and format with a named rule set, choosing the rule set by the counted noun's gender:
  - feminine for דקה, שעה and שנייה ("שתי דקות", "שלוש וחצי");
  - masculine for יום and אחוז ("שלושה ימים");
  - construct before a noun ("שלושת הימים");
  - ordinal for floors and list items ("הקומה השלישית").

  `%spellout-numbering-year` covers years. A unit-to-gender table of about 50 units, plus these rule sets, replaces most hand-written number-word code. Test this against `Txt`'s existing output in `BrainTest`.
- **Older Android versions.** Android 8 bundles an older ICU/CLDR than the current file, so the Hebrew rules (construct forms especially) must be checked on API 26 devices. Fall back to the app's own tables where they differ.
- **Pre-expand numbers before system TTS.** System TTS engines probably read bare digits in a default (masculine) form. Sending the spelled-out words gives correct agreement ("שתי דקות", not "שניים דקות"). Engine behaviour wasn't measured (see Q7).
- **ITN stays in Java.** Extend `HebNum`/`DateTalk` instead of compiling NeMo's Hebrew ITN to an FST. ICU parse without lenient rules is brittle, and the zipformer already mixes digits and words.

### Gaps
- I couldn't fetch the Android reference page for `android.icu.text.RuleBasedNumberFormat` (404 to the fetcher). The class's presence in the android.icu subset and the CLDR version per Android release should be confirmed with a `javac` check against android.jar and an on-device test.
- I didn't inspect the location and license of BlueTTS's Hebrew normalizer source code.
- No measurement of how Android Hebrew system voices read digits, times and dates.

---

## Q6. Diacritization (nikud) for TTS of names and short replies

### Takeaway
Three things are new or sharper since 9 Dec:
- **renikud**, a CC BY 4.0 Hebrew **G2P** (text→IPA), ships as a single 20.6 MB ONNX file and reports 85.1% word accuracy on a public Hebrew G2P benchmark. That is about 15 times smaller than Phonikud's 308 MB, which the earlier research saw as the unavoidable front-end cost.
- Dicta's char-menaked model now has an ONNX export from onnx-community (fp32, 1.22 GB, 4 Dec 2026) and a third-party int8 version (318 MB).
- Nakdimon, a 2-layer character LSTM, is MIT-licensed.

Which one fits depends on the consumer:
- **Android system TTS** consumes *text*, so it can only benefit from nikud (Dicta/Phonikud/Nakdimon).
- **ONNX voices** (Piper-style, Blue) consume *phonemes*, which renikud produces cheaply.

For short replies the engine's own reading usually suffices. The real need is names, and a cached per-contact result plus a small exceptions lexicon is the efficient path.

### Cited Findings
| Model | Type | Size | License | Date | Source |
|---|---|---|---|---|---|
| dicta-il/dictabert-large-char-menaked | nikud (BERT-large, char) | 1,222 MB safetensors | CC BY 4.0 | updated 2026-09-15 | [HF tree](https://huggingface.co/api/models/dicta-il/dictabert-large-char-menaked/tree/main); [listing](https://huggingface.co/api/models?author=dicta-il&limit=200&full=true) |
| onnx-community/dictabert-large-char-menaked-ONNX | same, ONNX fp32 only | 1,222.4 MB | CC BY 4.0 | 2026-12-04 | [HF tree](https://huggingface.co/api/models/onnx-community/dictabert-large-char-menaked-ONNX/tree/main/onnx) |
| avraham123/tale-me-dictabert-menaked-browser | same, int8 ONNX (browser use) | 318.0 MB | CC BY 4.0 | 2026-08-31 | [HF tree](https://huggingface.co/api/models/avraham123/tale-me-dictabert-menaked-browser/tree/main) |
| Phonikud/phonikud-onnx | nikud + stress + vocal shva | int8 307.8 MB | HF tag MIT (README CC BY 4.0, per 9 Dec notes) | 2025-08-24 | [HF tree](https://huggingface.co/api/models/Phonikud/phonikud-onnx/tree/main) |
| **renikud/renikud** | Hebrew **G2P** (IPA), audio-supervised | **model.onnx 20.6 MB** (safetensors 1,226 MB) | **CC BY 4.0** | 2026-09-23 | [HF card](https://huggingface.co/renikud/renikud); [tree](https://huggingface.co/api/models/renikud/renikud/tree/main) |
| ReNikud paper | audio-supervised G2P; nikud head swapped in | — | — | arXiv 2606.20179 | [arXiv](https://arxiv.org/pdf/2606.20179) |
| Nakdimon | 2-layer character LSTM nikud ("without a dictionary") | not found; ONNX runner `nakdimon-ort` needs a separate `nakdimon.onnx` | **MIT** (PyPI `nakdimon` 2.0.0); `nakdimon-ort` license not stated | — | [PyPI nakdimon](https://pypi.org/project/nakdimon/); [nakdimon-ort](https://pypi.org/project/nakdimon-ort/); [arXiv 2105.05209](https://arxiv.org/abs/2105.05209) |
| UNIKUD (malper/unikud) | nikud | pytorch_model.bin 528.6 MB | no license tag on HF | 2022-04-25 | [HF](https://huggingface.co/malper/unikud) |
| D-Nikud | Bi-LSTM + TavBERT | — | — | arXiv 2402.00075 (2024) | [arXiv](https://arxiv.org/abs/2402.00075) |
| DIVRIT (Elboher and Pinter, LoResLM 2026) | VLM ranks candidate vocalizations; 92.68% word accuracy when the correct one is among the candidates | heavy | — | Mar 2026 | [ACL Anthology](https://aclanthology.org/2026.loreslm-1.44); [arXiv 2510.26521](https://arxiv.org/abs/2510.26521) |

- **renikud card details.** "85.1% word accuracy on heb-g2p-benchmark", "Single `.onnx` file, no extra dependencies". The card doesn't explain why the ONNX file is so much smaller than the safetensors. — [renikud card](https://huggingface.co/renikud/renikud)
- **Diacritized data downstream.** BlueV3 uses RenikudPlus 0.5.0 for Hebrew and states that "pointed input is stripped of its points first". — [BlueV3-onnx card](https://huggingface.co/LifeAi-dev/BlueV3-onnx)

### Inferences
- **With system TTS (default).** Nikud only helps if the engine honours it, which is unverified (Q7). If it does, diacritize **names only**:
  - on first use per contact or place, with Dicta int8 (318 MB, optional download) or Nakdimon (MIT, much smaller but less accurate);
  - cache the result in the contact's metadata;
  - let the user correct it by saying or typing it once.

  Short fixed replies can be pre-vocalized at build time in CI.
- **With an ONNX voice** (Q7: BlueV3, LightBlue, Phonikud/Piper). Use renikud (20.6 MB, CC BY 4.0) as the front end instead of the 308 MB Phonikud diacritizer; check its accuracy on names first.
- **Memory.** Any 300+ MB diacritizer should be loaded on demand and released, not kept resident next to the ASR model (as noted on 9 Dec). renikud is small enough to stay resident.

### Gaps
- No phone CPU latency for any diacritizer. No comparison of renikud vs Phonikud vs Dicta on *names* specifically.
- I didn't find Nakdimon's ONNX file size. UNIKUD's license isn't stated.
- Whether Android Hebrew system voices honour nikud in input text is unknown.

---

## Q7. Hebrew speech since 9 Dec 2026: models and datasets, command speech data, contextual biasing in pure Java, Silero VAD from Java, new Hebrew TTS and system TTS

### Takeaway
- **ASR: nothing new.** No new ivrit.ai models since 9 Dec (newest model update 18 Nov; zipformer 14 Oct). sherpa-onnx has shipped only a JS-VAD build fix since v2.0.4.
- **Correction to the 9 Dec notes.** The v2.0.4 hotword change concerns **byte-level BPE (bbpe)** models, not regular BPE, so it says nothing about the Hebrew zipformer's 1,493-piece vocabulary.
- **TTS: real news.** MIT-tagged community Hebrew TTS models exist: BlueV3 (multilingual zero-shot, 44.1 kHz, ONNX about 391 MB; it appears in ivrit.ai's Hebrew TTS arena) and LightBlue (ONNX about 290 MB per backbone variant; claims 35× real time on a CPU). This contradicts the earlier "every open Hebrew voice is non-commercial", with caveats: BlueV3's codec decoder is an OpenRAIL-M derivative, LightBlue's training set is private, and neither has phone measurements.
- **Hotword biasing can be ported to pure Java from icefall's Apache-2.0 reference** (modified beam search, beam 4, plus an Aho-Corasick context graph). Published gains: up to 32% relative entity-recognition improvement and 12% relative WER, when combined with an n-gram LM, on English data. No Hebrew results exist.
- **Silero VAD's official Java example** already runs on ONNX Runtime Java.
- **No Hebrew command or keyword speech dataset was found.**

### Cited Findings

#### ASR and datasets since 9 Dec
- **ivrit.ai models.** Newest updates: spkrec-ecapa-voxceleb-ggml (2026-11-18), yi-whisper-large-v3-turbo-ct2 (2026-10-26), zipformer2-66m-streaming-he (2026-10-14). None after 9 Dec. — [HF API, ivrit-ai models by lastModified](https://huggingface.co/api/models?author=ivrit-ai&limit=200&full=true&sort=lastModified&direction=-1)
- **ivrit.ai datasets.**
  - tts-arena-preferences (updated 2026-12-14);
  - turbo-benchmark (2026-11-18);
  - eval-forced-alignment (2026-10-31);
  - VoxKnesset (2026-10-26);
  - hebrew-handwriting-ocr-benchmark (2026-09-04);
  - knesset-committees (2026-05-23);
  - audio-v2 (2026-02-02);
  - crowd-recital (read speech; 2025-11-19).

  Most are tagged `license:other`. — [HF API, ivrit-ai datasets](https://huggingface.co/api/datasets?author=ivrit-ai&limit=100&sort=lastModified&direction=-1)
- **sherpa-onnx releases.** "js-vad" (12 Dec; replaces the BSD `setlinebuf` with the standard `setvbuf`), then v2.0.4 (09 Dec), v2.0.3 (22 Nov), v2.0.2 (19 Nov). v2.0.4's hotword item reads exactly "Split bbpe hotwords only around CJK characters" (#4281). — [sherpa-onnx releases](https://github.com/k2-fsa/sherpa-onnx/releases)
- **Command and keyword speech data.**
  - MLCommons' Multilingual Spoken Words Corpus (CC BY 4.0, 50 languages, 340,000+ keywords) lists no Hebrew configuration on its card.
  - Common Voice has Hebrew releases (Scripted Speech 23.0 and 25.0 on Mozilla Data Collective), but hours weren't stated in what I could read.

  — [MSWC card](https://huggingface.co/datasets/MLCommons/ml_spoken_words); [MSWC paper](https://datasets-benchmarks-proceedings.neurips.cc/paper/2021/hash/fe131d7f5a6b38b23cc967316c13dae2-Abstract-round2.html); [Common Voice Hebrew 23.0](https://datacollective.mozillafoundation.org/datasets/cmflnuzw55jl1n4t0o328g2pb)

#### Contextual biasing (hotwords) in pure Java: the icefall algorithm
- **The context graph** (`icefall/context_graph.py`, Apache-2.0, Xiaomi Corp. 2023, author Wei Kang):
  - **Trie construction.** A trie over hotword token IDs. Each node has `token`, `token_score` (per-token bonus: the default `context_score`, or the phrase's own score), `node_score` (cumulative bonus from the root), `output_score`, `is_end`, `phrase`, `fail` and `output`. Shared prefixes keep the maximum token score.
  - **Aho-Corasick links.** `_fill_fail_output()` builds the failure links by BFS and fills `output` (the nearest end state on the fail chain).
  - **Stepping.** `forward_one_step(state, token, strict_mode)` returns `(score, next_state, matched_state)`. On a direct edge the score is the child's `token_score`. On a failed partial match it follows fail links and returns `node.node_score - state.node_score`, which **cancels the bonus already given** to the abandoned prefix.
  - **Finalizing.** `finalize(state)` returns `-state.node_score`, which cancels an unfinished match at the end of the utterance.

  — [context_graph.py](https://github.com/k2-fsa/icefall/blob/master/icefall/context_graph.py)
- **Modified beam search** (icefall `beam_search.py`):
  - **Parameters.** Defaults are `beam=4`, `temperature=1.0`, `blank_penalty=0.0` and an optional `context_graph`. At most one symbol is emitted per frame.
  - **Scoring.** Each frame runs the decoder on the last `context_size` tokens of every hypothesis and the joiner on the result, applies `logits[:,0] -= blank_penalty` and `log_softmax(logits/temperature)`, and adds each hypothesis's log-prob.
  - **Selection.** Top-`beam` candidates are taken across all hypotheses × vocabulary. A blank (or unk) keeps `ys`. A real token appends to `ys`, and the context-graph score is added via `forward_one_step(..., strict_mode=False)`.
  - **Merging.** Hypotheses with identical `ys` merge with `logaddexp`.
  - **End.** `finalize()` runs on each hypothesis's context state, and the best result is chosen by length-normalized log-prob.

  — [beam_search.py](https://github.com/k2-fsa/icefall/blob/master/egs/librispeech/ASR/pruned_transducer_stateless2/beam_search.py)
- **Reported gains.** Idiap and Uniphore merge a keyword bias list with a word-level n-gram LM into one Aho-Corasick context graph, building on the k2/icefall code. They report entity recognition improved by up to 32% relative and WER reduced by up to 12% relative, at almost no extra computation. Those are English-domain test sets, and the numbers come from the abstract as summarized; the per-table numbers weren't read. — [arXiv 2409.13514](https://arxiv.org/abs/2409.13514)

#### Silero VAD from Java
- **Official Java example.**
  - The silero-vad repo has `examples/java-example` and `java-wav-file-example`. The Java example depends on `onnxruntime` 1.23.1.
  - Its model class keeps state as `float[2][batch][128]`.
  - It feeds 512-sample windows at 16 kHz (256 at 8 kHz), prefixed with a 64-sample context (32 at 8 kHz).
  - There is no Android example.

  — [examples directory](https://github.com/snakers4/silero-vad/tree/master/examples); [java-example](https://github.com/snakers4/silero-vad/tree/master/examples/java-example)

#### New Hebrew TTS options and licenses
| Model | What | Size (ONNX) | License | Caveats | Source |
|---|---|---|---|---|---|
| **BlueV3** (`notmax123/BlueV3`, weights 2026-07-11, updated 2026-11-23; ONNX bundle `LifeAi-dev/BlueV3-onnx` 2026-12-02) | Multilingual zero-shot TTS, 44.1 kHz; flow-matching text-to-latent + duration predictor + audio decoder; 8 Euler steps, CFG 4; 7 languages incl. Hebrew and Yiddish; 15 bundled voices (LibriTTS-R speakers, CC BY 4.0) | flow 259.8 + decoder 101.4 + text encoder 28.0 + duration 1.5 MB ≈ **391 MB** | **MIT**; "The codec's decoder is an OpenRAIL-M derivative" | Hebrew training data not stated on the card; German/Italian lexicons CC BY-SA; reported Hebrew phone error rate 1.53% and UTMOS 3.54 (self-reported) | [BlueV3 card](https://huggingface.co/notmax123/BlueV3); [ONNX bundle](https://huggingface.co/LifeAi-dev/BlueV3-onnx) |
| blue-onnx-v2 (`notmax123/blue-onnx-v2`, 2026-04-22) | Slim ONNX bundle (opset 17) for Blue / Light Blue; Hebrew G2P via a separate renikud model | ≈ 390 MB (vector estimator 142.1, codec encoder 102.2, vocoder 101.4, text encoder 27.4, style encoder 14.8 MB) | MIT | — | [card](https://huggingface.co/notmax123/blue-onnx-v2) |
| **LightBlue** (`niobures/LightBlue`, 2026-03-01) | Hebrew-first TTS (+ English); voices Yonatan, Rotem; claims "35x real-time on standard CPUs", 20× on Apple M1 | ≈ 290 MB for one backbone variant (backbone 132.6, vocoder 101.6, text encoder 27.7, reference encoder 24.4, length predictors 2.1 + 1.4 MB); the repo also holds a second 132.6 MB backbone (`backbone_keys.onnx`), ≈ 423 MB in all | MIT tag | Training dataset `notmax123/RanLevi40h` is not publicly readable (the API returns an auth error), so its provenance is unclear | [LightBlue card](https://huggingface.co/niobures/LightBlue) |
| israwave (`thewh1teagle/israwave`) | Fast Hebrew TTS ("under 0.1 seconds on a CPU") | — | HF tag MIT, but the card's License section says "Non commercial (cc-nc)" | Self-contradictory, so treat as NC | [card](https://huggingface.co/thewh1teagle/israwave) |

- **ivrit.ai's Hebrew TTS arena (measured here).** I aggregated the published preference votes from 22 batch files (12 Nov – 14 Dec 2026): 72 votes. The models were:

  | Model | Appearances | Wins |
  |---|---|---|
  | OpenAI GPT-4o Mini TTS | 20 | 5 |
  | **Blue V3** | 19 | 8 |
  | Inworld TTS-2 | 18 | 10 |
  | Deepdub dd-etts-3.3 | 16 | 7 |
  | Deepdub dd-etts-4.0 | 14 | 11 |
  | OpenAI TTS-1 HD | 10 | 3 |
  | ElevenLabs v3 | 10 | 5 |
  | OpenAI TTS-1 | 9 | 5 |
  | Soniox v1 | 8 | 6 |
  | Gemini 3.1 Flash TTS | 8 | 6 |
  | Inworld TTS v1.5 MAX | 8 | 3 |
  | Blue V2 | 4 | 3 |

  The sample prompt was "כמה זמן לוקח להגיע משם לפה באוטובוס?". The sample is far too small for rankings. Blue is the only open model in the arena. — [tts-arena-preferences votes](https://huggingface.co/datasets/ivrit-ai/tts-arena-preferences/tree/main/votes)
- **Google.** Google Cloud TTS added he-IL Chirp 3 HD voices (cloud only). On-device Hebrew in "Speech Services by Google" on Android remains unconfirmed. — [Cloud TTS release notes](https://docs.cloud.google.com/text-to-speech/docs/release-notes)

### Inferences
- **Hotwords in pure Java** (fits the app's no-NDK constraint; the 9 Dec recommendation stands, now with the exact algorithm):
  1. **Decoder.** Replace greedy decoding with modified beam search (beam 4, one symbol per frame). Batch the joiner over the beam. Cache decoder outputs keyed by the last `context_size` tokens; icefall's stateless decoder makes this cheap.
  2. **Context graph.** Build it per request from the expected slot list (contacts in a call flow, app labels in an open flow). Add `forward_one_step` scores only on non-blank tokens, in non-strict mode as icefall does. Merge equal `ys` with log-add, and call `finalize` at the endpoint.
  3. **Tokenizing hotwords.** Hotword text must be split into the model's SentencePiece pieces in Java. Use a Viterbi over the piece scores (if `bpe.model` is unigram, as icefall recipes usually are; verify) or a greedy longest match over `tokens.txt`.
  4. **Cost.** About 4 joiner rows per frame plus a few decoder calls per emitted token, small next to the 70 MB encoder.
  5. **Tuning.** Tune the per-token bonus (sherpa's default is 1.5) on recorded names to limit false insertions.
- **Silero.** The official Java example's tensor layout (state [2,B,128], 512+64 samples) ports directly to the app's ONNX Runtime 1.22. Check that the v6 ONNX opset loads on 1.22, since the example pins 1.23.1.
- **TTS policy update.** System TTS stays the default. The optional download can now be an **MIT-tagged** voice (BlueV3 about 391 MB, or LightBlue about 290 MB) instead of only non-commercial ones, within the 1 GB budget even with the 318 MB diacritizer. Before shipping or recommending either:
  - **Measure phone RTF.** Flow matching with 8 steps may be slow on mid-range CPUs; LightBlue's "35× real time" is a desktop-CPU claim.
  - **Check the OpenRAIL-M use restrictions** on Blue's decoder.
  - **Ask the authors about training-data provenance**, especially LightBlue's private dataset.
- **Command speech data.** None exists, so build it: synthesize the stage-0 test sentences and contact names with an MIT voice (BlueV3, 15 voices) and run them through the zipformer to estimate command WER and name confusions. Then add a small set of real recordings from the owner.

### Gaps
- No RTF or RAM for BlueV3 or LightBlue on Android. Hebrew training-data sources for both are undisclosed.
- No Hebrew hotword-biasing evaluation. The SentencePiece model type of the zipformer's `bpe.model` wasn't checked.
- Quality of Android system Hebrew voices (Samsung, Google, Vocalizer) still unmeasured. Google's on-device Hebrew voice is still unconfirmed.
- Common Voice Hebrew hours and license, and FLEURS Hebrew, weren't checked.

---

## Q8. Hebrew ASR error patterns that matter for commands, and phonetic matching for Hebrew names

### Takeaway
In standard Modern Hebrew these letter pairs sound identical:
- ט/ת (/t/);
- כּ/ק (/k/);
- ח/כ (/χ/);
- ב/ו (/v/);
- ס/שׂ (/s/);
- א/ע (glottal stop or silent).

Glottals are often elided, and final ה is "hardly ever pronounced". So most ASR "misspellings" of names are homophone spelling choices made by the model's language prior, not acoustic errors, and matching should happen in a phonetic key space. Apache Commons Codec (Apache-2.0, pure Java) implements Beider-Morse Phonetic Matching with **Hebrew-script rules** (generic and Ashkenazi). It can also bridge Hebrew-script ASR output and Latin-script contact names. A custom Hebrew homophone fold with a weighted edit distance is a cheap complement. Today the app's contact matcher uses only plain edit distance ≤ 1.

### Cited Findings
- **Phoneme mergers** (Wikipedia):
  - "BH/MH /t/ and /tˤ/ merged into SIH /t/" (ט/ת).
  - "/k/ and /q/ merged into SIH /k/" (כּ/ק).
  - [x] "merged with /ħ/ into SIH /χ/" (כ/ח).
  - [β] "merged with /w/ into SIH /v/" (ב/ו).
  - /ʕ/ and /ʔ/ "generally merge into SIH /ʔ/ or became silent" (ע/א).
  - "The glottal consonants tend to be elided", e.g. שאלה [ʃe.e.ˈla].
  - "The final H sound is hardly ever pronounced".
  - "Stress is phonemic in Modern Hebrew."

  — [Modern Hebrew phonology](https://en.wikipedia.org/wiki/Modern_Hebrew_phonology)
- **Beider-Morse in Apache Commons Codec.**
  - The `language/bm` resources include `gen_rules_hebrew.txt`, `gen_approx_hebrew.txt`, `gen_exact_hebrew.txt`, `gen_hebrew_common.txt` and the `ash_*` equivalents. No Sephardic Hebrew files were listed.
  - `gen_lang.txt` maps every Hebrew letter to the language "hebrew" for script detection.
  - The Hebrew rules cover digraphs and geresh letters (e.g. "אי" and "עי" → i; ג׳, ד׳).
  - The files are Apache-2.0.

  — [commons-codec bm resources](https://github.com/apache/commons-codec/tree/master/src/main/resources/org/apache/commons/codec/language/bm); [gen_rules_hebrew.txt](https://github.com/apache/commons-codec/blob/master/src/main/resources/org/apache/commons/codec/language/bm/gen_rules_hebrew.txt)
- **The app today.** `People.score` uses `Txt.editDistance(a, b) <= 1` for words of 3 or more letters. That function returns 2 as soon as the length difference exceeds 1, and every substitution costs 1. — `/home/user/ozer-ishi-android/ozer13/app/src/main/java/il/ozer/assistant/core/People.java`; `/home/user/ozer-ishi-android/ozer13/app/src/main/java/il/ozer/assistant/core/Txt.java`
- **Model card.** The zipformer card's own warnings (English spelled letter by letter; numbers sometimes words, sometimes digits) were covered on 9 Dec. — [zipformer card](https://huggingface.co/ivrit-ai/zipformer2-66m-streaming-he)

### Inferences
- **A Hebrew homophone fold for names and slot values (on-device).**
  - Letter mappings: ט→ת, ק→כ (except in final position, where כ→ך is already folded), ח→כ, ע→א, ב→ו, שׂ→ס.
  - Drop א, ע and ה inside the word and ה at the end.
  - Then apply the Q3 skeleton (remove non-initial ו/י).

  Use it to generate candidates. Then rank them with a **weighted edit distance**: substituting within a homophone pair costs about 0.2, inserting or deleting ו/י/א/ה/ע about 0.3, anything else 1. The weights are guesses to tune on data.
- **Cross-script names** (contacts saved in English, or English app names). Run BMPM on both the Latin contact name and the Hebrew ASR output and match on overlapping phonetic codes ("Cohen" ↔ "כהן"). Check that commons-codec works on Android 8+ (no class clash) and measure its speed. BMPM targets surnames, so validate it on Israeli first names too.
- **Measure the confusions, then use n-best.** Build a confusion table empirically, as in plan stage 0: synthesize all contact-like names (first-names list from Q4) with an MIT voice, decode them with the zipformer, and count letter substitutions. Feed the table back as substitution costs. With beam search (Q7), score the top-4 hypotheses against device lists, not just the best one.

### Gaps
- No published letter-level confusion statistics for the ivrit.ai zipformer (or any Hebrew ASR) on names.
- I found no Hebrew-script Soundex-like scheme other than BMPM. BMPM's accuracy on Israeli first names and spoken-form spellings is unevaluated.
- I didn't check whether commons-codec conflicts with the old Apache classes on Android, or its jar size.
