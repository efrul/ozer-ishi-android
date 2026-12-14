# Offline capabilities "עוזר" lacks (plan stage 6): transit, translation, OCR, Wikipedia QA, personal Jewish dates, platform wins, network appendix

State as of 14.12.2026. Constraints assumed throughout: Java 17 app, built only in GitHub Actions, no NDK (on-device code = Java, data files, ONNX models on the already-shipped ONNX Runtime, or prebuilt AARs with a Java API); 8 GB phone; optional downloads about 1 GB total; offline by default. "Measured" means I downloaded or queried the primary source on 14.12.2026 and computed the number myself (scripts kept in the session scratchpad; the downloaded data was not committed).

## Key Question 1: Public transport from the Ministry of Transport GTFS feed (next bus of line X at stop Y; A to B; stop-name matching; real-time; existing apps)

### Takeaway
The whole national timetable is one nightly 139 MB zip (788 MB unzipped), but it is extremely redundant: 9.6 million stop_times rows collapse into about 7,000 stop/time patterns, so an offline timetable for all of Israel fits in roughly 3-5 MB if a CI job pre-compiles it. "Next bus at stop" and "A to B" (RAPTOR) are both feasible in pure Java. The hard parts are Hebrew stop and line ambiguity, a weekly refresh (the coming format covers only 10 days), terms of use I could not retrieve from gov.il, and real-time data: SIRI needs an approved application and a whitelisted static IP, so it is network-only through a relay.

### Cited Findings
**Feed, location, cadence, format transition**
- MOT publishes the static feed nightly: "The files are transferred every night to the site: https://gtfs.mot.gov.il/gtfsfiles/". FTP access ended on 01/2/2023. — [MOT "GTFS - Developer Information V4", update date 09/09/2026](https://www.gov.il/BlobFolder/generalpage/gtfs_general_transit_feed_specifications/he/Gtfs_Documentation_v4.pdf)
- A format transition is under way. Two files are generated "at this stage": the new format as `Gtfs_10_days.zip`, and the current format as `israel-public-transportation.zip`. "Once the transition is complete ... the new file will replace the main file and be published as israel-public-transportation.zip. An advance notice will be communicated prior to this change." The 27/04/2026 revision "Clarified the naming and transition plan". — [MOT GTFS doc V4](https://www.gov.il/BlobFolder/generalpage/gtfs_general_transit_feed_specifications/he/Gtfs_Documentation_v4.pdf)
- The new format (revision 01/9/2025) makes these changes. `calendar` is replaced by `calendar_dates`, and `service_id` is mapped to a calendar date. It uses a "28-hour format (04:00–03:59)" operational day. `TripIdToDate` is removed, and `ClusterToLine` is replaced by `RouteNetworksByDate` (OfficeLineId, Direction, LineAlternative, NetworkName). Stops gain `platform_code` and `wheelchair_boarding`. `feed_end_date` is "the current date + interval of 10 days". — [MOT GTFS doc V4](https://www.gov.il/BlobFolder/generalpage/gtfs_general_transit_feed_specifications/he/Gtfs_Documentation_v4.pdf)
- `stop_code` is "the number of the stop that appears on the physical station". The doc lists `tts_stop_name` ("Readable version of the stop_name used for Text-to-speech") but says "Currently this field is always empty". — [MOT GTFS doc V4](https://www.gov.il/BlobFolder/generalpage/gtfs_general_transit_feed_specifications/he/Gtfs_Documentation_v4.pdf)
- Directory listing on 14.12.2026:
  - `israel-public-transportation.zip`: 139,242,474 bytes (Last-Modified 13 Dec 2026 17:30 GMT)
  - `Gtfs_10_days.zip`: 332,580,532 bytes
  - `TripIdToDate.zip`: 5.1 MB
  - `RouteNetworksByDate_10_Days.zip`: 71 KB
  - `Tariff.zip`: 105 KB
  - `ChargingRavKav.zip`: 340 KB
  
  — [gtfs.mot.gov.il/gtfsfiles/](https://gtfs.mot.gov.il/gtfsfiles/)

**Contents of the current-format feed (measured, downloaded 14.12.2026)**
- 10 files, 787,669,437 bytes unzipped:
  - `stop_times.txt`: 510.6 MB, 9,627,893 rows
  - `shapes.txt`: 228.1 MB
  - `fare_rules.txt`: 18.0 MB
  - `trips.txt`: 17.6 MB, 254,988 trips
  - `translations.txt`: 6.2 MB
  - `stops.txt`: 5.0 MB, 35,397 rows (35,158 stops + 239 stations; 34,305 distinct `stop_code`s)
  - `calendar.txt`: 1.15 MB, 29,441 service rows
  - `routes.txt`: 0.97 MB, 7,730 routes
  - `agency.txt`: 36 agencies
  
  There is no `transfers.txt` and no `feed_info.txt`. — [feed zip](https://gtfs.mot.gov.il/gtfsfiles/israel-public-transportation.zip)
- The calendar spans 14.12.2026 to 13.1.2027, i.e. about one month (31 days inclusive) of service in the current format. — [feed zip](https://gtfs.mot.gov.il/gtfsfiles/israel-public-transportation.zip) (measured)
- Route types: bus (3) 6,620; rail (2) 1,075; light rail/tram (0) 13; others (715, 5, 8) 22. — [feed zip](https://gtfs.mot.gov.il/gtfsfiles/israel-public-transportation.zip) (measured)
- **Redundancy:** the 254,988 trips use only 6,840 distinct stop sequences and only 6,996 distinct (stop sequence + time offsets from the first stop) combinations. In this feed, nearly every trip of a pattern has identical running times, so a trip can be stored as just its pattern plus its first departure. 30,839 stops are actually served, the longest trip has 118 stops, and the mean is 33.6 stops per pattern. — [feed zip](https://gtfs.mot.gov.il/gtfsfiles/israel-public-transportation.zip) (measured)
- Sample records:
  - stop: `stop_code 38831, "בי''ס בר לב/בן יהודה"`, `stop_desc "רחוב: בן יהודה 74 עיר: כפר סבא רציף: קומה: "`
  - route: `route_long_name "ת. רכבת יבנה מערב-יבנה<->ת. רכבת יבנה מזרח-יבנה-1#"`, `route_desc "67001-1-#"` (line licence number, direction, alternative)
  - trip headsign: "גילה"
  
  — [feed zip](https://gtfs.mot.gov.il/gtfsfiles/israel-public-transportation.zip) (measured)

**Hebrew stop and line names (measured)**
- 35,397 stops carry 25,591 distinct names. 7,382 names are shared by two or more stops, covering 17,188 stops. The most repeated:
  - "ת.מרכזית תל אביב קומה 6/רציפים": 42
  - "מזכירות": 41
  - "מועצה מקומית": 41
  - "ת. מרכזית ירושלים קומה 3/רציפים": 40
  - "קופת חולים כללית": 27
  - "מרכז מסחרי": 26
  - "בית עלמין": 25
  
  — [feed zip](https://gtfs.mot.gov.il/gtfsfiles/israel-public-transportation.zip)
- Naming conventions:
  - "street/cross-street" with "/" in 24,459 names
  - an apostrophe in 4,696 names, of which 2,654 use a doubled apostrophe `''` as gershayim
  - "צומת" in 2,186 names
  - "ת." for תחנה with and without a following space (978 names contain "ת.")
  - "מסוף" in 551 names
  - `stop_desc` holds "רחוב: … עיר: … רציף: … קומה: …", with 1,205 distinct city values (ירושלים 2,518 stops; חיפה 1,367; תל אביב יפו 1,274; באר שבע 1,008)
  
  — [feed zip](https://gtfs.mot.gov.il/gtfsfiles/israel-public-transportation.zip)
- Lines: there are 910 distinct `route_short_name` values. "1" is used by 119 routes and "2" by 87 (different cities, directions and alternatives). All 1,075 rail routes have an empty short name. There are 2,801 distinct trip headsigns. — [feed zip](https://gtfs.mot.gov.il/gtfsfiles/israel-public-transportation.zip)
- `translations.txt` uses a legacy layout (`trans_id` = the Hebrew string, `lang`, `translation`) with HE 37,061, AR 32,917 and EN 32,902 rows, so Arabic and English stop names exist. The new format will "Align translations file with GTFS partner documentation". — [feed zip](https://gtfs.mot.gov.il/gtfsfiles/israel-public-transportation.zip); [MOT GTFS doc V4](https://www.gov.il/BlobFolder/generalpage/gtfs_general_transit_feed_specifications/he/Gtfs_Documentation_v4.pdf)

**Terms of use**
- The developer document contains no license or terms text (searched the extracted text). The gov.il GTFS page returned HTTP 403 to automated fetching. — [MOT GTFS doc V4](https://www.gov.il/BlobFolder/generalpage/gtfs_general_transit_feed_specifications/he/Gtfs_Documentation_v4.pdf); [gov.il page](https://www.gov.il/he/pages/gtfs_general_transit_feed_specifications)
- Secondary source: an OSM wiki user page states "We are allowed to freely use the data". It links two forum posts and an old MOT "Terms and conditions" page (he.mot.gov.il, `pub-trn-gtfs`). The statement is undated; the page was last edited 8 June 2026. — [OSM wiki](https://wiki.openstreetmap.org/wiki/User:SafwatHalaby/scripts/gtfs)
- MOT datasets on data.gov.il that match "GTFS" are tagged license "Other (Open)". They are two auxiliary datasets, not the GTFS feed itself. — [data.gov.il CKAN API](https://data.gov.il/api/3/action/package_search?q=GTFS&rows=5)

**Real-time (SIRI)**
- The MOT SIRI-SM service is stop-level: query a stop and "get a response with information about the public transportation vehicles that are on their way to this stop". The Open Bus project's polling yields "a GPS location for every bus in Israel approximately every minute". — [Hasadna Open Bus SIRI wiki](https://github.com/hasadna/open-bus/wiki/Bus-Real-Time-(SIRI)-Data-Documentation)
- Access requires applying through the gov.il page `real_time_information_siri`. Review "can take very long time", and "API access requires your IP to be added to the whitelist, which means you have to have a static IP". — [curlbus README](https://raw.githubusercontent.com/elad661/curlbus/master/README.md)
- Hasadna's Open Bus Stride serves SIRI-derived data through a public REST API; its code is MIT. — [STRIDE.md](https://raw.githubusercontent.com/hasadna/open-bus-pipelines/main/STRIDE.md); [LICENSE](https://raw.githubusercontent.com/hasadna/open-bus-stride-api/main/LICENSE)
- Freshness check on 14.12.2026 at 19:16:36 UTC: the latest snapshot ("2026/12/14/19/15") had finished loading at 19:16:37 UTC with 6,903 vehicle locations. — [Stride siri_snapshots](https://open-bus-stride-api.hasadna.org.il/siri_snapshots/list?limit=1&order_by=id%20desc)
- A "latest vehicle location" query returned a record stamped 2038, a data-quality glitch. — [Stride siri_vehicle_locations](https://open-bus-stride-api.hasadna.org.il/siri_vehicle_locations/list?limit=1&order_by=recorded_at_time%20desc)

**Algorithms, engines, existing apps**
- RAPTOR computes "all Pareto-optimal journeys ... for two criteria: arrival time and number of transfers". "Unlike previous algorithms, it is not Dijkstra-based, looks at each route (such as a bus line) in the network" in rounds. — [Microsoft Research, Round-Based Public Transit Routing](https://www.microsoft.com/en-us/research/publication/round-based-public-transit-routing/)
- The Connection Scan Algorithm is a simple array-scan alternative. — [arXiv 1703.05997](https://arxiv.org/abs/1703.05997)
- Java routing engines: Conveyal R5 is MIT ([LICENSE](https://raw.githubusercontent.com/conveyal/r5/master/LICENSE)) and OpenTripPlanner is LGPL-3.0 ([LICENSE](https://raw.githubusercontent.com/opentripplanner/OpenTripPlanner/master/LICENSE)). Both are server-scale.
- MonTransit for Android is Apache-2.0 ([LICENSE](https://raw.githubusercontent.com/mtransitapps/mtransit-for-android/master/LICENSE)). Its store listing advertises schedules "(offline & real-time)" ([APKCombo listing](https://apkcombo.com/montransit/org.mtransit.android/), seen via search summary). Agency data ships as separate Apache-2.0 module apps ([ecosyste.ms](https://awesome.ecosyste.ms/projects/github.com%2Fmtransitapps%2Fmtransit-for-android)). Its README does not describe the GTFS pipeline ([README](https://raw.githubusercontent.com/mtransitapps/mtransit-for-android/master/README.md)).
- OneBusAway Android is Apache-2.0. — [LICENSE](https://raw.githubusercontent.com/OneBusAway/onebusaway-android/main/LICENSE)
- Today the app hands public transport to an installed navigation app (Moovit is chosen automatically for public transport). — [ozer13/README.md](../../../../../ozer13/README.md); [decisions.md](../decisions.md)

### Inferences
- **User value:** these requests become answerable without Moovit, data or ads, including on phones without Moovit:
  - "מתי האוטובוס הבא של קו 5 בתחנה 21545"
  - "אילו קווים עוצרים בתחנה הקרובה"
  - "מתי הרכבת הבאה מבית שמש לירושלים"
  - "איך מגיעים מפתח תקווה לבני ברק"
  - "מתי יוצא האוטובוס האחרון הלילה"
- **Data pipeline (recommended): build in CI, ship a compact file.** A scheduled GitHub Actions job (the project's only builder) downloads the nightly zip. It drops `shapes.txt` (228 MB) and fares, and writes a compact binary with stops, patterns and per-trip first departures. Estimated arithmetic, from the measured counts:

  | Part | Calculation | Size |
  |---|---|---|
  | Trips | 254,988 × about 6 bytes (pattern id 2 + start 2 + service 2) | about 1.5 MB |
  | Pattern stops | 230,038 × 2 bytes | 0.46 MB |
  | Time offsets | 232,695 × 2 bytes | 0.47 MB |
  | Stop names (UTF-8) | measured | 1.05 MB |
  | Stop coordinates and codes | 35k stops | about 0.4 MB |
  | Calendar | | about 0.15 MB |
  | Routes and headsigns | | about 0.5 MB |
  | **Total** | | **about 4.5 MB raw, about 2-3 MB with the zstd the app already ships** |

  Weekly (or nightly) refresh is a few MB over Wi-Fi. Publishing such a data file needs a channel, e.g. a release asset or a data branch. Release publishing requires the owner's explicit approval, per CLAUDE.md.
- **Alternative without a server:** the phone downloads the 139 MB zip and stream-parses `stop_times` itself. This means minutes of CPU and 139 MB per refresh. It is feasible on 8 GB, but wasteful.
- **Refresh is mandatory.** The current file covers about a month and the announced main format will cover 10 days. The feature therefore needs a periodic download, even though every query runs offline. Answers must say "לפי לוח הזמנים", and the app must warn when past `feed_end_date`. The parser has to support both the current layout (`calendar.txt`) and the new one (`calendar_dates`, 28-hour day) before MOT switches the main file.
- **"Next departures" algorithm:**
  1. Resolve the stop. A spoken 5-digit `stop_code` is an exact match. Otherwise match name + city from `stop_desc`, or GPS nearest stops (the app already has location).
  2. Resolve the line only among routes that serve that stop. This removes most of the 119-way ambiguity of "קו 1".
  3. Departures = trip start + the stop's offset in the pattern, filtered by services active today. Then speak the headsign ("לכיוון גילה").
  
  This is microseconds to milliseconds of work in memory.
- **"A to B":** RAPTOR over about 7k patterns and 35k stops in compact int arrays, a few MB of RAM.
  - Walking transfers must be generated (there is no `transfers.txt`), e.g. stops within 300-400 m by straight-line distance, precomputed in CI.
  - Origins and destinations can be a city (from `stop_desc`), a stop name, or "my location". Street addresses would need a geocoder, which is out of scope.
  - Writing RAPTOR in Java is a few hundred lines. R5 (MIT) can be consulted or borrowed with attribution. OTP (LGPL) is for learning only.
- **Hebrew matching rules:**
  - Unify `''`, `"` and `״` (gershayim).
  - Expand "ת." / "ת.מרכזית" to "תחנה" / "תחנה מרכזית".
  - Split "/" into street and cross street; "תחנת הרצל פינת בילו" should match "הרצל/צומת בילו".
  - Match the city word against the parsed `עיר:` field.
  - Reuse the app's existing prefix stripping (ב/ל/מ/ה).
  - Use `translations.txt` for English or Arabic names.
  - `tts_stop_name` is empty, so TTS reads the raw name. Expand abbreviations before speaking.
  - Rail lines have no short name, so trains are addressed by station names.
- **Real-time is network-only:** delays, actual arrival, bus location and cancellations need SIRI. Phones cannot call MOT SIRI directly (application + whitelisted static IP), so only a relay such as Stride (near-real-time, volunteer-run, terms unknown) could serve it. This belongs in the network appendix.
- **Resource cost:** about 3-5 MB storage, under 20 MB RAM while answering, negligible CPU.
- **Risks:**
  - The terms of use are unverified.
  - The format switch can break the parser.
  - Schedule-only answers can mislead during disruptions.
  - Stop-name ambiguity means confirmation prompts are needed ("התכוונת לתחנה ברחוב X בבני ברק?").
- **Optional extras:** fares (`fare_rules` by zone) for "כמה עולה הנסיעה", and Rav-Kav charging points (`ChargingRavKav.zip`).

### Gaps
- MOT's official terms of use for the GTFS could not be retrieved (gov.il returned 403). Verify manually before shipping, and add attribution regardless.
- The new-format `Gtfs_10_days.zip` (332 MB) was not analyzed. If `service_id` is per date, the trip count and the compact size may differ.
- No official GTFS-Realtime feed was found. The Stride API's rate limits and terms of use were not found.
- MonTransit's internal offline GTFS handling was not verified from code. No Israeli open-source offline GTFS Android app was found.
- RAPTOR query latency on a phone for this network was not measured; it is expected to be small but should be benchmarked.

## Key Question 2: Offline translation Hebrew<->English (and Arabic/Russian): models, quality, license, ONNX Runtime from Java, phone speed

### Takeaway
The best fit for "Java + ONNX Runtime, permissive license" is OPUS-MT (Marian) exported to ONNX. Hebrew→English uses the 2022 transformer-big model (CC-BY-4.0; FLORES-101 BLEU 44.1, chrF 0.681). English→Hebrew uses the older Apache-2.0 model (Tatoeba BLEU 40.1, chrF 0.609). The two together are roughly 200 MB after int8 quantization. Firefox's Hebrew models are far smaller (about 22 MB per direction) but need the Bergamot/Marian native or WASM engine, which has no Java path. ML Kit is the easiest (Java API, Hebrew supported) but closed-source, downloads from Google, and pivots non-English pairs through English. NLLB is non-commercial, and ≤1 GB LLMs are poor at Hebrew translation.

### Cited Findings
- **OPUS-MT he→en:** `Helsinki-NLP/opus-mt-tc-big-he-en`, license CC-BY-4.0, transformer-big (opusTCv20210807+bt, 2022-03-13). It scores flores101-devtest chrF 0.68116 / BLEU 44.1, and tatoeba-test chrF 0.68565 / BLEU 53.8. — [model card](https://huggingface.co/Helsinki-NLP/opus-mt-tc-big-he-en). The weights are 476 MB (fp32 safetensors). — [HF API](https://huggingface.co/api/models/Helsinki-NLP/opus-mt-tc-big-he-en?blobs=true)
- **OPUS-MT en→he:** `Helsinki-NLP/opus-mt-en-he`, Apache-2.0, Tatoeba BLEU 40.1 / chrF 0.609 ([model card](https://huggingface.co/Helsinki-NLP/opus-mt-en-he)). The checkpoint is 313.8 MB, with 0.8-0.9 MB SentencePiece files ([HF API](https://huggingface.co/api/models/Helsinki-NLP/opus-mt-en-he?blobs=true)).
  - Hugging Face has no `tc-big` en→he model; the HF search lists `tc-big-he-en` but no `tc-big-en-he`. — [HF API search](https://huggingface.co/api/models?author=Helsinki-NLP&search=opus-mt-tc-big-en-he)
  - The Tatoeba-Challenge eng-heb page lists models only up to `opus+bt-2021-04-13` (transformer-align). — [eng-heb README](https://raw.githubusercontent.com/Helsinki-NLP/Tatoeba-Challenge/master/models/eng-heb/README.md)
- **Other OPUS-MT pairs (all Apache-2.0):**
  - `opus-mt-he-ru` / `opus-mt-ru-he`: 153 MB each
  - `opus-mt-he-ar` / `opus-mt-ar-he`: 309 MB each
  
  — [HF API he-ru](https://huggingface.co/api/models/Helsinki-NLP/opus-mt-he-ru?blobs=true); [HF API ar-he](https://huggingface.co/api/models/Helsinki-NLP/opus-mt-ar-he?blobs=true)
- **Firefox Translations (Bergamot) models.** Firefox's model collection has en→he and he→en at version 1.0. Each direction has:
  - a model file `model.*.intgemm.alphas.bin` of 17.14 MB (8-bit intgemm)
  - a lexical shortlist of 3.07 MB (en→he) or 4.64 MB (he→en)
  - a SentencePiece vocab of 0.85 MB
  
  It also has ar↔en and ru↔en; 742 records cover 116 language pairs. — [Firefox Remote Settings `translations-models`](https://firefox.settings.services.mozilla.com/v1/buckets/main/collections/translations-models/records)
- The `mozilla/firefox-translations-models` repository license is MPL-2.0. — [LICENSE](https://raw.githubusercontent.com/mozilla/firefox-translations-models/main/LICENSE)
- The Bergamot engine is a Marian fork compiled to WebAssembly for the browser, and the WASM build is slower "due to lack of optimized matrix-multiply primitives". Native intgemm is linked only in privileged Firefox contexts. — [Mozilla Hacks](https://hacks.mozilla.org/2022/06/neural-machine-translation-engine-for-firefox-translations-add-on/); [npm @browsermt/bergamot-translator](https://www.npmjs.com/package/@browsermt/bergamot-translator) (both via search summary)
- **ML Kit on-device translation:**
  - It supports Hebrew, Arabic and Russian. — [ML Kit language list](https://developers.google.com/ml-kit/language/translation/translation-language-support)
  - It is "Powered by the same models used by the Google Translate app's offline mode". — [ML Kit translation](https://developers.google.com/ml-kit/language/translation)
  - "On-device translation is intended for casual and simple translations". — [ML Kit translation](https://developers.google.com/ml-kit/language/translation)
  - Pairs that do not involve English "utilize English as an intermediary". — [ML Kit translation](https://developers.google.com/ml-kit/language/translation)
  - Language packs are downloaded dynamically. — [ML Kit translation](https://developers.google.com/ml-kit/language/translation)
- **NLLB-200-distilled-600M** is CC-BY-NC-4.0, with a 2.46 GB fp32 checkpoint. — [HF API](https://huggingface.co/api/models/facebook/nllb-200-distilled-600M?blobs=true)
- **RTranslator 2.x** (app code Apache-2.0) runs NLLB-Distilled-600M and Whisper-Small, converted to ONNX and int8-quantized, on ONNX Runtime in an Android app. — [RTranslator](https://github.com/niedev/RTranslator); [LICENSE.txt](https://raw.githubusercontent.com/niedev/RTranslator/master/LICENSE.txt)
  - It needs "at least 6GB of RAM"; NLLB alone takes about 1.3 GB RAM. — [RTranslator](https://github.com/niedev/RTranslator)
  - The first launch downloads 1.2 GB. — [RTranslator](https://github.com/niedev/RTranslator)
  - The optimized NLLB takes 2 s for 75 tokens, versus 8 s for a plain export. — [RTranslator](https://github.com/niedev/RTranslator)
  - Hebrew is only in its "low quality languages" list. — [RTranslator](https://github.com/niedev/RTranslator)
  - The page notes that version 3.0 beta replaces NLLB. — [RTranslator](https://github.com/niedev/RTranslator)
- **MADLAD-400-3B-MT** is Apache-2.0: 11.76 GB fp32, with GGUF q2k 966 MB, q3k 1.26 GB and q4k 1.65 GB. — [HF API](https://huggingface.co/api/models/google/madlad400-3b-mt?blobs=true)
- **TranslateGemma-4B-it** uses the Gemma license, with about 8.6 GB of bf16 shards. — [HF API](https://huggingface.co/api/models/google/translategemma-4b-it?blobs=true)
- **Small LLMs on Hebrew translation:** the DictaLM 3.0 paper judges translation by GPT-4o in pairwise comparison against Gemini-2.5-Pro, on English paragraphs of 20-40 words. The ~1.7B results: DictaLM-3.0-1.7B-Instruct 2.16, Thinking 2.51, gemma-3-1b-it 0.15, Qwen3-1.7B (think) 0. — [DictaLM 3.0 paper, Table 8](https://arxiv.org/html/2602.02104)
- `onnxruntime-android` (1.22.0 listed) and `onnxruntime-extensions-android` (0.13.0) are prebuilt AARs on Maven Central. — [search.maven.org](https://search.maven.org/solrsearch/select?q=g:com.microsoft.onnxruntime&rows=30&wt=json)
- An existing app, "Offline Translator" (`dev.davidv.translator`), does on-device translation of text, images and PDF/ODT with Mozilla's models. It is GPL-3.0-or-later, so it is for learning only. — [F-Droid](https://f-droid.org/en/packages/dev.davidv.translator/); [IzzyOnDroid](https://apt.izzysoft.de/fdroid/index/apk/dev.davidv.translator?repo=main) (via search summary)

### Inferences
- **Recommended path: OPUS-MT on the existing ONNX Runtime.**
  - Export encoder and decoder (with KV cache) to ONNX in CI with Hugging Face Optimum, then int8-quantize. The 476 MB + 314 MB fp32 models become about 120 MB + 80 MB (int8 is a quarter of fp32).
  - Java needs two pieces. The first is a SentencePiece tokenizer: a small pure-Java unigram/BPE reader of `source.spm`/`target.spm`, or the `onnxruntime-extensions-android` AAR if it includes the SentencePiece op (not verified). The second is a greedy or small-beam decoding loop.
  - RTranslator shows the same pattern works from Java on Android with a model 3-8× larger.
  - Arabic or Russian can be added later at about 40-80 MB per direction in int8.
- **Expected quality:** he→en is good for messages and short texts (chrF 0.68 on FLORES-101). en→he is the weak side: an older base model, measured only on short Tatoeba sentences. It suits "איך אומרים באנגלית ..." and short phrases, not documents.
- **Expected speed:** probably sub-second to about 2 s per sentence on a modern phone CPU, extrapolated from RTranslator's 2 s per 75 tokens with a 600M model. This must be measured.
- **Firefox models are the best size/quality bet but carry a research risk.** They are 22 MB per direction, but no Java/ORT runtime exists. The engine is C++/WASM (Marian intgemm + shortlist), and converting them to ONNX is unverified. A WASM-in-WebView path is conceivable but unproven on Android WebView. MPL-2.0 is weak (file-level) copyleft: shipping the unmodified model files with notice is generally fine. Flag it to the owner.
- **ML Kit as an optional fallback only.** It is the simplest code (Java API), but it is closed-source, models come from Google servers, he↔ar and he↔ru pivot through English, and it contradicts the "no Google dependency" spirit.
- **Excluded:** NLLB (non-commercial; 1.3 GB RAM), MADLAD (≥1 GB even at 2-bit, and GGUF needs a native runtime), TranslateGemma (too large; Gemma terms), and ≤1B LLMs (near-zero Hebrew translation scores).
- **Voice UX:** "תרגם לאנגלית: …", "איך אומרים …", "תתרגם את ההודעה האחרונה" (notification text), then speak the result with an English TTS voice. Combine with OCR (KQ3) for "תרגם את מה שכתוב בתמונה".
- **Resource cost:** about 200 MB download for he↔en, about 300-500 MB RAM while translating, models loaded on demand.
- **Risks:**
  - CC-BY-4.0 attribution for `tc-big-he-en`.
  - The en→he quality gap.
  - Effort on the decoding loop and tokenizer.
  - The ONNX export of Marian with past key values needs a Java-side cache loop.

### Gaps
- No COMET scores for any Hebrew model were found, and no FLORES score for `opus-mt-en-he`.
- Quality metrics for Firefox's Hebrew models were not found.
- The license of the Remote Settings model files is not stated per record; only the old models repo shows MPL-2.0.
- ONNX conversion of the Firefox models was not tested.
- The ML Kit Hebrew language-pack size was not stated on the pages checked.
- RTranslator 3.0's replacement models were not identified.
- Phone latency of OPUS-MT int8 via ORT was not measured.

## Key Question 3: Hebrew OCR on the phone ("what is written in this picture")

### Takeaway
ML Kit Text Recognition does not support Hebrew at all. Two no-NDK paths exist.

1. **Tesseract via the prebuilt Apache-2.0 Tesseract4Android AAR** (about 13 MB) plus `heb.traineddata` (1-4 MB). It is mature but weak on photos.
2. **A community Apache-2.0 PaddleOCR Hebrew fine-tune shipped as ONNX** (detector 4.6 MB + int8 recognizer 20 MB). It runs on the ONNX Runtime the app already has, and claims about half of Tesseract's page-level error, but its numbers are in-house and unverified.

### Cited Findings
- ML Kit Text Recognition v2 supports Latin, Devanagari, Chinese, Japanese and Korean scripts. Hebrew appears in no tier (supported, experimental or mapped). — [ML Kit v2 languages](https://developers.google.com/ml-kit/vision/text-recognition/v2/languages)
- Tesseract Hebrew data sizes. The repositories are Apache-2.0 ([tessdata_fast LICENSE](https://raw.githubusercontent.com/tesseract-ocr/tessdata_fast/main/LICENSE)).

  | File | fast | best | tessdata (legacy+LSTM) |
  |---|---|---|---|
  | `heb.traineddata` | 0.96 MB ([fast](https://raw.githubusercontent.com/tesseract-ocr/tessdata_fast/main/heb.traineddata)) | 3.70 MB ([best](https://raw.githubusercontent.com/tesseract-ocr/tessdata_best/main/heb.traineddata)) | 5.41 MB ([tessdata](https://raw.githubusercontent.com/tesseract-ocr/tessdata/main/heb.traineddata)) |
  | `script/Hebrew.traineddata` | 4.87 MB | 12.2 MB | |

- **Tesseract4Android** is Apache-2.0 ([LICENSE](https://raw.githubusercontent.com/adaptech-cz/Tesseract4Android/master/LICENSE)).
  - It is consumed from JitPack as `cz.adaptech.tesseract4android:tesseract4android:4.9.0`, with an `-openmp` variant. — [README](https://raw.githubusercontent.com/adaptech-cz/Tesseract4Android/master/README.md)
  - The 4.9.0 AAR is 12,848,454 bytes; the OpenMP one is 14,081,889 bytes. — [JitPack AAR](https://jitpack.io/cz/adaptech/tesseract4android/tesseract4android/4.9.0/tesseract4android-4.9.0.aar)
  - An F-Droid OCR app moved to Tesseract4Android 4.8.0 (Tesseract 5.5.0). — [F-Droid org.totschnig.ocr.tesseract](https://f-droid.org/he/packages/org.totschnig.ocr.tesseract/) (via search summary)
- **`Rivok/paddleocr-hebrew`**: Apache-2.0, fine-tuned from PaddleOCR 3.7.0, ONNX-only. — [model card](https://huggingface.co/Rivok/paddleocr-hebrew)
  - Model files:
    - SVTRv2 CTC recognizer: 77 MB, or 20 MB int8
    - NRTR encoder/decoder: 72 + 27 MB
    - light SVTRv2-small: 28 + 27 MB
    - `mobile-word`: 7.4 MB
    - word and line detectors (mobile DBNet): 4.6 MB each
  - Claimed CER, all on the authors' in-house test sets:

    | Test | Rivok | Tesseract |
    |---|---|---|
    | Clean pure Hebrew (SVTRv2 NRTR) | 0.35% | 1.34% |
    | Real bilingual Hebrew+Latin, n=233 | 2.33% | 16.14% |
    | Page level, 71 pages | 7.56% | 14.20% |

    INT8 vs full CTC on 1,861 line crops: 10.39% vs 10.42%.
  - Output is in logical Unicode order.
  - "Training data for the 0.1.x models was not fully recorded", and the benchmark harness is not shipped.
- **`davidventura/translator-ppocr-rec`**: Apache-2.0, a fine-tune of PP-OCRv6 "small" for Hebrew. — [model card](https://huggingface.co/davidventura/translator-ppocr-rec)
  - "Hebrew does not do Niqqud".
  - It emits glyphs in visual (left-to-right) order, so it needs reversal logic.
  - It was "Trained exclusively on synthetic data" and "evaluated against 3 pictures, was better than Tesseract".
  - Formats are PaddlePaddle/MNN; no ONNX is mentioned.
- The app already has camera capture ("צלם תמונה") and on-screen text reading through accessibility ("מה כתוב על המסך"). — [ozer13/README.md](../../../../../ozer13/README.md)

### Inferences
- **Recommended: ONNX path (`Rivok/paddleocr-hebrew`, line or word detector + int8 CTC recognizer, about 25 MB download)** on the existing ONNX Runtime. It adds no native libraries and has the best claimed accuracy. The Java work:
  1. Resize and normalize the photo.
  2. Run the DBNet probability map, then binarize and extract connected components into rotated boxes (pure Java, no OpenCV).
  3. Crop and rescale each line to 48 px height.
  4. Run the recognizer and do a CTC greedy decode with the model's charset.
  5. Order lines right-to-left and top-to-bottom, then speak or display.
- **Fallback or benchmark: Tesseract4Android.** It is a simple Java API (`TessBaseAPI`) and adds about 13 MB of AAR to the APK. ABI filtering can cut this; only arm64 matters for 8 GB phones. Pair it with `heb.traineddata` best (3.7 MB). Use it if the ONNX path fails on real photos.
- **Before committing:** run both on 30-50 of the owner's own photos (letters, medicine labels, signs, bills, screens). The Rivok numbers are self-reported.
- **User value:**
  - "מה כתוב בתמונה" (camera, last photo or shared image), read aloud.
  - "תקריא את המכתב" for elderly or low-vision users.
  - "תרגם את מה שכתוב" combined with KQ2.
  - Copying a phone number from a photo into "תתקשר".
- **Resource cost:** about 25 MB of models; RAM about 100-200 MB during recognition; roughly 1-3 s per photo on a modern CPU (estimated, not measured).
- **Risks:**
  - Unverified accuracy.
  - Unknown training-data provenance for Rivok (the weights are Apache-2.0, the data sources are not listed).
  - Niqqud is not supported in davidventura's model; Rivok is unknown.
  - Mixed Hebrew/Latin lines need bidi-correct ordering.
  - Possible ORT operator issues with the NRTR export; the CTC model is simpler.

### Gaps
- No independent benchmark of Hebrew OCR on phone photos was found. All comparative numbers come from a model author.
- I found no official PaddleOCR Hebrew recognizer. The PP-OCRv5 multilingual page lists 106 languages per a search summary, but the full table was not opened. — [PP-OCRv5 multi-languages](https://paddlepaddle.github.io/PaddleOCR/main/en/version3.x/algorithm/PP-OCRv5/PP-OCRv5_multi_languages.html)
- Per-ABI size of the Tesseract4Android native libraries, and actual latency/RAM on a phone, were not measured.
- Whether the Rivok models handle niqqud or handwriting was not stated.

## Key Question 4: Offline question answering over Hebrew Wikipedia ZIM files (retrieval, extractive answers, ZIM sizes, LLM summarization)

### Takeaway
Hebrew Wikipedia has 411,114 articles. Kiwix ships it as mini 782 MB, top-nopic 836 MB, nopic 3.1 GB or maxi 8.1 GB. A good offline design is retrieval followed by extraction:
- **Retrieval:** a CI-built index over article leads, BM25 plus an optional small embedding rerank (multilingual-e5-small, MIT).
- **Answer:** extract the span with DictaBERT-HeQ (CC-BY-4.0; HeQ EM 63.6 / F1 72.9).

That is about 300-450 MB of optional models plus a 20-160 MB index. Generative summarization within 1 GB is not acceptable today. DictaLM-3.0-1.7B, the only Hebrew-capable small model, is 1.1 GB at Q4 and wins about 10% against a frontier model. General ≤1B models score near zero, and on mid-range CPUs it would take tens of seconds per answer.

### Cited Findings
- Kiwix Hebrew Wikipedia ZIMs on 14.12.2026 ([Kiwix wikipedia listing](https://download.kiwix.org/zim/wikipedia/)):

  | File | Size |
  |---|---|
  | `wikipedia_he_all_maxi_2026-07` | 8.1 GB |
  | `wikipedia_he_all_nopic_2026-07a` | 3.1 GB |
  | `wikipedia_he_all_mini_2026-07a` | 782 MB |
  | `wikipedia_he_top_maxi_2026-10` | 2.2 GB |
  | `wikipedia_he_top_nopic_2026-10` | 836 MB |
  | `wikipedia_he_top_mini_2026-10` | 226 MB |
  | `wikipedia_he_50000_maxi_2026-08` | 2.0 GB |

  Earlier "all" builds are dated 2025-08 and 2026-04, i.e. roughly every 3-4 months.
- Other Hebrew ZIMs:
  - `wiktionary_he_all_nopic_2026-10`: 44 MB — [Kiwix wiktionary](https://download.kiwix.org/zim/wiktionary/)
  - `wikiquote_he_all_nopic_2026-10`: 32 MB — [Kiwix wikiquote](https://download.kiwix.org/zim/wikiquote/)
  - `wikisource_he_all_nopic_2026-07`: 1.3 GB — [Kiwix wikisource](https://download.kiwix.org/zim/wikisource/)
- Hebrew Wikipedia statistics on 14.12.2026: 411,114 articles; 279,147,226 article words (CirrusSearch count). — [he.wikipedia siteinfo API](https://he.wikipedia.org/w/api.php?action=query&meta=siteinfo&siprop=statistics&format=json)
- A ZIM's full-text and title indexes are Xapian databases (`X/fulltext/xapian`, `X/title/xapian`). — [zxs](https://github.com/r0qs/zxs) (via search summary)
  - A pure-Go reader/writer exists for the Xapian Glass backend that libzim uses. — [gozim](https://pkg.go.dev/github.com/cookiengineer/gozim) (via search summary)
  - The official Java binding `java-libkiwix` is GPL-3.0 and native. — [LICENSE](https://raw.githubusercontent.com/kiwix/java-libkiwix/main/LICENSE)
- **`dicta-il/dictabert-heq`**: CC-BY-4.0 ([model card](https://huggingface.co/dicta-il/dictabert-heq)), a 735 MB fp32 checkpoint ([HF API](https://huggingface.co/api/models/dicta-il/dictabert-heq?blobs=true)). It uses "the standard HuggingFace architecture for Bert-Question-Answering". — [DictaBERT paper](https://arxiv.org/html/2308.16687v2)
- HeQ results ([DictaBERT paper, Table 3](https://arxiv.org/html/2308.16687v2)). HeQ has "30K high quality samples from the GeekTime newsfeed, and from Wikipedia".

  | Model | EM | F1 |
  |---|---|---|
  | DictaBERT | 63.6 | 72.9 |
  | mBERT | 62.7 | 71.42 |
  | AlephBERT | 57.91 | 67.66 |
  | mT5-XL | 63.4 | 73.5 |
  | ChatGPT (2023) | 9.38 | 32.19 |

- A smaller `dictabert-tiny` exists (CC-BY-4.0; 180 MB fp32), but there is no HeQ fine-tune of it; `dictabert-tiny-heq` does not exist. — [HF API](https://huggingface.co/api/models/dicta-il/dictabert-tiny?blobs=true); [dicta-il model list](https://huggingface.co/api/models?author=dicta-il&limit=200)
- **Embedding models:**
  - `intfloat/multilingual-e5-small` is MIT. Its repo includes an int8 ONNX file of 118.3 MB (`onnx/model_qint8_avx512_vnni.onnx`). — [HF API](https://huggingface.co/api/models/intfloat/multilingual-e5-small?blobs=true)
  - `dicta-il/neodictabert-bilingual-embed` is CC-BY-4.0, 768-dimensional, and "achieved #10 on the private phase of the Hebrew Semantic Retrieval National Challenge". It loads with `trust_remote_code=True` and is 725 MB fp32. — [model card](https://huggingface.co/dicta-il/neodictabert-bilingual-embed); [HF API](https://huggingface.co/api/models/dicta-il/neodictabert-bilingual-embed?blobs=true)
- **Generative option:** DictaLM-3.0-1.7B is Apache-2.0 on Hugging Face ([HF API](https://huggingface.co/api/models/dicta-il/DictaLM-3.0-1.7B-Instruct?blobs=true)).
  - Its GGUF sizes are Q4_K_M 1,107 MB, Q5_K_M 1,258 MB and Q8_0 1,834 MB (Thinking variant). — [HF API](https://huggingface.co/api/models/dicta-il/DictaLM-3.0-1.7B-Thinking-GGUF?blobs=true)
  - Hebrew summarization was scored as a pairwise win-rate against Gemini-2.5-Pro summaries (GPT-4o judge, 1,000 documents). — [DictaLM 3.0 paper, Table 8](https://arxiv.org/html/2602.02104)

    | Model | Summarization score |
    |---|---|
    | DictaLM-3.0-1.7B-Instruct | 9.72 |
    | DictaLM-3.0-1.7B-Thinking | 10.22 |
    | gemma-3-1b-it | 0.35 |
    | Qwen3-1.7B (think) | 0.4 |

- **Phone LLM speed (from the 9.12 research note, not re-verified here):**
  - about 6 tok/s for a 1.7B model on Snapdragon 7-class CPUs (third-party)
  - LFM2.5-1.2B INT4 at 255 prefill / 37 decode tok/s on a Galaxy S25 Ultra
  - Gemma 4 E2B at 47 decode tok/s on an S26 Ultra CPU
  
  — [on-device-llm-tool-calling.md](on-device-llm-tool-calling.md), citing [Cactus docs](https://docs.cactuscompute.com/v1.8/)
- The app already answers "מי היה …" / "מה זה …" from a user-supplied ZIM, with "המשך". — [ozer13/README.md](../../../../../ozer13/README.md)

### Inferences
- **Why a custom index is needed:** the app's Java ZIM reader cannot use the ZIM's Xapian full-text index. No Java reader exists (the Go port shows one is possible, but it is a large job), and libkiwix is GPL plus native. So retrieval needs its own index.
- **Recommended architecture: retrieve, then extract.**
  1. **Index (built in CI per ZIM release, as an optional download).** For each of about 411k articles: title, redirects/aliases, and the lead paragraph or first ~2 paragraphs, as a compact BM25 inverted index in pure Java, plus optional dense vectors. The dense index costs:
     - 411k × 384 dims × 1 byte = about 158 MB (int8, e5-small)
     - about 20 MB with 1-bit binary codes plus int8 rerank of the top 100
     - about 316 MB for 768-d NeoDictaBERT int8
  2. **Query:** take BM25 top-50 by title and lead. Optionally rerank with e5-small, about tens of ms for one query embedding. The x86-specific int8 file should be re-quantized for ARM.
  3. **Answer:** run DictaBERT-HeQ, int8 about 185 MB, on the top 3-5 passages (512-token windows). Return the span with the surrounding sentence and the article name, and offer "המשך" (existing behavior).
  4. **Low confidence:** fall back to today's behavior, which reads the best article's lead.
- **Budget:** about 300-480 MB of models and index, excluding the ZIM. The user chooses the ZIM: mini 782 MB or top_nopic 836 MB fit the 1 GB idea; nopic 3.1 GB sits on storage outside the budget.
- **Quality expectation:** F1 about 73 means roughly one in four answers is partially wrong, so always read the source sentence. Extractive answers cannot hallucinate beyond the text, and they are fast: a BERT-base pass over 3-5 passages probably takes well under a second on 8 GB-class phones (estimated, not measured).
- **Generative summarization: not recommended under 1 GB.**
  - The only Hebrew-capable small LLM (DictaLM 1.7B) is above 1 GB at Q4 and wins about 10% against a frontier model; ≤1B general models are near 0.
  - At about 6 tok/s on mid-range CPUs, a 150-token Hebrew summary takes about 25 s. It also needs a native LLM runtime AAR (see the prior research on LiteRT-LM / ONNX Runtime GenAI).
  - Revisit only if the owner accepts about 1.1-1.3 GB and flagship-class speed.
- **Retrieval model choice:** start with e5-small (MIT, ONNX available). Test NeoDictaBERT-embed: Hebrew-specialized and #10 in a national retrieval challenge, but CC-BY, 768-d, and custom code, so ONNX export is a risk.
- **Risks:**
  - The index is tied to a specific ZIM build, so CI must rebuild it for each Kiwix release, or the phone builds it locally (hours of CPU for 411k articles; estimated).
  - Attribution: CC-BY for DictaBERT, and Wikipedia's CC BY-SA content when reading text aloud.
  - The 512-token limit means chunking.

### Gaps
- Hebrew retrieval scores for e5-small vs NeoDictaBERT-embed were not found; the national challenge leaderboard was not opened.
- On-device latency and RAM of DictaBERT-HeQ / e5-small on ORT Android were not measured.
- What exactly Kiwix "mini" contains (lead section only?) and the "top" selection criteria were not verified.
- Whether NeoDictaBERT's custom architecture exports to ONNX cleanly is unknown.

## Key Question 5: Personal Jewish-calendar features (yahrzeit, Hebrew birthdays, Shabbat/holiday mode, prayer texts, brachot reminders)

### Takeaway
All of these are cheap (kilobytes, pure Java on the app's existing Hebrew calendar and zmanim) and high-value for the target audience. The yahrzeit and birthday rules are well documented (Calendrical Calculations, as quoted in hebcal), but hebcal's code is GPL, so reimplement from the rules and add a setting for the Adar custom (Mechaber: Adar II; Rema: Adar I or both). More daily-learning schedules come free from the BSD @hebcal/learning the app already uses. Permissive siddur texts exist on Sefaria for each nusach (CC-BY Metsudah, CC0 Shaliehsaboo, Public Domain Daat), but the Torat Emet versions are CC-BY-NC.

### Cited Findings
- **hebcal's yahrzeit algorithm** "defined in 'Calendrical Calculations'" (p. 113):
  - "If the date of death is Marcheshvan 30 ... if that first anniversary was not Marcheshvan 30, use the day before Kislev 1."
  - The same rule applies to Kislev 30, using "the day before Tevet 1".
  - "If the date of death is Adar II, the anniversary is the same day in the last month of the Hebrew year (Adar or Adar II)."
  - "If the date of death is Adar I 30, the anniversary in a Hebrew year that is not a leap year ... is the last day in Shevat."
  - "In all other cases, use the normal (that is, same month number) anniversary."
  
  — [@hebcal/hdate `anniversary.ts`](https://raw.githubusercontent.com/hebcal/hdate-js/main/src/anniversary.ts)
- A yahrzeit falls earlier when the date is missing ("on the last day of the preceding month"), while a birthday "is *postponed* to the first of the following month". — [@hebcal/hdate `anniversary.ts`](https://raw.githubusercontent.com/hebcal/hdate-js/main/src/anniversary.ts)
- Licenses: @hebcal/hdate 0.23.2 is GPL-2.0-or-later ([package.json](https://raw.githubusercontent.com/hebcal/hdate-js/main/package.json)) and @hebcal/core is GPL-2.0 ([LICENSE](https://raw.githubusercontent.com/hebcal/hebcal-es6/main/LICENSE)).
- **Halachic customs:**
  - Shulchan Arukh OC 568:7 (Mechaber): for a death in Adar, in a leap year "יתענה באדר ב'". Rema: "ויש אומרים דיתענה בראשון ... וכן המנהג להתענות בראשון מיהו יש מחמירין להתענות בשניהם". — [Sefaria OC 568:7, Public Domain edition](https://www.sefaria.org/Shulchan_Arukh,_Orach_Chayim.568.7)
  - OC 55:10 Rema: "מי שנולד באדר ונעש' בר מצוה בשנת העיבור אינו נעשה בר מצוה עד אדר השני". — [Sefaria OC 55:10](https://www.sefaria.org/Shulchan_Arukh,_Orach_Chayim.55.10)
- **@hebcal/learning (BSD-2-Clause)** provides these schedules:
  - Talmud: `dafYomi`, `dirshuAmudYomi`, `dafWeekly`, `yerushalmiYomi`
  - Mishna: `mishnaYomi`, `perekYomi`
  - Tanakh: `nachYomi`, `tanakhYomi`, `psalms`
  - Rambam: daily Rambam (1 or 3 chapters), Sefer HaMitzvot
  - Halacha: `arukhHaShulchanYomi`, `kitzurShulchanAruch`, `dirshuDafHalacha`
  - Musar and Chassidut: `chofetzChaim`, `shemiratHaLashon`, `pirkeiAvotSummer`, `tanyaYomi`
  
  — [README](https://raw.githubusercontent.com/hebcal/hebcal-learning/main/README.md); [LICENSE](https://raw.githubusercontent.com/hebcal/hebcal-learning/main/LICENSE)
- The app uses @hebcal/learning (BSD) today for daf yomi, Rambam and Tehillim, and also answers "ספירת העומר". — [ozer13/README.md](../../../../../ozer13/README.md)
- KosherJava zmanim is LGPL-2.1 ([LICENSE](https://raw.githubusercontent.com/KosherJava/zmanim/master/LICENSE)). Its `JewishCalendar` has `getMoladAsInstant()`, `getSofZmanKidushLevanaBetweenMoldos()` and `isBirkasHachamah()`. — [JewishCalendar.java](https://raw.githubusercontent.com/KosherJava/zmanim/master/src/main/java/com/kosherjava/zmanim/hebrewcalendar/JewishCalendar.java)
- **Sefaria Hebrew siddur versions and licenses:**

  | Nusach | Version | License |
  |---|---|---|
  | Ashkenaz | "The Metsudah siddur, 1981" | CC-BY |
  | Ashkenaz | "Daat Siddur Ashkenaz" | Public Domain |
  | Ashkenaz | "Torat Emet 357" | CC-BY-NC |
  | Sefard | Metsudah 1981 | CC-BY |
  | Sefard | Torat Emet 357 | CC-BY-NC |
  | Edot HaMizrach | "Shaliehsaboo Edition" | CC0 |
  | Edot HaMizrach | Torat Emet 357 | CC-BY-NC |

  Several other Hebrew versions show "unknown". — Sefaria API: [Siddur_Ashkenaz](https://www.sefaria.org/api/texts/versions/Siddur_Ashkenaz), [Siddur_Sefard](https://www.sefaria.org/api/texts/versions/Siddur_Sefard), [Siddur_Edot_HaMizrach](https://www.sefaria.org/api/texts/versions/Siddur_Edot_HaMizrach)
- **Android DND automation:** `AutomaticZenRule` is "Rule instance information for a zen (aka DND or Attention Management) mode". Its rule types include `TYPE_SCHEDULE_TIME` ("triggered according to a time-based schedule") and `TYPE_SCHEDULE_CALENDAR`. — [AutomaticZenRule](https://developer.android.com/reference/android/app/AutomaticZenRule)
- The app already has DND control, automatic night mode, sunset-relative reminders and candle-lighting / Shabbat-end times. — [ozer13/README.md](../../../../../ozer13/README.md)

### Inferences
- **Yahrzeit and Hebrew birthdays (top priority, tiny cost).** Store person + Hebrew date + type (yahrzeit / birthday / anniversary / bar or bat mitzvah).
  - Example requests:
    - "תזכור שסבא נפטר בי״ב בניסן תשנ״ה"
    - "מתי היארצייט של סבא השנה"
    - "מתי יום ההולדת העברי שלי"
    - "מתי בר המצווה של יוסי"
  - Compute the next occurrence with the rules above on the existing Hebrew calendar code, and remind on the evening before, since yahrzeit begins at night (the sunset-relative reminders already exist).
  - Ask "מה המנהג באדר" once: אדר ב׳ / אדר א׳ / שניהם.
  - Importing birthdays from Contacts and converting them to Hebrew dates is a natural add-on.
  - Write the code from the rules, not from GPL hebcal. Test vectors may be generated in CI with hebcal (testing does not distribute it).
- **Shabbat/Yom Tov mode.** From candle-lighting (with the user's minutes offset) to tzeit/havdalah:
  - DND through the existing permission (`setInterruptionFilter`, or an `AutomaticZenRule` scheduled per week)
  - no TTS, and the "מוכן ברקע" listening notification off
  - optionally an "erev Shabbat" summary (times, parasha) and a motzei-Shabbat summary of missed calls and messages
  
  Needs care: two-day Yom Tov outside Israel, Chol HaMoed, and "Shabbat mode" being an opt-in that the user can see.
- **More learning schedules (nearly free):** משנה יומית, נ״ך יומי, קיצור שולחן ערוך יומי, חפץ חיים, תניא יומי, ירושלמי, הדף היומי בהלכה (Dirshu), פרקי אבות in summer. They come from the same BSD package already ported.
- **Brachot and mitzvot reminders:**
  - Kiddush Levana window, from the molad; KosherJava (LGPL) can be studied for the window definitions.
  - Nightly Sefirat HaOmer reminder at tzeit, with "ספרת?" tracking for the bracha.
  - Birkat HaIlanot in Nisan.
  - Chanukah candle time each night.
  - Fast start and end times.
  - "Mincha before sunset" alerts.
  - Each is a rule over existing zmanim.
- **Prayer texts (optional, small):**
  - Ship only permissive versions with attribution: Metsudah (CC-BY), Daat Ashkenaz (Public Domain), Shaliehsaboo (CC0).
  - Avoid Torat Emet (CC-BY-NC) and "unknown" versions.
  - Uses: reading aloud ברכת המזון, תפילת הדרך, אשר יצר, קריאת שמע על המיטה, and showing them large on screen.
- **Resource cost:** KB of code; texts probably under a few MB (not measured).
- **Risks:**
  - Halachic customs vary (Adar, Israel vs diaspora, and whether a yahrzeit follows the first anniversary year's rules), so expose settings and use cautious wording ("לפי המנהג שבחרת").
  - Correctness must be covered by CI tests.

### Gaps
- The size of a full siddur extract per nusach was not measured.
- Licenses of Sefaria's merged default versions, and Sefaria's general API terms, were not checked.
- Bat mitzvah age customs and other mourning customs (the first-year yahrzeit when burial is delayed) were not researched.
- API levels of individual `AutomaticZenRule` types were not verified; some types may be Android 15+.

## Key Question 6: Other offline wins common in voice assistants (connectivity toggles, parking spot, long-text reading, media search, routines, contacts) and a cross-cutting ranking

### Takeaway
Several common assistant features need no download at all, only platform APIs the app can use from Java:
- **Caller announcement**, through the call-screening role.
- **Contact add/edit**, through the insert intent.
- **Local media search/play**, through MediaStore and the play-from-search intent.
- **Long-text reading:** chunked TTS, plus PDF via the Apache-2.0 PdfBox-Android.
- **"Where did I park"**, with location the app already has.
- **Native routines.**

Bluetooth, Wi-Fi and mobile-data toggles cannot be flipped silently on Android 13 (apps targeting API 29+/33+ are blocked). The best possible is a one-tap system dialog for turning Bluetooth on, or a settings panel.

### Cited Findings
- **Bluetooth:** `BluetoothAdapter.enable()`/`disable()` were deprecated in API 33: "Starting with Build.VERSION_CODES.TIRAMISU, applications are not allowed to enable/disable Bluetooth". For apps targeting 33+ "this API will always fail and return false". Device owner, profile owner and system apps are exempt. — [BluetoothAdapter](https://developer.android.com/reference/android/bluetooth/BluetoothAdapter)
- `ACTION_REQUEST_ENABLE`: "Show a system activity that allows the user to turn on Bluetooth." — [BluetoothAdapter](https://developer.android.com/reference/android/bluetooth/BluetoothAdapter)
- **Wi-Fi:** `setWifiEnabled` was deprecated in API 29: "Starting with Build.VERSION_CODES#Q, applications are not allowed to enable/disable Wi-Fi". For apps targeting Q+ it "will always fail and return false". — [WifiManager](https://developer.android.com/reference/android/net/wifi/WifiManager)
- **Settings panels** ("Settings panels appear above the calling app"):
  - `ACTION_INTERNET_CONNECTIVITY` ("settings to enable internet connection")
  - `ACTION_WIFI`
  - `ACTION_NFC`
  - `ACTION_VOLUME`
  
  — [Settings.Panel](https://developer.android.com/reference/android/provider/Settings.Panel)
- **TTS:** `TextToSpeech.getMaxSpeechInputLength()` is the "Limit of length of input string passed to speak and synthesizeToFile". — [TextToSpeech](https://developer.android.com/reference/android/speech/tts/TextToSpeech)
- **PDF text extraction:** PdfBox-Android is Apache-2.0. — [LICENSE.txt](https://raw.githubusercontent.com/TomRoush/PdfBox-Android/master/LICENSE.txt)
- **Call screening:** the framework binds to the `CallScreeningService` of the app holding `RoleManager.ROLE_CALL_SCREENING` "when incoming calls are received (prior to ringing)". The service "must call respondToCall ... within 5 seconds". — [CallScreeningService](https://developer.android.com/reference/android/telecom/CallScreeningService)
- **Media:** `MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH` is "An intent to perform a search for music media and automatically play content from the result when possible. This can be fired, for example, by the result of a voice recognition command to listen to music." — [MediaStore](https://developer.android.com/reference/android/provider/MediaStore)
- **Contacts:** `ContactsContract.Intents.Insert.ACTION` is "The action code to use when adding a contact" (`android.intent.action.INSERT`), with extras such as company and phone. — [ContactsContract.Intents.Insert](https://developer.android.com/reference/android/provider/ContactsContract.Intents.Insert)
- **Already in the app** (so excluded here): "הגדרות WiFi", music transport controls, "איפה אני", "חזור על זה", "דבר לאט יותר", notes and lists, MacroDroid macros, and user-defined commands. — [ozer13/README.md](../../../../../ozer13/README.md)

### Inferences
- **Connectivity by voice:**
  - "הדלק בלוטות׳" → `ACTION_REQUEST_ENABLE` (one tap, needs `BLUETOOTH_CONNECT` on Android 12+).
  - "כבה בלוטות׳" → Bluetooth settings.
  - "כבה/הדלק WiFi", "נתונים סלולריים" → the internet-connectivity panel, which covers Wi-Fi and mobile data in one sheet.
  - "NFC" → the NFC panel.
  - Tapping quick-settings tiles through the accessibility service is possible but fragile across OEM skins; keep it opt-in.
  - Cost: none.
- **Caller announcement ("מתקשר: אמא"):** take the screening role, then resolve the number in Contacts (offline) and speak the name over the ring.
  - Valuable for drivers, the elderly and low-vision users; offline; Android 10+.
  - Risks: conflicts with other screening or spam apps holding the role, and OEM differences.
- **"איפה החניתי" / "שמור את המקום הזה":**
  - Store fix + time (+ optional photo), then answer with distance and direction, or navigate through the existing navigation code.
  - Optionally auto-save when the car's Bluetooth disconnects, which needs `BLUETOOTH_CONNECT` and the device chosen once.
  - Cost: none.
- **Reading long texts aloud:**
  - Chunk by sentence under `getMaxSpeechInputLength()` with resume position: "המשך מאיפה שעצרנו", "קרא מהר יותר".
  - Sources: a shared text or file, notes, a ZIM article, EPUB (zip+XHTML, pure Java) and PDF (PdfBox-Android, jar size not measured).
- **Local media:**
  - "נגן את X" → `INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH` to the user's music app, or query `MediaStore.Audio` (`READ_MEDIA_AUDIO` on 13) and play local files.
  - "הראה תמונות מאתמול" → `MediaStore.Images` by date.
- **Contacts:**
  - "שמור את המספר הזה בתור יוסי" → the insert intent prefilled, with no `WRITE_CONTACTS` needed.
  - "מתי יום ההולדת של משה" → the contact's event rows, combining with KQ5's Hebrew-date conversion.
  - "מה המייל של…".
- **Native routines.** Triggers by time, zmanim ("שעה לפני שבת"), charging, headset or car Bluetooth connect, each running a list of the assistant's own commands. This covers common MacroDroid uses without a second app; MacroDroid stays for power users.
- **Cross-cutting ranking:** value, download and effort for all candidates in this note (my assessment).

  | Rank | Candidate | Value for this audience | Optional download | Effort | License risk |
  |---|---|---|---|---|---|
  | 1 | Yahrzeit / Hebrew birthdays, Shabbat mode, more learning schedules, brachot reminders | High | about 0 | Low | None if reimplemented from rules |
  | 2 | Caller announcement, contacts add, media play, connectivity panels, parking spot, long-text reading, routines | Medium-high | 0 (PdfBox a few MB) | Low-medium | None |
  | 3 | Offline bus/train timetable (next departures; later A→B) | High | about 2-5 MB, refreshed weekly | Medium (CI pipeline + Java RAPTOR) | MOT terms unverified |
  | 4 | Hebrew OCR | High for elderly / low vision | about 25 MB (ONNX) or about 13 MB AAR + 4 MB data | Medium | Low (verify data provenance) |
  | 5 | Translation he↔en (later ar/ru) | Medium | about 200 MB int8 (+40-80 MB per extra direction) | Medium-high | CC-BY attribution |
  | 6 | Extractive QA over the Hebrew Wikipedia ZIM | Medium | about 300-480 MB models + index (ZIM separate) | High | CC-BY attribution |
  | 7 | LLM summarization (≤1 GB) | Low (quality) | ≥1.1 GB | High | Not recommended |

  The recommended optional downloads (OCR + translation + QA) total about 525-700 MB, inside the about-1 GB envelope. They are separate opt-in downloads, loaded on demand, never all at once next to the ASR model.

### Gaps
- Toggling airplane mode or mobile data through accessibility was not tested.
- `ACCESS_MEDIA_LOCATION` and photo-location search were not verified.
- PdfBox-Android jar size and Android 8 compatibility were not measured.
- CallScreeningService behavior on Samsung/Xiaomi (with OEM spam filters) was not verified.
- Activity-recognition-based automatic parking detection was not researched.

## Key Question 7: Optional appendix, features that need the network (weather, currency, real-time buses, Red Alert, news)

### Takeaway
- **Currency:** the cleanest option is the Bank of Israel SDMX API (no key; verified live 14.12.2026), cacheable for offline conversion.
- **Weather:** MET Norway's API (CC BY 4.0; identifying User-Agent; caching required). The Israel Meteorological Service observation API needs a per-user token, and no official forecast API was found.
- **Real-time buses:** possible only through a relay such as Hasadna's Stride, since MOT SIRI needs a whitelisted static IP.
- **Red Alert:** must not be built on oref.org.il's unofficial, geo-blocked endpoints as a safety feature.

### Cited Findings
- **MET Norway terms:**
  - "All open data require attribution as specified in the CC BY 4.0 license."
  - Requests "must (if possible) include an identifying User Agent-string".
  - "Anything over 20 requests/second per application (total, not per client) requires special agreement".
  - Apps "should cache all API responses", with `Expires`/`If-Modified-Since` handling, and coordinates truncated to 4 decimals.
  - No price or SLA is stated.
  
  — [MET Norway Terms of Service](https://developer.yr.no/doc/TermsOfService)
- **IMS:** the Envista observation API requires a token, by registering at api.ims.gov.il or emailing ims@ims.gov.il per third-party docs. Endpoints include `/v1/envista/stations` and `/stations/{id}/data/latest`. — [ims-envista (PyPI)](https://pypi.org/project/ims-envista/); [apis-hub IMS guide](https://apis-hub-eosin.vercel.app/en/apis/ims-israel-weather) (both third-party, via search summary)
- **Bank of Israel:** a live query on 14.12.2026 to the SDMX REST endpoint (dataflow `BOI.STATISTICS/EXR/1.0`, `DATA_TYPE=OF00`, CSV, no key) returned `RER_USD_ILS` 3.314 for 2026-12-14, with daily values back to 2026-12-07. — [BOI SDMX query](https://edge.boi.gov.il/FusionEdgeServer/sdmx/v2/data/dataflow/BOI.STATISTICS/EXR/1.0/?c%5BDATA_TYPE%5D=OF00&c%5BBASE_CURRENCY%5D=USD&startperiod=2026-12-07&format=csv). BOI's guide documents this extraction. — [BOI PDF guide](https://www.boi.org.il/media/tzxbuhhj/extracting-representative-exchange-rates-from-the-new-series-database.pdf)
- **Real-time buses:** MOT SIRI-SM requires an application and a whitelisted static IP. — [curlbus README](https://raw.githubusercontent.com/elad661/curlbus/master/README.md)
  - Stride snapshots were about 1-2 minutes fresh on 14.12.2026 (see KQ1). — [Stride siri_snapshots](https://open-bus-stride-api.hasadna.org.il/siri_snapshots/list?limit=1&order_by=id%20desc)
- **Pikud HaOref:** community projects describe the `alerts.json` endpoint under `/WarningMessages/alert/` as unofficial and say it "is only accessible from within Israel". — [pikud-haoref-api (npm)](https://npmjs.com/package/pikud-haoref-api); [RedAlert, "Not Official"](https://github.com/idodov/RedAlert/blob/main/english.md) (via search summary)
- **Network use today:** the app uses the network only for update checks against GitHub. — [ozer13/README.md](../../../../../ozer13/README.md)

### Inferences
- **Currency, cheapest and most useful:**
  - "כמה זה 100 דולר בשקלים" → convert with the last cached representative rates, saying the date ("לפי השער היציג מ-14.12").
  - Refresh daily when online.
  - Fits the existing unit converter.
- **Weather:**
  - MET Norway Locationforecast with locally generated Hebrew phrasing ("מחר בירושלים 14 עד 21 מעלות, סיכוי לגשם 40%").
  - Cache hourly, send a generic app User-Agent (no personal data), and attribute "MET Norway, CC BY 4.0".
  - IMS is authoritative for Israel but needs a token, and an APK cannot safely embed a shared key. Use a per-user token or skip it.
- **Real-time buses:** an opt-in "בזמן אמת" layer over the offline timetable, through Stride. Show the source and freshness, and fall back silently to the schedule.
- **Red Alert:** do not offer it as a safety feature. The endpoint is unofficial, geo-blocked and changeable, and a missed alert is dangerous. At most offer an on-demand "מה היו ההתרעות האחרונות" with a disclaimer, pointing users to the official Home Front Command app.
- **News:** a possible "חדשות" command reading the headlines of public RSS feeds. Terms vary per outlet and were not researched.
- **Privacy:** every network feature should be opt-in, listed in settings, and should send no personal data beyond coarse coordinates (MET requires 4-decimal truncation anyway).

### Gaps
- The official IMS API documentation and terms were not retrieved, and no official IMS forecast API was found.
- Open-Meteo is free for non-commercial use only, with CC BY 4.0 data, per a search snippet. Its terms page was not opened.
- Bank of Israel API terms and rate limits were not checked. A third-party page claims a different API path, but the v2 path worked on 14.12.2026.
- The official Home Front Command app and Android cell-broadcast behavior in Israel were not researched. Stride's terms were not found.
- News RSS terms (Kan, Ynet and others) were not researched.
