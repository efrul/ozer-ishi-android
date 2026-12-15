# קרדיט ותנאי שימוש

"עוזר" מבוסס על **"עוזר אישי"** של **יאיר דניאל** ([YairDaniel11/ozer-ishi-android](https://github.com/YairDaniel11/ozer-ishi-android)).
מה בדיוק הגיע ממנו מפורט ב-[README](README.md#המקור-עוזר-אישי-של-יאיר-דניאל), ובראש כל קובץ שהגיע ממנו יש שורת `// מקור:`.

## התנאים של יאיר דניאל
ב-15.12.2026 יאיר דניאל אישר בכתב לבנות על "עוזר אישי", בשני תנאים:
1. לתת לו קרדיט (בקובץ הזה, ב-README ובמסך "אודות" שבאפליקציה).
2. אסור לאחרים להעתיק או להפיץ את הקוד שהגיע מ"עוזר אישי" בלי רשות ממנו.

במאגר המקורי אין קובץ רישיון בכוונה, ולכן הזכויות בקוד שהגיע ממנו שמורות לו.

## המודל הזעיר (זיהוי כוונות, בענף הניסיון)
`ozer13/nlu/dictabert-tiny-massive/model.int8.onnx` (וקובצי הטוקנייזר שלידו), שנארז בגרסת הניסיון של העוזר:
- מבוסס על **DictaBERT-tiny** של Dicta ([dicta-il/dictabert-tiny](https://huggingface.co/dicta-il/dictabert-tiny)): Shaltiel Shmidman, Avi Shmidman, Moshe Koppel, "DictaBERT: A State-of-the-Art BERT Suite for Modern Hebrew", 2023 (arXiv 2308.16687). רישיון CC BY 4.0.
- אומן בחלקו על **MASSIVE 1.1** בעברית של Amazon ([AmazonScience/massive](https://huggingface.co/datasets/AmazonScience/massive)): FitzGerald ואחרים, "MASSIVE: A 1M-Example Multilingual Natural Language Understanding Dataset with 51 Typologically-Diverse Languages", 2022 (arXiv 2204.08582); MASSIVE מבוסס על SLURP (Bastianelli ואחרים, EMNLP 2020). רישיון CC BY 4.0. אף משפט מ-MASSIVE לא שמור במאגר.
- השינויים: כוונון לכוונות של העוזר, ייצוא ל-ONNX וכימות ל-int8. הפירוט המלא: [`MODEL-LICENSE.txt`](ozer13/nlu/dictabert-tiny-massive/MODEL-LICENSE.txt), שנארז גם ב-APK ליד המודל.

## מודל ההבנה (לא בתוך המאגר)
קובץ מודל ההבנה (`ozer13-llm.litertlm`) מבוסס על Gemma של Google, וחלים עליו תנאי השימוש של Gemma (Gemma Terms of Use).
