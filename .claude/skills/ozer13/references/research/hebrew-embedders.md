# מודל קל להשוואת משפטים בעברית (14.12.2026, לא הושלם)

המטרה: שכבה שמבינה **ניסוח אחר** ("תעיר אותי בשש" מול "שעון מעורר לשש"), לא רק שגיאות הקלדה. משפט שהכללים לא הבינו -> וקטור -> השוואה לדוגמאות של כל כישור ושל כל כרטיס כלי (k-NN, סף לכל כישור ופער מהמקום השני) -> הכלל של הכישור מחלץ את הפרטים. ההמשך של `report-tools.md` סעיף 2 ושל `report.md` ("מודל שפה במכשיר").

## מה נמדד: ציוני עברית מ-MTEB
המקור: המאגר הרשמי `embeddings-benchmark/results` ב-GitHub (commit `b9df4852`, 13.12.2026), התיקייה `results/<מודל>/<גרסה>/`. החילוץ: `scripts/research/mteb_he.py <clone>` (שכפול חלקי: `git clone --filter=blob:none --sparse --depth 1`, ואז `sparse-checkout` רק ל-`MassiveIntentClassification.json`, `MassiveScenarioClassification.json`, `SIB200Classification.json`, `model_meta.json` של המועמדים). Hugging Face חסום בסביבה Default - את כרטיסי המודלים לא היה אפשר לקרוא, ולכן רישיון/גודל שחסרים ב-`model_meta.json` מסומנים "?".

`intent` = MassiveIntentClassification (he) - **הכי קרוב לשימוש שלנו** (60 כוונות של עוזר קולי, משפטים קצרים). `scen` = MassiveScenarioClassification (he). `sib` = SIB200 (heb_Hebr, נושאים). כל הציונים = מסווג פשוט על הווקטורים עם מעט דוגמאות לכל כוונה, כמו אצלנו.

| מודל | intent | scen | sib | פרמטרים | ממד | רישיון | הערה |
|---|---|---|---|---|---|---|---|
| BAAI/bge-m3 | 65.2 | 70.0 | 69.1 | 568M | 1024 | MIT | הכי טוב, כבד מדי (2.1GB) |
| sentence-transformers/LaBSE | 56.4 | 63.5 | 57.0 | 471M | 768 | Apache-2.0 | כבד |
| google/embeddinggemma-2 | 53.4 | 67.3 | - | 271M | 768 | Gemma | יצא 6.10.2026; רישיון Gemma |
| google/embeddinggemma-300m | 52.6 | 62.3 | - | 308M | 768 | Gemma | פחות מ-200MB זיכרון עם QAT (לפי Google) |
| **paraphrase-multilingual-MiniLM-L12-v2** | **52.5** | 59.2 | 68.5 | 118M | 384* | Apache-2.0 | *ב-meta כתוב 768; במודל עצמו 384 - לבדוק |
| **intfloat/multilingual-e5-small** | **50.8** | 58.1 | 68.9 | 118M? | 384 | MIT? | אין `model_meta` - הגודל והרישיון מהזיכרון, לבדוק בכרטיס; צריך קידומת `query: ` |
| Snowflake/arctic-embed-m-v2.0 | 49.0 | 57.6 | - | 305M | 768 | Apache-2.0 | |
| **minishlab/potion-multilingual-128M** | **48.4** | 56.2 | 53.4 | 128M | 256 | MIT (README של model2vec) | **סטטי**: בלי רשת נוירונים - טוקנים -> טבלה -> ממוצע |
| static-similarity-mrl-multilingual-v1 | 47.1 | 50.2 | 36.5 | 108M | 1024 | Apache-2.0 | סטטי |
| granite-embedding-278m-multilingual | 46.2 | 55.7 | - | 278M | 768 | Apache-2.0 | |
| minishlab/blink-multilingual-64M | 45.3 | - | - | 64M | 256 | MIT | סטטי, 18.11.2026 |
| granite-embedding-97m-multilingual-r2 | 41.3 | - | - | 97M | 384 | Apache-2.0 | |
| granite-embedding-107m-multilingual | 40.3 | 50.2 | - | 107M | 384 | Apache-2.0 | |

אין ציוני עברית ל-`gte-multilingual-base` ול-`static-retrieval-multilingual-69m-v1`. מודלים עבריים (`dicta-il/neodictabert-bilingual-embed`, `imvladikon/sentence-transformers-alephbert`) לא נמצאים ב-MTEB; neodictabert לפי קטלוג קהילתי כ-400M (כבד), alephbert ב-CC-BY-4.0 - לא נבדקו.

## המסקנה עד כאן
- **שני מועמדים ראשיים, באותו גודל (118M):** paraphrase-multilingual-MiniLM-L12-v2 (52.5, Apache) ו-multilingual-e5-small (50.8, MIT). שניהם 12 שכבות ברוחב 384, עם הטוקנייזר של XLM-R (SentencePiece Unigram, כ-250 אלף טוקנים). **רוב הגודל הוא טבלת הטוקנים** (250k×384 ≈ 96M מתוך 118M): קיצוץ לטוקנים שמופיעים בעברית ובאנגלית (עשרות אלפים) צפוי להוריד את המודל לסדר גודל של 30-35M פרמטרים - בערך 35MB ב-int8. **לא נמדד** - זה החישוב, לא מדידה.
- **מועמד "קליל באמת": potion-multilingual-128M** (model2vec, סטטי). רק 4 נקודות פחות מ-e5-small ב-intent, וההרצה היא חיפוש בטבלה וממוצע - Java טהור, בלי ONNX, מיליוניות שנייה. הגודל: 128M פרמטרים × 256 = טבלה גדולה (כ-128MB ב-int8), אבל גם כאן קיצוץ הטוקנים לעברית יקטין מאוד. לבדוק בכרטיס שעברית ברשימת השפות (101 שפות; המדידה ב-MTEB מראה שהוא עובד בעברית).
- **EmbeddingGemma** טוב קצת יותר אבל פי 2.5 בגודל וברישיון Gemma (תנאי שימוש, לא Apache).
- ציון 50 ב-MASSIVE נשמע נמוך, אבל שם יש 60 כוונות עם מעט דוגמאות וניסוחים חופשיים מאוד; אצלנו המודל רץ **רק אחרי** שהכללים, התיקון והדמיון נכשלו, ובוחר מתוך ~46 כישורים עם סף - כך שמה שקובע הוא כמה ניסוחים אחרים הוא מציל בלי "לגנוב". לכן חובה מדידה על הנתונים שלנו.

## הצעד הבא (סשן עם רשת ל-Hugging Face)
הסביבה `ozer-ishi-android` (רשת פתוחה, שמורה למאגר) מאפשרת הורדה; סשן Default לא (huggingface.co חסום, וסשן רץ לא עובר לסביבה עם רשת פתוחה).
1. **סט ניסוחים**: 5-10 ניסוחים שונים (לא שגיאות) לכל כישור ב-`Examples`, ועוד ~50 משפטים לא קשורים. לשמור כבדיקה (`app/src/test/resources`).
2. **מדידה ב-Python** (`pip install sentence-transformers model2vec`, הורדה ל-`scratchpad/dl`, `python -I`): לכל מודל - כמה ניסוחים מגיעים לכישור הנכון בסף שבו אף משפט לא קשור לא עובר; זמן קידוד למשפט.
3. **קיצוץ טוקנים**: לשמור רק טוקנים שמופיעים בדוגמאות, בשמות, ובקורפוס עברי קטן; לייצא ONNX int8 (או טבלת float16/int8 ל-potion); למדוד שוב שהציון לא ירד.
4. **בטלפון**: הטוקנייזר ב-Java (Unigram Viterbi על הקובץ `sentencepiece.bpe.model`/`tokenizer.json`) נבדק ב-JVM מול הטוקנייזר של Python על אותם משפטים; המודל עם ONNX Runtime שכבר באפליקציה; מדידת זמן על הטלפון של המשתמש.
5. המודל לא נשמר במאגר: יורד ב-CI עם SHA256 קבוע (כמו `tools/get-model.sh`), ונכנס ל-APK המלא ולקובץ המודלים שאפשר לייבא (ראו "גרסה קלה" ב-`backlog.md`).
