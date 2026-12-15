# קוד האימון והמדידה של מודל ההבנה (Gemma 3 270M)

כאן הקוד שבנה את הנתונים, אימן, ייצא ומדד את מודל ההבנה של העוזר, והתוצאות שלו.
הקוד באפליקציה עצמה (`LlmCalls.kt`, `LlmFallback.kt`, `LlmModel.kt`) נמצא ב-`ozer13/app`, והתיאור ב-`.claude/skills/ozer13/references/llm.md`.

## מה כאן

- `python/`: בניית הנתונים (`build_data.py`, המחוללים `gen.py` ו-`gen2.py`, והמרת הכוונות של המסווג לקריאות ב-`convert.py`),
  הפורמט (`tools.py`, `fmt.py`; `samples.py` - קריאה לדוגמה לכל פעולה, לבדיקת הניסוח מול הכללים), האימון (`train.py`),
  הייצוא לטלפון (`export.sh`), ההרצה של קובץ הטלפון (`lite_gen.py`, `lite_texts.py`) והמדידות (`evaluate.py`, `eval_locked_llm.py`).
- `python/bench/`: מבחן העוזר של המחקר (`bench.py`) והמדיניות של הצעה מול ביצוע (`policy.py`, `gate.py`, `allrows.py`).
- `python/measure/`: המדידה של 15.12 על הגרסה המשולבת, לבד ויחד: המסווג, Gemma v2 ו-DictaBERT-tiny.
- `python/eval/cx_labels.py`: התוויות של 30 הבקשות המורכבות (בקשות בדיקה שנכתבו בשבילה, לא מהיומן).
- `python/fixture/gen_fixture.py`: קובץ ההשוואה של הבדיקה `LlmCallsTest` באפליקציה.
- `results/`: התוצאות (`README.md` מסכם את המדידה של 15.12 על `218764e`; `measure_rulefixes.md` - על הגרסה עם תיקוני הכללים;
  `measure_massive_dicta.md` - המדידה המשותפת עם DictaBERT-tiny שאומן גם על MASSIVE;
  `runs/` - קבצי ההערכה והיומנים של האימון; `bench/` ו-`measure/` - הטבלאות).
- `python/measure/LlmProbe.java`: כלי הבדיקה שמריץ בקשות דרך המוח. שמות אנשי הקשר והאפליקציות בו הוחלפו בשמות כלליים, אז הוא לא ייתן בדיוק את הריצות שנשפטו.

## מה נשאר בחוץ, ולמה

- **המשקלים של המודל** (`model.safetensors` של כל ריצה, כ-1GB, וקובץ ה-`.litertlm` של 292MB): הם של Google לפי תנאי השימוש של Gemma,
  והם גדולים מדי למאגר. הם נשמרים בתיקיית הפרויקט (`ozer-llm/`), לא כאן.
- **היומן של 15.12 (146 הבקשות) והתוויות שלו** (`eval/log_labels.py`): אלה בקשות אישיות. `measure/logscore.py` ו-`logscore_dicta.py`
  כן כאן: הם שופטים כל בקשה לפי מספר השורה בלבד, בלי הטקסט.
- **הנתונים שנבנו** (`data*/train.jsonl`, `val.jsonl`) **והפלט לכל משפט** (`bench/out_*.jsonl`, `runs/pred_*.jsonl`): יש בהם משפטים של MASSIVE.
  לפי הכלל של המאגר, MASSIVE נכנס רק כספירות. אפשר לבנות אותם מחדש בסקריפטים.
- **DictaBERT-tiny**: המודל בענף `claude/dictabert-tiny` של המחקר (CC BY 4.0), לא כאן.
- **שינויי המדידה באפליקציה** (כיבוי המסווג, הזנת פלט קבוע של Gemma, החלפת ההסתברויות של המסווג): היו רק לצורך המדידה.

## שינויים בקוד לעומת מה שהריץ את r2

במחוללים היו שם של אדם, שם של אפליקציה ושלושה ניסוחים שבאו מהיומן, וב-`samples.py` מסלול לדוגמה מכתובת מהיומן.
כאן הם הוחלפו בערכים כלליים (`gen.py`, `samples.py`). בהמשך (15.12.2026) הוחלפו בשמות בדויים גם כתובת, שמות של מקומות ותחנות
וקוד של תחנה שבאו מהיומן, ברשימות של `gen.py` וב-`samples.py`, ב-`fixture/gen_fixture.py` ובקובץ הבדיקה שהוא יוצר
(`llm_canonical.json`), ומספר טלפון ב-`LlmProbe.java`. לכן נתונים שייבנו מחדש לא יהיו זהים בדיוק לנתונים של r2.

## מה הסקריפטים מצפים למצוא

הנתיבים כתובים בקוד, לפי הסשן שבו הם רצו:

- `/home/user/ozer-llm/`: התיקייה הזאת (`python/`), עם `data*/`, `runs/` ו-`bench/` לפלט.
- `/home/user/src/ozer-ishi-android/ozer13/nlu/data/`: הנתונים של המסווג והבדיקה הנעולה (במאגר).
- `/home/user/ext/massive/1.1/data/he-IL.jsonl`: MASSIVE 1.1 (CC BY 4.0, מ-Amazon); `/home/user/ext/tok/tokenizer_gemma3.model`: הטוקנייזר.
- `/home/user/work/probe/log_in.txt`: היומן, שורה לכל בקשה. `build_data.py` משתמש בו רק כדי **לחסום** אותו מהאימון; `evaluate.py` ו-`measure/` מודדים עליו.
  בלי הקובץ הזה ובלי `eval/log_labels.py`, המדידות על היומן לא ירוצו.
- `/mnt/project-files/ozer-complex-tests/complex_requests_v1.jsonl`: 30 הבקשות המורכבות (חסומות מהאימון).
- `/home/user/work/{rwt,cwt,probe2..5}/`: עותקי עבודה של המאגר ופלט של כלי הבדיקה (`CorpusEval`, `NluProbe`). `scripts/research/` של הסקיל צריך להיות בנתיב.
- סביבות: `train.py` ו-`evaluate.py` צריכים torch ו-transformers; `lite_gen.py` ו-`export.sh` צריכים LiteRT-LM ו-litert-torch (`/home/user/venv-lt`).

## חוקים

- הבדיקה הנעולה (`nlu/data/test_locked_v2.*`): לא מאמנים עליה, ומריצים אותה פעם אחת לכל גרסה של מודל (`eval_locked_llm.py` בודק SHA-256).
- מודל כבד אחד בכל פעם.
