"""More teacher-written patterns (data v2): requests that mean nothing, bare app names, messages and items
with "ו" inside them, and three-part requests. Generic kinds, not test sentences; build_data still blocks
anything close to a test."""
import random
import gen
from gen import ch, pol, C, le

R = random.Random(29)

GREET = ["שלום", "היי", "הי", "הלו", "אהלן", "מה נשמע", "מה שלומך", "מה קורה", "תודה", "תודה רבה", "יופי",
         "מצוין", "בסדר", "אוקיי", "אוקי", "טוב", "נו", "כן", "לא", "אולי", "רגע", "שנייה", "חכה", "אה", "אממ",
         "הממ", "וואו", "סבבה", "ביי", "להתראות", "יאללה", "בטח", "נכון", "לא נכון", "מה", "למה", "איך", "מי",
         "די", "עזוב", "לא משנה", "שמע", "תקשיב", "אתה שומע", "אתה שם", "הלו הלו", "ניסיון", "בדיקה", "אחת שתיים",
         "שלום שלום", "תודה לך", "כל הכבוד", "מעולה", "נחמד", "לא חשוב", "סתם", "שכח מזה", "אין בעיה", "בסדר גמור"]
LONE = ["תפתח", "תפתחי", "תפתח את", "תשלח", "תשלחי", "תתקשר ל", "תוסיף", "תחפש", "תבדוק", "תגיד לי", "תראה לי",
        "אני רוצה", "אפשר", "תעשה", "תעשי", "תביא", "תן לי", "תני לי", "תשים", "תכתוב", "תרשום", "תזכיר לי",
        "שלח הודעה ל", "תפעיל את", "תעבור ל", "תסגור", "תמצא", "תקרא ל", "אני צריך", "תעזור לי", "איך עושים"]
SOUNDS = ["טק טק טק", "לה לה לה", "בלה בלה", "ההה", "הההה", "אאא", "אאאא", "שששש", "פפפ", "ממממ", "טה טה",
          "בום", "דינג דונג", "צ'יק צ'אק", "הו הו", "אחח", "אוף", "פשש", "קשש", "טרררר"]
POOL = ("חדשות מתכון מונית הזמנה פיצה טלוויזיה כדורגל משחק מניות בורסה סרט קולנוע מסעדה קפה עוגה שולחן כיסא "
        "ילדים חתול כלב גינה עץ ים חוף שמש גשם אוטו כביש ספר מחברת עט מורה כיתה שכן חבר משפחה חתונה מתנה "
        "יפה גדול קטן מהר לאט אתמול מחר הרבה קצת אולי תמיד אף פעם כמעט בדיוק אחר כך לפני אחרי שם פה זה "
        "אני אתה היא הוא אנחנו הם רוצה יכול צריך הולך בא אומר חושב יודע אוהב שונא לוקח נותן עושה שם").split()


def g_none_greet():
    t = ch(GREET)
    if R.random() < 0.25: t += ch(["?", "!", ".", "...", ","])
    return t, [C("none")]


def g_none_lone():
    t = ch(LONE)
    if R.random() < 0.2: t = ch(["אה ", "רגע ", "אממ ", ""]) + t
    return t, [C("none")]


def g_none_sound():
    t = ch(SOUNDS)
    if R.random() < 0.3: t = t.replace(" ", ", ")
    return t, [C("none")]


def g_none_salad():
    n = R.randint(2, 6)
    return " ".join(R.choice(POOL) for _ in range(n)), [C("none")]


def g_open_bare():
    a = ch(gen.APPS)
    t = ch([a, a, f"{a} בבקשה", f"אפליקציית {a}", f"את ה{a}" if not a[0].isascii() else f"את {a}", f"ה{a}" if not a[0].isascii() else a,
            f"{a} עכשיו", f"רגע, {a}"])
    return t, [C("open_app", app=a)]


MSGS_VAV = ["אני קונה ביצים וגבינה", "אני בדרך ואגיע עוד רבע שעה", "קניתי עגבניות ומלפפונים", "הילדים אכלו והלכו לישון",
            "אני יוצא מהעבודה ונוסע הביתה", "תביא את המפתחות ואת הארנק", "האוכל במקרר ויש גם עוגה",
            "אני בתחנה ומחכה לאוטובוס", "סיימתי את השיעור ואני חוזר", "תקנה שמן וסוכר בדרך", "הכל בסדר ואני אתקשר אחר כך"]
TASKS_VAV = ["לקנות ביצים וגבינה", "להוציא את הכביסה ולתלות אותה", "להתקשר לסבא ולסבתא", "לקחת את התיק ואת המפתחות",
             "לשטוף כלים ולנקות את המטבח", "לשלם חשמל ומים"]


def g_sms_vav():
    c, m = ch(gen.CONTACTS), ch(MSGS_VAV)
    if R.random() < 0.35:
        t = ch([f"תשלח בוואטסאפ {le(c)} ש{m}", f"וואטסאפ {le(c)} {m}"])
        return pol(t), [C("whatsapp", contact=c, message=m)]
    t = ch([f"תשלח {le(c)} ש{m}", f"שלח הודעה {le(c)} ש{m}", f"תכתוב {le(c)} ש{m}", f"תודיע {le(c)} ש{m}"])
    return pol(t), [C("sms", contact=c, message=m)]


def g_reminder_vav():
    task = ch(TASKS_VAV)
    p, a = gen.when()
    t = ch([f"תזכיר לי {p} {task}", f"תזכיר לי {task} {p}", f"תזכורת {p} {task}"])
    return pol(t), [C("reminder", task=task, **a)]


def g_shop_vav():
    a, b = R.sample(gen.ITEMS, 2)
    item = f"{a} ו{b}"
    t = ch([f"תוסיף {item} לרשימת הקניות", f"תוסיף לרשימת הקניות {item}", f"צריך לקנות {item}", f"תרשום ברשימת הקניות {item}"])
    return pol(t), [C("shopping_add", item=item)]


TOGGLES = [("flashlight", ["פנס", "את הפנס"]), ("wifi", ["וויפי", "את הוויפי", "את הוואיפיי"]),
           ("bluetooth", ["בלוטות'", "את הבלוטוס"])]


def g_toggles():
    """"הדלק פנס כבה וויפי" - two switches, with or without "ו" between them."""
    (f1, w1), (f2, w2) = R.sample(TOGGLES, 2)
    s1, s2 = ch(["on", "off"]), ch(["on", "off"])
    v = {"on": ["הדלק", "תדליק", "תפעיל", "הפעל"], "off": ["כבה", "תכבה", "תכבי", "תנתק"]}
    j = ch([" ", ", ", " ו", " וגם "])
    t = f"{ch(v[s1])} {ch(w1)}{j}{ch(v[s2])} {ch(w2)}"
    return t, [C(f1, state=s1), C(f2, state=s2)]


def bare(t):
    """A generated request without the polite words around it (for joining several)."""
    for p in sorted([x for x in gen.POLITE if x], key=len, reverse=True):
        if t.startswith(p): t = t[len(p):]; break
    for e in sorted([x for x in gen.POLITE_END if x], key=len, reverse=True):
        if t.endswith(e): t = t[:-len(e)]; break
    return t.strip()


def multi3():
    simple = [gen.g_flash, gen.g_volume, gen.g_timer, gen.g_alarm, gen.g_music, gen.g_sound, gen.g_open, gen.g_shopping,
              gen.g_call, gen.g_reminder]
    parts = [R.choice(simple)() for _ in range(3)]
    parts = [(bare(t), c) for t, c in parts]
    if len({p[1][0][0] for p in parts}) < 3: return None
    t = parts[0][0] + ch([", ", " ו"]) + parts[1][0] + ch([" ו", ", ", " וגם "]) + parts[2][0]
    return t.replace(" ו ו", " ו"), parts[0][1] + parts[1][1] + parts[2][1]


GENS2 = [(g_none_greet, 6), (g_none_lone, 4), (g_none_sound, 2), (g_none_salad, 3), (g_open_bare, 5),
         (g_sms_vav, 3), (g_reminder_vav, 2), (g_shop_vav, 2), (g_toggles, 3)]


def sample2():
    gens, w = zip(*GENS2)
    return R.choices(gens, weights=w)[0]()
