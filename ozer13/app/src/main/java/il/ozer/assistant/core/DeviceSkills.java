package il.ozer.assistant.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** המכשיר: סוללה, פנס, צלצול, עוצמה, "נא לא להפריע", בהירות, מוזיקה, רשתות, מסך, מצלמה, הקלטה, מיקום, אפליקציות. */
final class DeviceSkills {
    private final Brain b;
    private final Env env;

    DeviceSkills(Brain b) {
        this.b = b;
        env = b.env;
    }

    private static final String OFF = ".*(כבה|תכבה|כבי|תכבי|לכבות|נתק|תנתק|סגור|תסגור|לסגור|בטל|תבטל|הפסק|תפסיק|צא מ).*|^(די|מספיק) .*";
    private static final String ON = ".*(הדלק|תדליק|הדליקי|תדליקי|הפעל|תפעיל|הפעילי|פתח|תפתח|חבר|תחבר|להדליק|להפעיל|הכנס|תכניס).*";

    // ---------- כלים שנבדקים לפני השעון והתזכורות (בתוך phoneTools) ----------

    Reply tools(String t, String raw) {
        Matcher m;
        Reply r;
        // מצלמה
        if (t.matches("^(הראה|תראה|הצג|תציג|פתח|תפתח)( לי)?( את)? (ה)?(תמונה|צילום) (ה)?אחרונ(ה|ו)$")) {
            String f = env.lastPhoto();
            if (f == null) return new Reply("עוד לא צילמתי תמונות. אפשר לומר \"צלם תמונה\".").icon("camera");
            return new Reply("פותח את התמונה האחרונה").icon("camera").act(Action.VIEW, null, f);
        }
        if (t.matches(".*(צילום מסך|צלם מסך|צלם את המסך|תצלם את המסך|תצלם מסך|צילום של המסך|סקרינשוט).*")) return screen("screenshot");
        if (t.matches("^(פתח|תפתח|פתחי|תפתחי|הפעל|תפעיל)( את)? (ה)?מצלמה( .*)?$") && !t.contains("סלפי")) {
            if (!env.camera()) return Reply.fail("במכשיר הזה אין מצלמה.").icon("camera");
            return new Reply("פותח את המצלמה").icon("camera").act(Action.CAMERA, null, "open");
        }
        if (!t.contains("מסך") && (t.matches("^(צלם|תצלם|צלמי|תצלמי|צילום)( .*)?$") || t.matches("^(סלפי|תמונה|תמונת סלפי|וידאו|סרטון)$")
                || t.matches("^(תעשה|עשה|תעשי|צור|תיצור|תצלם)( לי)? (תמונה|סלפי|תמונת סלפי|וידאו|סרטון)( .*)?$"))) {
            return photo(t);
        }
        // הקלטה קולית
        if (t.matches(".*(השמע|תשמיע|אשמיע|ישמיע|נשמיע|נגן|תנגן|השמיעי|תשמיעי|שמע|תשמע|הפעל את|תפעיל את)( לי)?( את)? (ה)?הקלטה( .*)?$")) {
            List<String[]> l = env.memos();
            if (l.isEmpty()) return new Reply("אין הקלטות עדיין. אפשר לומר \"תקליט\".").icon("record");
            return playReply(l.get(0));
        }
        if (t.matches("^((ה)?הקלטות( שלי)?|רשימת (ה)?הקלטות|אילו הקלטות יש|מה הקלטתי|תראה (לי )?(את )?ההקלטות|הצג (את )?ההקלטות)$")) return memoList();
        if (t.matches("^(עצור|תעצור|הפסק|תפסיק|סיים|תסיים|עצרי|סיימי)( את)? (ה)?הקלטה$")) {
            return new Reply("עוצר את ההקלטה").icon("record").act(Action.RECORD, null, "stop");
        }
        if (t.matches("^(עצור|תעצור|הפסק|תפסיק)( את)? (ה)?(השמעה|ניגון)$")) {
            return new Reply("ההשמעה נעצרה").icon("music").act(Action.PLAY, null, "");
        }
        if (t.matches("^(בוא |תתחיל |התחל |אני רוצה |אפשר )?(להקליט|נקליט)( .*)?$") || t.matches("^(תקליט|הקלט|תקליטי|הקליטי|התחל הקלטה|תתחיל הקלטה|הקלטה חדשה|הקלטה קולית|תעשה הקלטה|"
                + "תפעיל הקלטה|הפעל הקלטה|תפעיל מקליט|הפעל מקליט)( .*)?$")) {
            if (!env.granted(Env.MIC)) return Brain.needPerm("כדי להקליט צריך הרשאת מיקרופון.", raw, Env.MIC);
            Reply rec = new Reply("מקליט…", "record", "לעצירה: לחיצה על \"עצור הקלטה\" או על המיקרופון.");
            rec.speech = "";
            rec.act(Action.RECORD, null, "start").act(Action.RECORD, "עצור הקלטה", "stop", "stop");
            return rec;
        }
        // מיקום
        if (t.matches("^(איפה אני|איפה אנחנו|מה המיקום שלי|מה המיקום|המיקום שלי|באיזו עיר אני|באיזה עיר אני|באיזה מקום אני|איפה אני נמצא|איפה אני נמצאת|איפה אני עכשיו|באיזה רחוב אני|באיזה רחוב אנחנו|מה הכתובת שלי|באיזו כתובת אני)$")) {
            if (!env.granted(Env.LOCATION)) return Brain.needPerm("כדי לדעת איפה אתה צריך הרשאת מיקום.", raw, Env.LOCATION);
            Reply loc = new Reply("מחפש מיקום… (בחוץ זה מהיר יותר)").icon("location");
            loc.speech = "מחפש מיקום";
            loc.act(Action.LOCATE, null, null);
            return loc;
        }
        // אחסון
        if (t.matches(".*(כמה מקום|מקום פנוי|נפח פנוי|זיכרון פנוי|כמה זיכרון|אחסון פנוי|מצב האחסון|כמה אחסון|נשאר מקום|הזיכרון מלא).*")) {
            long[] s = env.storage();
            if (s == null) return Reply.fail("לא הצלחתי לקרוא את מצב האחסון.");
            int pct = s[1] > 0 ? (int) Math.round(s[0] * 100.0 / s[1]) : 0;
            Reply st = new Reply("אחסון פנוי", "storage", "מתוך " + Txt.size(s[1]) + " (" + pct + "%)");
            st.hero = Txt.size(s[0]);
            st.speech = "פנויים " + Txt.sizeSpoken(s[0]) + " מתוך " + Txt.sizeSpoken(s[1]);
            st.act(Action.SETTINGS, "הגדרות אחסון", "storage", "settings");
            return st;
        }
        // מצב לילה
        if (t.matches(".*(מצב לילה|השתקה בלילה|שקט בלילה|מצב שינה).*") && !t.matches("^(מה זה|מה זאת|מה פירוש).*")) return night(t);
        if ((r = b.plan.stopwatch(t)) != null) return r;
        // לוח ההעתקה
        if (t.matches("^(מה העתקתי|מה יש בלוח( ה)?העתקה|מה בלוח ההעתקה|(הקרא|תקריא|הראה|תראה)( לי)? (את )?מה שהעתקתי|מה ההעתקה האחרונה|מה הטקסט שהעתקתי)$")) {
            String c = env.clipboard();
            if (c == null || c.trim().isEmpty()) return new Reply("לוח ההעתקה ריק.").icon("copy");
            return new Reply("בלוח ההעתקה", "copy", c.trim()).act(Action.SHARE, "שתף", c.trim(), "share");
        }
        // תהילים
        if (t.matches("^(מה |איזה |אילו |מה ה|תגיד לי |)(ה)?(תהילים|תהלים)( .*)?$")
                || t.matches(".*(תהילים|תהלים) (יומי|היומי|להיום|של היום|לפי (ימי )?ה?(חודש|שבוע)|שבועי|לשבוע).*")) {
            return b.time.tehillim(t);
        }
        // גימטריה
        if ((m = Pattern.compile("^(כמה|מה)( זה)?( יוצא)? (ה)?(בגימטריה|בגמטריה|גימטריה|גמטריה)( של)?\\s+(.+)$").matcher(t)).find()) return b.know.gematria(m.group(7));
        if ((m = Pattern.compile("^(כמה|מה)( זה)?\\s+(.+?)\\s+(בגימטריה|בגמטריה)$").matcher(t)).find()) return b.know.gematria(m.group(3));
        if ((m = Pattern.compile("^(גימטריה|גמטריה)( של)?\\s+(.+)$").matcher(t)).find()) return b.know.gematria(m.group(3));
        // מילון
        if ((m = Pattern.compile("^(מה )?(ה)?(פירושה של|פירושו של|פירוש|המשמעות של|משמעות של|משמעות|ההגדרה של|הגדרה של)( ה)?(מילה|ביטוי|הביטוי|המילה)?\\s+(.+)$").matcher(t)).find()
                || (m = Pattern.compile("^(מה זה אומר|מה זאת אומרת|מה פירוש)()()()()\\s*(.+)$").matcher(t)).find()) {
            Reply d = b.know.dictionary(m.group(6));
            if (d != null) return d;
        }
        return null;
    }

    Reply photo(String t) {
        if (!env.camera()) return Reply.fail("במכשיר הזה אין מצלמה, ולכן אי אפשר לצלם.").icon("camera");
        boolean video = t.matches(".*(וידאו|וידיאו|סרטון).*");
        boolean front = t.matches(".*(סלפי|קדמית|את עצמי).*");
        Reply r = new Reply(video ? "פותח צילום וידאו" : front ? "פותח מצלמה קדמית" : "פותח את המצלמה לצילום").icon("camera");
        if (t.matches(".*בעוד .*שניות.*")) r.text += "\nלצילום מושהה אפשר להפעיל את הטיימר באפליקציית המצלמה.";
        r.speech = "";
        r.act(Action.CAMERA, null, video ? "video" : front ? "selfie" : "photo");
        return r;
    }

    Reply playReply(String[] memo) {
        Reply r = new Reply("משמיע הקלטה", "record", memo[0] + (memo.length > 2 && memo[2] != null ? " · " + Txt.secondsText(Long.parseLong(memo[2])) : ""));
        r.speech = "";
        r.act(Action.PLAY, null, memo[1]).act(Action.PLAY, "עצור", "", "stop").act(Action.PLAY, "השמע שוב", memo[1], "play");
        return r;
    }

    Reply memoList() {
        List<String[]> l = env.memos();
        if (l.isEmpty()) return new Reply("אין הקלטות עדיין. אפשר לומר \"תקליט\".").icon("record");
        Reply r = new Reply(l.size() == 1 ? "הקלטה אחת" : l.size() + " הקלטות", "record", "לחיצה על הקלטה משמיעה אותה.");
        int n = 0;
        for (String[] f : l) {
            if (n++ >= 8) break;
            r.choices.add(new Action(Action.PLAY, f[0], f[1]).icon("play"));
        }
        r.speech = r.title;
        return r;
    }

    Reply night(String t) {
        boolean off = t.matches(OFF);
        boolean on = !off && t.matches(ON);
        boolean active = "1".equals(env.pref("night", "0"));
        String from = hm(Reminders.intPref(env, "night_from", 23 * 60)), to = hm(Reminders.intPref(env, "night_to", 7 * 60));
        if (!on && !off) {
            return new Reply("מצב לילה", "moon", (active ? "פועל" : "כבוי") + ": שקט אוטומטי בין " + from + " ל-" + to
                    + ". את השעות משנים בהגדרות.").act(Action.SAY, active ? "כבה" : "הפעל", active ? "כבה מצב לילה" : "הפעל מצב לילה");
        }
        env.setPref("night", on ? "1" : "0");
        env.applyNight();
        if (!on) return new Reply("מצב לילה כבוי.").icon("moon");
        Reply r = new Reply("מצב לילה פועל", "moon", "הטלפון יושתק בין " + from + " ל-" + to + ". את השעות משנים בהגדרות.");
        if (!env.dndAccess()) {
            r.text += "\nצריך לאשר לעוזר גישה ל\"נא לא להפריע\" (פעם אחת).";
            r.act(Action.SETTINGS, "אישור גישה", "dnd_access", "open");
        }
        return r;
    }

    static String hm(int minutes) {
        return String.format(Locale.ROOT, "%d:%02d", (minutes / 60) % 24, minutes % 60);
    }

    // ---------- מכשיר (אחרי התזכורות, הפתקים והשאלות) ----------

    Reply controls(String t, String raw) {
        Reply r;
        // ניווט ומפה קודם: הם מעוגנים לפועל בתחילת המשפט, ובשם היעד יכולה להופיע כל מילה ("נווט לרחוב הפנס")
        if ((r = navDefault(t)) != null) return r;
        if ((r = navigate(t)) != null) return r;
        if ((r = mapSearch(t)) != null) return r;
        if (t.matches(".*(סוללה|בטריה|בטרייה|כמה טעינה|מצב הטעינה).*") && !t.matches(".*(הגדרות|חיסכון).*")) return battery();
        if (t.matches(".*(פנס|הפנס)( .*|$)")) return torch(!t.matches(OFF));
        if ((r = ringerAndDnd(t)) != null) return r;
        if ((r = volume(t)) != null) return r;
        if ((r = brightness(t)) != null) return r;
        if ((r = media(t)) != null) return r;
        if ((r = radios(t)) != null) return r;
        if ((r = screenActions(t)) != null) return r;
        if ((r = settings(t)) != null) return r;
        Matcher m = Pattern.compile("^(פתחי|תפתחי|פתח|תפתח|כנס ל|תיכנס ל|תכנס ל|היכנס ל|הפעל את|תפעיל את|הפעל|תפעיל|הרץ|תריץ)\\s*(את )?(אפליקציית |האפליקציה |אפליקציה |יישום |היישום )?(.+)$").matcher(t);
        if (m.find()) {
            Reply app = openApp(m.group(4), m.group(3) != null);
            if (app != null) return app;
        }
        return null;
    }

    Reply battery() {
        int[] bat = env.battery();
        if (bat == null) return Reply.fail("לא הצלחתי לקרוא את מצב הסוללה.");
        Reply r = new Reply("סוללה", "battery", bat[1] == 1 ? "בטעינה" : bat[0] <= 15 ? "כדאי לחבר למטען" : "לא בטעינה");
        r.hero = bat[0] + "%";
        r.speech = "הסוללה ב-" + bat[0] + " אחוז" + (bat[1] == 1 ? ", בטעינה" : "");
        if (bat[0] <= 20 && bat[1] != 1) r.act(Action.SETTINGS, "חיסכון בסוללה", "battery", "battery");
        return r;
    }

    Reply torch(boolean on) {
        String err = env.torch(on);
        if (err != null) {
            Env.App a = on ? findApp("פנס") : null;
            if (a != null) return new Reply("פותח את " + a.label).icon("flashlight").act(Action.OPEN_APP, null, a.pkg);
            return Reply.fail(err.startsWith("אין פנס")
                    ? "אין לי גישה לפנס במכשיר הזה. אפשר להדליק אותו מהתפריט המהיר של הטלפון." : err).icon("flashlight");
        }
        Reply r = new Reply(on ? "הפנס דולק" : "הפנס כבוי").icon("flashlight");
        if (on) r.act(Action.SAY, "כבה פנס", "כבה פנס", "flashlight");
        return r;
    }

    Reply ringerAndDnd(String t) {
        boolean dndWords = t.matches(".*(נא לא להפריע|לא להפריע|אל תפריע|השתק התראות|תשתיק התראות|השתק את ההתראות|תשתיק את ההתראות|בלי הפרעות).*");
        if (dndWords) {
            boolean off = t.matches(".*(כבה|תכבה|בטל|תבטל|הפסק|תפסיק|לכבות|לבטל|צא מ|החזר|תחזיר).*");
            boolean query = !off && t.matches("^(האם|מה מצב|מה עם)( .*)?$");
            if (query) return new Reply("\"נא לא להפריע\" " + (env.dndOn() ? "פועל" : "כבוי") + ".").icon("dnd");
            String err = env.dnd(!off);
            if ("access".equals(err)) {
                return Reply.fail("כדי להפעיל ולכבות את \"נא לא להפריע\" צריך לאשר לעוזר גישה (פעם אחת).").icon("dnd")
                        .act(Action.SETTINGS, "אישור גישה", "dnd_access", "open");
            }
            if (err != null) return Reply.fail(err).icon("dnd");
            Reply r = new Reply(off ? "\"נא לא להפריע\" כבוי" : "\"נא לא להפריע\" פועל").icon("dnd");
            if (!off) r.act(Action.SAY, "כבה", "כבה נא לא להפריע", "dnd");
            return r;
        }
        if (t.matches(".*(בטל|תבטל|הפסק|תפסיק|צא מ|לצאת מ)\\s*(את )?(ה)?(מצב שקט|השתקה|מצב רטט|רטט).*")
                || t.matches(".*(מצב רגיל|הפעל צלצול|תפעיל צלצול|החזר צלצול|תחזיר צלצול|תחזיר את הצלצול|הפעל את הצלצול|תפעיל את הצלצול).*")) {
            return ringer(2);
        }
        if (t.matches(".*(מצב רטט|רק רטט|תעביר לרטט|העבר לרטט|על רטט).*")) return ringer(1);
        if (t.matches(".*(מצב שקט|השתק את הטלפון|תשתיק את הטלפון|השתק את הצלצול|תשתיק את הצלצול)( .*|$)") || t.matches("^(השתק|תשתיק)$")) return ringer(0);
        return null;
    }

    Reply ringer(int mode) {
        String err = env.ringer(mode);
        if ("dnd".equals(err)) {
            return Reply.fail("כדי להשתיק צריך לאשר לעוזר גישה ל\"נא לא להפריע\" (פעם אחת).").icon("dnd")
                    .act(Action.SETTINGS, "אישור גישה", "dnd_access", "open");
        }
        if (err != null) return Reply.fail(err).icon("volume");
        Reply r = new Reply(mode == 0 ? "הטלפון במצב שקט" : mode == 1 ? "הטלפון במצב רטט" : "הצלצול הופעל").icon(mode == 2 ? "volume" : "dnd");
        if (mode != 2) r.act(Action.SAY, "החזר צלצול", "הפעל צלצול", "volume");
        return r;
    }

    private static String stream(String t) {
        if (t.contains("צלצול")) return "ring";
        if (t.contains("שעון") || t.contains("מעורר") || t.contains("התראות שעון")) return "alarm";
        return "music";
    }

    private static String streamName(String s) {
        return s.equals("ring") ? "עוצמת הצלצול" : s.equals("alarm") ? "עוצמת השעון המעורר" : "עוצמת הקול";
    }

    static int percent(String t) {
        Matcher m = Pattern.compile("(\\d{1,3})\\s*(%|אחוז)").matcher(t);
        if (m.find()) return Math.min(100, Integer.parseInt(m.group(1)));
        m = Pattern.compile("(?:^|\\s)(?:ל|על |ל-)?([א-ת]+(?: ו[א-ת]+)?) אחוז").matcher(t);
        if (m.find()) {
            HebNum.Num n = HebNum.parse(m.group(1).split(" "), 0);
            if (n != null) return Math.min(100, n.value);
        }
        if (t.matches(".*(חצי|באמצע).*")) return 50;
        return -1;
    }

    /** "הגבר את האש", "תנמיך את המזגן": הפועל של העוצמה, אבל על דבר שהוא לא קול - לא נוגעים בעוצמה (גם לא דרך המסווג). */
    static boolean notSound(String t) {
        return t.matches("^(הגבר|תגביר|הנמך|תנמיך|הרם|תרים|העלה|תעלה|הורד|תוריד|החלש|תחליש)( לי)?( קצת)? את (ה)?[א-ת]+.*")
                && !t.matches(".*(עוצמ|ווליום|וליום|קול|צלצול|רמקול|סאונד|שמע|מוזיקה|מדיה|שיר|רדיו|שיעור|פודקאסט|התראות|שעון|מעורר|שיחה|טלפון|מכשיר| זה( |$)).*");
    }

    Reply volume(String t) {
        boolean vol = t.matches(".*(עוצמ|ווליום|הקול|קול |צלצול|הרמקול).*") || t.matches(".*(הגבר|תגביר|הנמך|תנמיך|יותר חזק|יותר חלש|חזק יותר|חלש יותר).*");
        if (!vol || t.matches(".*(בהירות|תאורה|המסך).*")) return null;
        if (notSound(t)) return null;
        String s = stream(t);
        int pct;
        int set = percent(t);
        if (set >= 0 && t.matches(".*(עוצמ|ווליום|קול|צלצול).*")) pct = env.setVolume(s, set);
        else if (t.matches(".*(הכי חזק|עוצמה מקסימלית|עוצמה מלאה|למקסימום|מקסימום).*")) pct = env.volume(s, 2);
        else if (t.matches(".*(השתק את הקול|השתק את המוזיקה|השתק את המדיה|בלי קול|השתק קול|תשתיק את הקול).*")) pct = env.volume(s, -2);
        else if (t.matches(".*(הגבר|תגביר|הגבירי|תגבירי|יותר חזק|חזק יותר|תעלה את ה?(קול|עוצמה)|להגביר|תעלה עוצמה).*")) pct = env.volume(s, 1);
        else if (t.matches(".*(הנמך|תנמיך|הנמיכי|תנמיכי|יותר חלש|חלש יותר|תוריד את ה?(קול|עוצמה)|להנמיך|תוריד עוצמה).*")) pct = env.volume(s, -1);
        else if (t.matches(".*(מה|כמה|איזו|באיזו).*")) pct = env.volume(s, 0);
        else return null;
        if (pct < 0) return Reply.fail("לא הצלחתי לשנות את העוצמה.").icon("volume");
        Reply r = new Reply(streamName(s), pct == 0 ? "volume_off" : "volume", "");
        r.text = pct == 0 ? "מושתק" : "";
        r.hero = pct + "%";
        r.speech = streamName(s) + ": " + pct + " אחוז";
        r.act(Action.SAY, "חזק יותר", "הגבר את " + (s.equals("ring") ? "הצלצול" : "הקול"), "volume").act(Action.SAY, "חלש יותר", "הנמך את " + (s.equals("ring") ? "הצלצול" : "הקול"));
        return r;
    }

    Reply brightness(String t) {
        if (!t.matches(".*(בהירות|תאורת המסך|תאורת מסך|המסך יותר|מסך בהיר|מסך כהה).*")) return null;
        int cur = env.brightness(-1);
        int set = percent(t);
        if (set < 0) {
            if (t.matches(".*(מקסימום|מקסימלית|הכי חזק|הכי בהיר|מלאה).*")) set = 100;
            else if (t.matches(".*(מינימום|מינימלית|הכי חלש|הכי כהה).*")) set = 5;
            else if (t.matches(".*(הגבר|תגביר|יותר|העלה|תעלה|חזק|בהיר).*") && !t.matches(".*(פחות|כהה).*")) set = cur < 0 ? -1 : Math.min(100, cur + 20);
            else if (t.matches(".*(הנמך|תנמיך|פחות|הורד|תוריד|חלש|כהה).*")) set = cur < 0 ? -1 : Math.max(5, cur - 20);
        }
        if (set < 0) {
            if (cur < 0) return Reply.fail("לא הצלחתי לקרוא את הבהירות.").icon("brightness").act(Action.SETTINGS, "הגדרות תצוגה", "display", "settings");
            Reply q = new Reply("בהירות המסך", "brightness", "");
            q.hero = cur + "%";
            q.speech = "בהירות המסך: " + cur + " אחוז";
            return q.act(Action.SAY, "בהיר יותר", "הגבר בהירות", "brightness").act(Action.SAY, "כהה יותר", "הנמך בהירות");
        }
        int now = env.brightness(set);
        if (now == -2) {
            return Reply.fail("כדי לשנות את הבהירות צריך לאשר לעוזר \"שינוי הגדרות מערכת\" (פעם אחת).").icon("brightness")
                    .act(Action.SETTINGS, "אישור", "write_settings", "open");
        }
        if (now < 0) return Reply.fail("לא הצלחתי לשנות את הבהירות.").icon("brightness").act(Action.SETTINGS, "הגדרות תצוגה", "display", "settings");
        Reply r = new Reply("בהירות המסך", "brightness", "");
        r.hero = now + "%";
        r.speech = "הבהירות " + now + " אחוז";
        return r.act(Action.SAY, "בהיר יותר", "הגבר בהירות", "brightness").act(Action.SAY, "כהה יותר", "הנמך בהירות");
    }

    Reply media(String t) {
        String cmd = null;
        if (t.matches("^(מה מתנגן|איזה שיר (זה|מתנגן)|מה השיר הזה|מה שומעים|מה מושמע)( עכשיו)?$")) {
            String np = env.nowPlaying();
            if (np == null) return new Reply("לא מתנגן כלום כרגע (או שאין לעוזר גישה להתראות).").icon("music");
            return new Reply("מתנגן עכשיו", "music", np).act(Action.SAY, "עצור", "עצור את המוזיקה", "pause").act(Action.SAY, "הבא", "השיר הבא", "next");
        }
        if (t.matches("^(השיר|הרצועה|הפרק|השיעור)? ?(הבא|הבאה)$|^(תעביר|העבר|דלג|תדלג)( ל)?(שיר|רצועה)? ?(הבא|הבאה)?$|^(שיר|רצועה) (הבא|הבאה)$")
                || t.matches("^(תעביר|העבר|דלג|תדלג|החלף|תחליף)( שיר| רצועה| את השיר| את הרצועה| על השיר| לשיר| לרצועה)( הבא| הבאה| הזה| אחר)?$|^הבא בתור$|^שיר אחר$")) cmd = "next";
        else if (t.matches("^(השיר|הרצועה)? ?(הקודם|הקודמת)$|^(תחזיר|החזר|חזור)( ל)?(שיר|רצועה) (הקודם|הקודמת)$|^(שיר|רצועה) (הקודם|הקודמת)$")) cmd = "prev";
        else if (t.matches("^(עצור|תעצור|השהה|תשהה|הפסק|תפסיק|השתק|תשתיק|כבה|תכבה)( את)? (ה)?(מוזיקה|שיר|ניגון|נגינה|שיעור|פודקאסט|רדיו)$|^(השהה|תשהה|פאוז|השהיה)$")) cmd = "pause";
        else if (t.matches("^(נגן|תנגן|נגני|תנגני|המשך לנגן|תמשיך לנגן|הפעל|תפעיל|השמע|תשמיע)( לי)?( את)? ?(ה)?(מוזיקה|שיר|שירים|ניגון|נגינה|שיעור|פודקאסט)?$")
                && !t.matches("^(הפעל|תפעיל|השמע|תשמיע)$")) cmd = "play";
        if (cmd == null) return null;
        String err = env.media(cmd);
        if ("access".equals(err)) {
            return Reply.fail("כדי לשלוט במוזיקה צריך לאשר לעוזר גישה להתראות (פעם אחת).").icon("music")
                    .act(Action.SETTINGS, "אישור גישה", "notif_access", "open");
        }
        if (err != null) return Reply.fail(err).icon("music");
        String done = cmd.equals("next") ? "עובר לבא" : cmd.equals("prev") ? "חוזר לקודם" : cmd.equals("pause") ? "הנגינה הושהתה" : "מנגן";
        Reply r = new Reply(done).icon("music");
        r.speech = "";
        if (cmd.equals("pause")) r.act(Action.SAY, "המשך", "נגן", "play");
        else r.act(Action.SAY, "השהה", "השהה", "pause").act(Action.SAY, "הבא", "השיר הבא", "next");
        return r;
    }

    Reply radios(String t) {
        boolean wifi = t.matches("(?i).*(וויפי|ווייפיי|וייפיי|ויפי|וואי פיי|ווי פיי|וואיפיי|וייפי|wifi|wi-fi|אינטרנט אלחוטי|רשת אלחוטית).*");
        boolean bt = t.matches("(?i).*(בלוטות|בלוטוס|בלוטוט|bluetooth).*");
        boolean data = t.matches(".*(נתונים ניידים|נתוני גלישה|גלישה סלולרית|חבילת גלישה|הנתונים|דאטה|נתונים).*");
        // "טיסה" לבד היא מצב טיסה רק ליד פועל של הפעלה או כיבוי ("תזמין לי טיסה לפריז" - לא)
        boolean plane = t.matches(".*מצב (ה)?טיסה.*")
                || t.matches("^(הפעל|תפעיל|הדלק|תדליק|כבה|תכבה|שים|תשים|העבר|תעביר|עבור|תעבור|הגדרות)( את| על| ל| למצב)? ?(ה)?טיסה$");
        boolean hotspot = t.matches("(?i).*(נקודה חמה|נקודת גישה|הוטספוט|hotspot|שיתוף אינטרנט).*");
        boolean gps = t.matches("(?i).*(\\bgps\\b|ג'י פי אס|ג׳י פי אס|שירותי מיקום|המיקום של הטלפון).*");
        boolean nfc = t.matches("(?i).*(nfc|אן אף סי).*");
        if (!wifi && !bt && !data && !plane && !hotspot && !gps && !nfc) return null;
        if (t.matches("^(מה זה|מה זאת|מה פירוש).*")) return null;
        boolean off = t.matches(OFF), on = !off && t.matches(ON);
        boolean query = !on && !off && t.matches("^(האם|מה מצב|מה עם|מחובר|אני מחובר|באיזה|לאיזה|איזה)( .*)?$");
        if (wifi || bt) {
            String state = wifi ? env.wifi() : env.bluetooth();
            String name = wifi ? "ה-WiFi" : "הבלוטות׳";
            if (query && state != null) {
                String txt = state.startsWith("connected:") ? name + " מחובר ל" + state.substring(10)
                        : state.equals("on") ? name + " דלוק" : name + " כבוי";
                return new Reply(txt).icon(wifi ? "wifi" : "bluetooth").act(Action.SETTINGS, "הגדרות", wifi ? "wifi" : "bluetooth", "settings");
            }
            String msg = on || off ? "באנדרואיד 13 אפליקציות לא יכולות " + (on ? "להדליק" : "לכבות") + " את " + name
                    + " בעצמן - פתחתי את ההגדרות, נשאר ללחוץ." : "פותח את הגדרות " + name;
            Reply r = new Reply(msg).icon(wifi ? "wifi" : "bluetooth");
            r.act(Action.SETTINGS, null, wifi ? "internet" : "bluetooth");
            return r;
        }
        String key = data ? "data" : plane ? "airplane" : hotspot ? "hotspot" : gps ? "location" : "nfc";
        String name = data ? "הנתונים הניידים" : plane ? "מצב טיסה" : hotspot ? "הנקודה החמה" : gps ? "שירותי המיקום" : "NFC";
        return new Reply(on || off ? "אי אפשר לשנות את " + name + " מתוך אפליקציה - פתחתי את ההגדרות." : "פותח את הגדרות " + name)
                .icon(data ? "wifi" : gps ? "location" : "settings").act(Action.SETTINGS, null, key);
    }

    Reply screen(String action) {
        if (!env.screenService()) {
            return Reply.fail("בשביל זה צריך להפעיל את \"עוזר - קיצורים\" בהגדרות הנגישות (פעם אחת).").icon("accessibility")
                    .act(Action.SETTINGS, "להגדרות הנגישות", "accessibility", "open");
        }
        String done;
        switch (action) {
            case "screenshot": done = "מצלם את המסך"; break;
            case "back": done = "חוזר אחורה"; break;
            case "home": done = "למסך הבית"; break;
            case "recents": done = "האפליקציות האחרונות"; break;
            case "notifications": done = "פותח את ההתראות"; break;
            case "quick": done = "פותח את ההגדרות המהירות"; break;
            case "lock": done = "נועל את המסך"; break;
            case "power": done = "תפריט הכיבוי"; break;
            default: done = "מבצע";
        }
        Reply r = new Reply(done).icon(action.equals("screenshot") ? "screenshot" : "phone");
        r.speech = "";
        r.act(Action.SCREEN, null, action);
        return r;
    }

    Reply screenActions(String t) {
        if (t.matches("^(חזור|תחזור|חזרה|חזרי|לחזור)( אחורה| למסך הקודם| מסך אחד אחורה)?$|^אחורה$")) return screen("back");
        if (t.matches("^(למסך הבית|מסך הבית|מסך ראשי|למסך הראשי|הביתה במסך|תחזור למסך הבית|חזור למסך הבית|לך למסך הבית|דף הבית)$")) return screen("home");
        if (t.matches("^(האפליקציות האחרונות|אפליקציות אחרונות|הצג אפליקציות אחרונות|החלף אפליקציה|מעבר בין אפליקציות)$")) return screen("recents");
        if (t.matches("^(פתח|תפתח|הצג|תציג|הורד|תוריד)( את)? (מגירת |לוח |וילון )?(ה)?התראות$")) return screen("notifications");
        if (t.matches("^(פתח|תפתח|הצג|תציג)( את)? (ה)?(הגדרות המהירות|הגדרות מהירות|תפריט מהיר|התפריט המהיר)$")) return screen("quick");
        if (t.matches("^(נעל|תנעל|נעלי|כבה|תכבה)( את)? (ה)?(מסך|טלפון|מכשיר)$|^(נעילת מסך|נעל מסך)$") && !t.matches(".*(כבה|תכבה) (את )?(ה)?(טלפון|מכשיר)$")) return screen("lock");
        if (t.matches("^(כבה|תכבה|כיבוי|הפעל מחדש|תפעיל מחדש|אתחל|תאתחל)( את)? ?(ה)?(טלפון|מכשיר)?$|^תפריט (ה)?כיבוי$")) return screen("power");
        if (t.matches("^(מה כתוב|מה יש|תקריא|הקרא|תקרא)( לי)?( מה כתוב)? (על|ב)(ה)?מסך$|^(הקרא|תקריא|תקרא)( לי)? את (ה)?מסך$|^מה כתוב פה$")) {
            if (!env.screenService()) return screen("read");
            String txt = env.screenText();
            if (txt == null || txt.trim().isEmpty()) return new Reply("לא מצאתי טקסט על המסך.").icon("screenshot");
            Reply r = new Reply("על המסך", "screenshot", Txt.clip(txt.trim(), 3000));
            r.act(Action.COPY, "העתק", txt.trim(), "copy");
            return r;
        }
        return null;
    }

    // ---------- ניווט ומפות ----------

    private static final Pattern NAV = Pattern.compile("^(נווט|תנווט|נווטי|תנווטי|ניווט|פתח ניווט|תפתח ניווט|התחל ניווט|תתחיל ניווט|הפעל ניווט|תפעיל ניווט|תפעילי ניווט|תן לי ניווט"
            + "|קח אותי|תיקח אותי|איך מגיעים|איך אני מגיע|איך אני מגיעה|איך להגיע|הוראות הגעה|הוראות נסיעה"
            + "|מסלול|מסלול נסיעה|תן לי מסלול|הראה לי מסלול|תראה לי מסלול|הראה מסלול|תראה מסלול)(?= |$)\\s*(.*)$");
    /** מילת היחס לפני שם אפליקציה: "עם וייז", "במוביט", "באפליקציית OsmAnd". */
    private static final Pattern NAV_VIA = Pattern.compile("(?:^| )(?:באמצעות |באפליקציית |באפליקציה של |באפליקציה |ב-|ב |עם |דרך |ב)(?=\\S)");
    private static final Pattern NAV_MODE = Pattern.compile("(?:^| )(ברגל|בהליכה|הליכה|באופניים|באופנים|בתחבורה ציבורית|בתחבורה הציבורית"
            + "|בתחבורה|בתחב\"צ|באוטובוס|ברכבת|ברכב פרטי|ברכב|באוטו|במכונית|בנסיעה)(?= |$)");
    /** "מתל אביב לירושלים" - המוצא עד מילת היחס הראשונה (ל / אל / עד). */
    private static final Pattern NAV_FROM_TO = Pattern.compile("^(?:מן |מ-?)(.+?)\\s+(?:(?:אל|עד)\\s+|ל-?\\s*)(.+)$");
    private static final String HERE_WORDS = "המיקום שלי|המיקום הנוכחי|מיקומי|המקום שלי|המקום הנוכחי|כאן|פה|איפה שאני|איפה שאני נמצא|איפה שאני נמצאת";
    /** "לירושלים", ואחריו אולי "מהמיקום שלי" / "מהבית" (מוצא אחר אחרי היעד לא נתפס - "לרחוב מנחם בגין"). */
    private static final Pattern NAV_TO = Pattern.compile("^(?:(?:אל|עד)\\s+|ל-?\\s*)(.+?)(?:\\s+(?:מן |מ-?)(" + HERE_WORDS + "|הבית))?$");
    private static final String NAV_DAY = "(?:מחר|מחרתיים|היום|הערב|הלילה)(?: ב(?:בוקר|צהריים|צהרים|ערב|לילה))?";
    private static final Pattern NAV_WHEN_START = Pattern.compile("^" + NAV_DAY + " (?=\\S)");
    private static final Pattern NAV_WHEN_END = Pattern.compile(" " + NAV_DAY + "(?: (?:ב|עד |לפני )(?:שעה )?-?(?:\\d{1,2}(?::\\d\\d)?"
            + "|אחת|שתיים|שלוש|ארבע|חמש|שש|שבע|שמונה|תשע|עשר|אחת עשרה|שתים עשרה)(?: וחצי| ורבע)?(?: ב(?:בוקר|צהריים|צהרים|ערב|לילה))?)?$");
    /** "לחיפה לרחוב הנשיא": עיר ואחריה הרחוב שבה. */
    private static final Pattern NAV_CITY_STREET = Pattern.compile("^(.+?) ל(רחוב .+)$");
    private static final String HOME_WORDS = "^(הבית|בית|הביתה|הבית שלי|בית שלי)$";
    /** פועל שאחריו מותר יעד גם בלי ל': "ניווט ירושלים", "תנווט הכותל". */
    private static final String NAV_STRONG = "^(נווט|תנווט|נווטי|תנווטי|ניווט|פתח ניווט|תפתח ניווט|התחל ניווט|תתחיל ניווט|הפעל ניווט|תפעיל ניווט|תפעילי ניווט|תן לי ניווט|הוראות הגעה|הוראות נסיעה)$";
    /** לפני שם אפליקציה שמשמש כפועל: "תפתח וייז לחיפה", "תעשה וייז הביתה". */
    private static final String APP_VERB = "^(?:פתח|תפתח|פתחי|תפתחי|תעשה|עשה|תעשי|הפעל|תפעיל|הפעילי|תפעילי)(?: לי)?(?: את)?(?: אפליקציית| האפליקציה)? ";

    Reply navigate(String t) {
        String rest, verb = "", named = null;
        Matcher m = NAV.matcher(t);
        if (m.find()) {
            verb = m.group(1);
            rest = m.group(2);
        } else {
            // שם אפליקציה במקום הפועל: "וייז לחיפה", "תפתח את מוביט לתל אביב" ("תפתח וייז" לבד - פתיחת האפליקציה)
            String[] words = t.replaceFirst(APP_VERB, "").split(" ");
            rest = null;
            for (int n = Math.min(3, words.length - 1); n >= 1 && rest == null; n--) {
                String name = String.join(" ", java.util.Arrays.copyOfRange(words, 0, n));
                // רק שמות מוכרים (בלי לשאול את הטלפון על כל בקשה), ולא "גוגל" לבד
                String pkg = appNorm(name).matches("גוגל|google") ? null : NavApps.match(name, new ArrayList<>());
                String after = String.join(" ", java.util.Arrays.copyOfRange(words, n, words.length));
                if (pkg == null || !after.matches("^(ל|אל |עד |הביתה$|מ).*")
                        || after.matches("^(מה|מי|מתי|מאיפה|מאיזה|מאיזו|מדוע|מזה|מספר)( .*)?$")) continue;
                named = pkg;
                rest = after;
            }
            if (rest == null) return null;
        }
        List<Env.App> apps = env.navApps();
        rest = rest.replaceAll("(^| )(בבקשה|עכשיו|מיד|אותי|אותנו)(?= |$)", " ").trim().replaceFirst("^לי ", "");
        // "איך מגיעים מחר לחיפה", "לחיפה מחר בשמונה": היום והשעה הם לא חלק מהמוצא או מהיעד (ו"מחר" הוא לא "מ-חר")
        rest = NAV_WHEN_END.matcher(NAV_WHEN_START.matcher(rest).replaceFirst("")).replaceFirst("").trim();
        // שם אפליקציה, בכל מקום במשפט - רק אם זה באמת שם של אפליקציית ניווט ("לקניון בחולון" נשאר יעד)
        Matcher v = NAV_VIA.matcher(rest);
        search:
        while (v.find()) {
            String[] words = rest.substring(v.end()).split(" ");
            for (int n = Math.min(3, words.length); n >= 1; n--) {
                String name = String.join(" ", java.util.Arrays.copyOfRange(words, 0, n));
                String pkg = NavApps.match(name, apps);
                if (pkg != null) {
                    named = pkg;
                    rest = (rest.substring(0, v.start()) + " " + rest.substring(v.end() + name.length())).replaceAll("\\s+", " ").trim();
                    break search;
                }
            }
        }
        String mode = "";
        Matcher md = NAV_MODE.matcher(rest);
        if (md.find()) {
            String w = md.group(1);
            mode = w.matches("ברגל|בהליכה|הליכה") ? "w" : w.startsWith("באופנ") ? "b"
                    : w.matches("ברכב.*|באוטו|במכונית|בנסיעה") ? "d" : "transit";
            rest = (rest.substring(0, md.start()) + " " + rest.substring(md.end())).replaceAll("\\s+", " ").trim();
        }
        if (rest.isEmpty()) {
            // "נווט עם וייז", "פתח ניווט" - בלי יעד: פותחים את האפליקציה
            if (named == null && !verb.matches("(פתח|תפתח|התחל|תתחיל|הפעל|תפעיל|תפעילי) ניווט")) return null;
            Env.App a = named != null ? NavApps.installed(named, apps) : NavApps.choose(apps, null, env.pref(NavApps.PREF, ""), mode, false, false, false);
            if (a == null) {
                return named == null ? null : Reply.fail(NavApps.label(named, apps) + " לא מותקנת במכשיר.").icon("navigation");
            }
            return new Reply("פותח את " + a.label).icon("navigation").act(Action.OPEN_APP, null, a.pkg);
        }
        String from = "", to;
        if (rest.equals("הביתה")) {
            to = rest;
        } else if ((m = NAV_FROM_TO.matcher(rest)).find()) {
            from = m.group(1).trim();
            to = m.group(2).trim();
        } else if ((m = NAV_TO.matcher(rest)).find()) {
            to = m.group(1).trim();
            if (m.group(2) != null) from = m.group(2);
            // "ניווט לוד": ה-ל' היא חלק מהשם
            if (rest.startsWith("ל") && Places.coords(to) == null && Places.coords(rest) != null) to = rest;
        } else if (verb.matches(NAV_STRONG) && !rest.matches("^(מן |מ-?)(" + HERE_WORDS + "|הבית)$")) {
            to = rest; // "ניווט ירושלים"
        } else {
            return null;
        }
        if (from.matches("^(" + HERE_WORDS + ")$")) from = "";
        Matcher cs = NAV_CITY_STREET.matcher(to);
        if (cs.find() && Places.coords(cs.group(1)) != null) to = cs.group(2) + " " + cs.group(1);
        if (to.isEmpty() || to.matches("^(" + HERE_WORDS + ")$")) return null;
        String home = env.pref("home_address", "").trim();
        boolean toHome = to.matches(HOME_WORDS), fromHome = from.matches(HOME_WORDS);
        if ((toHome || fromHome) && home.isEmpty()) {
            return Reply.fail("לא הוגדרה כתובת בית. אפשר להגדיר בהגדרות.").icon("navigation").act(Action.OUR_SETTINGS, "הגדרות", "places", "settings");
        }
        String toShown = toHome ? "הבית - " + home : to, fromShown = fromHome ? "הבית" : from;
        if (toHome) to = home;
        if (fromHome) from = home;

        boolean hasFrom = !from.isEmpty();
        double[] toLL = toHome ? null : Places.coords(to), fromLL = hasFrom && !fromHome ? Places.coords(from) : null;
        Env.App app = NavApps.choose(apps, named, env.pref(NavApps.PREF, ""), mode, hasFrom, toLL != null, fromLL != null);
        String pkg = app == null ? "" : app.pkg;

        String modeName = "w".equals(mode) ? "ברגל" : "b".equals(mode) ? "באופניים" : "transit".equals(mode) ? "בתחבורה ציבורית" : "d".equals(mode) ? "ברכב" : "";
        StringBuilder body = new StringBuilder();
        if (hasFrom) body.append("מ: ").append(fromShown).append('\n');
        body.append("אל: ").append(toShown);
        if (!modeName.isEmpty()) body.append('\n').append(modeName);
        if (app != null) {
            body.append("\nנפתח ב").append(app.label.matches("^[A-Za-z].*") ? "-" : "").append(app.label).append('.');
            for (String s : NavApps.limits(pkg, app.label, mode, hasFrom, toLL != null, fromLL != null)) body.append('\n').append(s);
        } else {
            body.append("\nנפתחת אפליקציית הניווט.");
        }
        if (named != null && NavApps.installed(named, apps) == null) {
            body.append('\n').append(NavApps.label(named, apps)).append(" לא מותקנת במכשיר.");
        }
        Reply r = new Reply(toHome ? "ניווט הביתה" : hasFrom ? "מסלול" : "ניווט", "navigation", body.toString());
        r.speech = "פותח ניווט " + (toHome ? "הביתה" : (to.startsWith("ה") ? "אל " : "ל") + to) + (hasFrom ? " מ" + fromShown : "") + (modeName.isEmpty() ? "" : " " + modeName)
                + (app != null && apps.size() > 1 ? " ב" + NavApps.spoken(pkg, apps) : "");
        String tail = "|" + from + "|" + mode + "|";
        String ll = "|" + latLon(toLL) + "|" + latLon(fromLL);
        r.act(Action.NAVIGATE, null, to + tail + pkg + ll);
        // שאר אפליקציות הניווט שמותקנות - כפתורים, לבחירה אחרת הפעם
        int chips = 0;
        for (Env.App other : apps) {
            if (other.pkg.equals(pkg) || chips >= 3) continue;
            r.act(Action.NAVIGATE, other.label, to + tail + other.pkg + ll, "navigation");
            chips++;
        }
        return r;
    }

    private static String latLon(double[] ll) {
        return ll == null ? "" : String.format(Locale.ROOT, "%.5f,%.5f", ll[0], ll[1]);
    }

    private static final Pattern NAV_DEFAULT = Pattern.compile(
            "^(?:(?:מעכשיו|מהיום|מעתה|מכאן והלאה|תמיד) (?:תנווט|נווט|תנווטי|נווטי)|(?:תנווט|נווט|תנווטי|נווטי) תמיד)(?: רק)? (?:עם |באמצעות |דרך |ב-|ב)(.+)$"
            + "|^(?:קבע|תקבע|קבעי|תקבעי|הגדר|תגדיר|שים|תשים) (?:את )?(.+?) (?:כ|בתור )(?:אפליקציית (?:ה)?ניווט(?: (?:ה)?קבועה)?|ברירת (?:ה)?מחדל לניווט|אפליקציה לניווט)$");

    /** "מעכשיו תנווט עם וייז" / "תקבע את מוביט כאפליקציית ניווט" / "תנווט לפי הבקשה" / "באיזו אפליקציה אתה מנווט". */
    Reply navDefault(String t) {
        if (t.matches("^(תנווט|נווט|תנווטי|נווטי) (לפי הבקשה|אוטומטית|בלי אפליקציה קבועה)$"
                + "|^(בטל|תבטל|מחק|תמחק|הסר|תסיר) (את )?(ה)?אפליקציי?ת (ה)?ניווט (ה)?קבועה$")) {
            env.setPref(NavApps.PREF, null);
            return new Reply("ניווט לפי הבקשה", "navigation", "מעכשיו אבחר אפליקציה לפי הבקשה: Waze ברכב, Moovit בתחבורה ציבורית, "
                    + "מפות Google ברגל ובמסלול ממקום אחר (מה שמותקן).");
        }
        if (t.matches("^(מה|איזו|איזה) (ה)?אפליקציי?ת (ה)?ניווט( שלי| הקבועה)?$|^באיזו אפליקציה (אתה מנווט|את מנווטת|תנווט|תנווטי|מנווטים)$")) {
            List<Env.App> apps = env.navApps();
            Env.App d = NavApps.installed(env.pref(NavApps.PREF, ""), apps);
            StringBuilder sb = new StringBuilder(d != null ? "אפליקציית הניווט הקבועה: " + d.label + "." : "אין אפליקציה קבועה - אני בוחר לפי הבקשה.");
            if (!apps.isEmpty()) {
                sb.append("\nמותקנות: ");
                for (int i = 0; i < apps.size(); i++) sb.append(i > 0 ? ", " : "").append(apps.get(i).label);
            }
            sb.append("\nלשינוי: \"מעכשיו תנווט עם …\" או בהגדרות ← מקום וזמנים.");
            return new Reply("אפליקציית ניווט", "navigation", sb.toString());
        }
        Matcher m = NAV_DEFAULT.matcher(t);
        if (!m.find()) return null;
        String name = (m.group(1) != null ? m.group(1) : m.group(2)).trim();
        List<Env.App> apps = env.navApps();
        String pkg = NavApps.match(name, apps);
        if (pkg == null) return Reply.fail("לא מצאתי אפליקציית ניווט בשם \"" + name + "\".").icon("navigation");
        Env.App a = NavApps.installed(pkg, apps);
        if (a == null) return Reply.fail(NavApps.label(pkg, apps) + " לא מותקנת במכשיר.").icon("navigation");
        env.setPref(NavApps.PREF, a.pkg);
        Reply r = new Reply("אפליקציית ניווט", "navigation", "מעכשיו אנווט עם " + a.label
                + ". כשהיא לא יודעת לעשות משהו (למשל מסלול ממקום אחר) - אבחר אחרת ואגיד.");
        r.speech = "מעכשיו אנווט עם " + NavApps.spoken(a.pkg, apps);
        return r;
    }

    /** "איפה תחנת הדלק הקרובה", "חפש לי בית מרקחת קרוב". */
    private static final Pattern NEARBY = Pattern.compile("^(?:(?:איפה|היכן)(?: יש| נמצא| נמצאת| נמצאים| נמצאות)?|(?:חפש|תחפש|חפשי|תחפשי|מצא|תמצא|מצאי|תמצאי)(?: לי)?)"
            + "\\s+(?:את )?(.+?)\\s+(הכי קרוב|הכי קרובה|הכי קרובים|הכי קרובות|הקרוב|הקרובה|הקרובים|הקרובות|קרוב|קרובה|קרובים|קרובות)"
            + "(?: אליי| אלי| לכאן| לפה| לידי| מכאן| באזור| בסביבה)?$");
    /** "הראה את חיפה במפה", "תראה לי במפה את הכותל", "איפה זה טבריה במפה", "מפה של צפת". */
    private static final Pattern ON_MAP = Pattern.compile("^(?:(?:הראה|תראה|הצג|תציג|הראי|תראי)(?: לי)?(?: את)? (.+?) (?:במפה|על המפה|במפות)"
            + "|(?:הראה|תראה|הצג|תציג|הראי|תראי)(?: לי)? (?:במפה|על המפה|במפות)(?: את)? (.+)"
            + "|(?:איפה|היכן)(?: נמצא| נמצאת| נמצאים| זה)? (.+?) (?:במפה|על המפה)"
            + "|(?:(?:פתח|תפתח|הראה|תראה|הצג|תציג) )?(?:לי )?(?:את )?(?:ה)?מפה של (.+))$");

    Reply mapSearch(String t) {
        Matcher m = NEARBY.matcher(t);
        if (m.find()) {
            String what = m.group(1).trim();
            // "המניין הקרוב", "החג הקרוב" - לא מקום
            if (what.matches(".*(מניין|מנין|תפילה|שחרית|מנחה|ערבית|חג|שבת|תזכורת|אירוע|פגישה|ראש חודש|צום|שעה|זמן).*")) return null;
            // "התחנה הקרובה" -> "תחנה": שם התואר המיודע מעיד שה-ה' היא ה' הידיעה
            if (m.group(2).startsWith("ה") && what.startsWith("ה") && what.length() > 3) what = what.substring(1);
            Reply r = new Reply("חיפוש במפה", "location", what + " - קרוב למיקום שלך\nנפתחת המפה.");
            r.speech = "מחפש " + what + " קרוב אליך";
            r.act(Action.MAP, null, what + "|" + NavApps.mapApp(env.navApps(), env.pref(NavApps.PREF, "")));
            return r;
        }
        m = ON_MAP.matcher(t);
        if (!m.find()) return null;
        String place = null;
        for (int g = 1; g <= 4 && place == null; g++) place = m.group(g);
        place = place == null ? "" : place.trim();
        if (place.isEmpty()) return null;
        Reply r = new Reply("במפה", "location", place + "\nנפתחת המפה.");
        r.speech = "פותח את " + place + " במפה";
        r.act(Action.MAP, null, place + "|" + NavApps.mapApp(env.navApps(), env.pref(NavApps.PREF, "")));
        return r;
    }

    private static final String[][] PANELS = {
            {"וויפי|ווייפיי|וייפיי|wifi|רשת", "wifi"}, {"בלוטות|בלוטוס", "bluetooth"}, {"אינטרנט|נתונים|גלישה", "internet"},
            {"עוצמ|צלילים|צליל|קול", "sound"}, {"מיקום|gps", "location"}, {"נגישות", "accessibility"}, {"סוללה|בטריה", "battery"},
            {"תצוגה|מסך|בהירות", "display"}, {"התראות", "notifications"}, {"תאריך|שעה", "date"}, {"שפה|שפות|מקלדת", "language"},
            {"אחסון|זיכרון", "storage"}, {"הקראה|דיבור|טקסט לדיבור", "tts"}, {"אפליקציות ברירת מחדל|ברירת מחדל|עוזר דיגיטלי", "default_apps"},
            {"טיסה", "airplane"}, {"נקודה חמה|נקודת גישה", "hotspot"}, {"nfc", "nfc"}};

    Reply settings(String t) {
        Matcher m = Pattern.compile("^(פתח|תפתח|פתחי|תפתחי|כנס ל|תיכנס ל|תכנס ל|היכנס ל|הצג|תציג|לך ל)?\\s*(את )?(ה)?(הגדרות|הגדרת|הגדרה)( של| ה)?\\s*(.*)$").matcher(t);
        if (!m.find() || m.group(1) == null && !t.startsWith("הגדרות")) return null;
        String what = m.group(6).trim();
        if (what.matches("^(ה)?(עוזר|העוזר|שלך|האפליקציה הזו|שלך עוזר|האפליקציה)$")) {
            return new Reply("פותח את ההגדרות של העוזר").icon("settings").act(Action.OUR_SETTINGS, null, "");
        }
        if (what.isEmpty() || what.matches("^(ה)?(טלפון|מכשיר|מערכת|כלליות)$")) {
            return new Reply("פותח את ההגדרות").icon("settings").act(Action.SETTINGS, null, "main");
        }
        for (String[] p : PANELS) {
            if (what.matches("(?i).*(" + p[0] + ").*")) return new Reply("פותח את הגדרות " + what).icon("settings").act(Action.SETTINGS, null, p[1]);
        }
        return null;
    }

    // ---------- אפליקציות ----------

    private static final String[][] APP_ALIASES = {
            {"וואטסאפ", "whatsapp"}, {"ווטסאפ", "whatsapp"}, {"וואצאפ", "whatsapp"}, {"ווצאפ", "whatsapp"}, {"יוטיוב", "youtube"},
            {"כרום", "chrome"}, {"גוגל", "google"}, {"מפות", "maps"}, {"גוגל מפות", "maps"}, {"ווייז", "waze"}, {"וויז", "waze"}, {"וייז", "waze"},
            {"טלגרם", "telegram"}, {"גימייל", "gmail"}, {"ג'ימייל", "gmail"}, {"מייל", "gmail|email|mail"}, {"דואר", "gmail|email|mail"},
            {"פייסבוק", "facebook"}, {"אינסטגרם", "instagram"}, {"ספוטיפיי", "spotify"}, {"זום", "zoom"}, {"מוביט", "moovit"},
            {"גט", "gett"}, {"חנות", "play store"}, {"פליי", "play store"}, {"חנות אפליקציות", "play store"}, {"גלריה", "gallery|photos"},
            {"תמונות", "photos|gallery"}, {"מצלמה", "camera"}, {"שעון", "clock"}, {"מחשבון", "calculator"}, {"לוח שנה", "calendar"},
            {"יומן", "calendar"}, {"אנשי קשר", "contacts"}, {"הודעות", "messages|messaging"}, {"טלפון", "phone|dialer"},
            {"חייגן", "phone|dialer"}, {"רדיו", "radio|fm"}, {"מוזיקה", "music"}, {"קבצים", "files|file manager|my files"},
            {"מקליט", "recorder"}, {"הקלטות", "recorder"}, {"דפדפן", "browser|chrome"}, {"פנס", "flashlight|torch"},
            {"מזג אוויר", "weather"}, {"מתרגם", "translate"}, {"תרגום", "translate"}, {"פנגו", "pango"}, {"סלופארק", "cellopark"},
            {"ביט", "bit"}, {"פייבוקס", "paybox"}, {"מקדונלדס", "mcdonald"}};

    static String appNorm(String s) {
        return HebText.fold(s == null ? "" : s).toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N} ]", " ").replaceAll("\\s+", " ").trim();
    }

    static int appScore(String label, String q) {
        String l = appNorm(label);
        if (l.isEmpty() || q.isEmpty()) return 0;
        if (l.equals(q)) return 100;
        if (l.replace(" ", "").equals(q.replace(" ", ""))) return 95;
        if ((" " + l + " ").contains(" " + q + " ")) return 80 - Math.min(20, l.length() - q.length());
        if (q.length() >= 3 && l.startsWith(q)) return 70;
        if (q.length() >= 4 && Txt.editDistance(l, q) <= 1) return 60;
        return 0;
    }

    /** האפליקציה שהשם שלה הכי קרוב לבקשה, או null. */
    Env.App findApp(String name) {
        String q = appNorm(Brain.unquote(name));
        if (q.isEmpty()) return null;
        List<Env.App> apps = env.apps();
        Env.App best = null;
        int bestScore = 0;
        String[] tries = q.length() > 3 && q.charAt(0) == 'ה' ? new String[]{q, q.substring(1)} : new String[]{q};
        for (String x : tries) {
            for (Env.App a : apps) {
                int s = appScore(a.label, x);
                if (s > bestScore) {
                    bestScore = s;
                    best = a;
                }
            }
            for (String[] al : APP_ALIASES) {
                if (!appNorm(al[0]).equals(x)) continue;
                for (String en : al[1].split("\\|")) {
                    for (Env.App a : apps) {
                        int s = Math.max(appScore(a.label, en), a.pkg != null && a.pkg.toLowerCase(Locale.ROOT).contains(en.replace(" ", "")) ? 75 : 0) - 5;
                        if (s > bestScore) {
                            bestScore = s;
                            best = a;
                        }
                    }
                }
            }
        }
        return bestScore >= 60 ? best : null;
    }

    /** אפליקציה שהשם שלה (או הכינוי העברי שלה) הוא בדיוק מה שנאמר - לשם של אפליקציה שנאמר לבד ("מצלמה"). */
    Env.App findAppExact(String name) {
        String q = appNorm(Brain.unquote(name));
        if (q.length() < 2) return null;
        String bare = q.length() > 3 && q.charAt(0) == 'ה' ? q.substring(1) : q;
        boolean exact = false;
        for (Env.App a : env.apps()) if (a.label != null && (appNorm(a.label).equals(q) || appNorm(a.label).equals(bare))) exact = true;
        for (String[] al : APP_ALIASES) if (appNorm(al[0]).equals(q) || appNorm(al[0]).equals(bare)) exact = true;
        return exact ? findApp(name) : null;
    }

    Reply openApp(String name, boolean explicit) {
        String n = name.trim();
        if (n.matches("^(ה)?(הגדרות|הגדרות הטלפון|הגדרות המכשיר)$")) {
            return new Reply("פותח את ההגדרות").icon("settings").act(Action.SETTINGS, null, "main");
        }
        Env.App a = findApp(n);
        if (a == null) {
            if (!explicit) return null; // אולי זו בקשה אחרת (למשל ערך באנציקלופדיה)
            return Reply.fail("לא מצאתי אפליקציה בשם \"" + n + "\".").icon("apps");
        }
        return new Reply("פותח את " + a.label).icon("apps").act(Action.OPEN_APP, null, a.pkg);
    }

    // ---------- הגדרות הדיבור של העוזר ----------

    Reply voiceSettings(String t) {
        if (t.matches("^(תדבר|דבר|תדברי|דברי|תקריא|הקרא) (יותר )?(לאט|לאט יותר|יותר לאט|בקצב איטי)$|^(יותר לאט|לאט יותר)$")) return rate(-0.15f);
        if (t.matches("^(תדבר|דבר|תדברי|דברי|תקריא|הקרא) (יותר )?(מהר|מהר יותר|יותר מהר|בקצב מהיר)$|^(יותר מהר|מהר יותר)$")) return rate(0.15f);
        if (t.matches("^(קצב|דיבור|מהירות) (דיבור |הדיבור )?(רגיל|רגילה)$")) return rate(0);
        if (t.matches("^(תפסיק|הפסק|אל) (להקריא|לדבר|תקריא|תדבר)( תשובות| את התשובות)?$|^(בלי הקראה|בלי קול|מצב שקט לעוזר|אל תקריא תשובות)$")) {
            env.setPref("speak", "never");
            return new Reply("בסדר, לא אקריא תשובות. כדי לחזור: \"תקריא תשובות\" או בהגדרות.").icon("volume_off");
        }
        if (t.matches("^(תקריא|הקרא|תדבר|דבר) (תשובות|את התשובות|תמיד|בקול)$|^(הפעל הקראה|תפעיל הקראה|עם הקראה)$")) {
            env.setPref("speak", "always");
            return new Reply("בסדר, אקריא את התשובות.").icon("volume");
        }
        if (t.matches("^(תקריא|הקרא) (רק )?(כשאני מדבר|אחרי דיבור|רק כשמדברים)$")) {
            env.setPref("speak", "voice");
            return new Reply("בסדר, אקריא רק כשמדברים אליי.").icon("volume");
        }
        return null;
    }

    Reply rate(float delta) {
        float r;
        try {
            r = Float.parseFloat(env.pref("rate", "1.0"));
        } catch (NumberFormatException e) {
            r = 1f;
        }
        r = delta == 0 ? 1f : Math.max(0.5f, Math.min(2f, r + delta));
        env.setPref("rate", String.format(Locale.ROOT, "%.2f", r));
        String txt = delta < 0 ? "בסדר, אדבר לאט יותר." : delta > 0 ? "בסדר, אדבר מהר יותר." : "בסדר, קצב רגיל.";
        return new Reply(txt).icon("volume");
    }

    // ---------- מיקום ----------

    Reply located(double[] l) {
        if (l == null) {
            return Reply.fail("לא הצלחתי למצוא מיקום. כדאי לבדוק שהמיקום דלוק, ולנסות ליד חלון או בחוץ.").icon("location")
                    .act(Action.SETTINGS, "הגדרות מיקום", "location", "settings");
        }
        double[] near = Places.nearest(l[0], l[1]);
        int idx = (int) near[0];
        String city = Places.city(idx);
        long ageMin = (env.now().getTimeInMillis() - (long) l[3]) / 60000;
        String dist = near[1] < 1 ? "" : String.format(Locale.ROOT, " (%.0f ק\"מ)", near[1]);
        StringBuilder sb = new StringBuilder();
        sb.append(String.format(Locale.ROOT, "%.5f, %.5f · דיוק %d מ׳", l[0], l[1], Math.round(l[2])));
        if (near[1] >= 8) sb.append("\nהעיר הקרובה ברשימה: ").append(city).append(dist);
        if (ageMin > 2) sb.append("\nמיקום מלפני ").append(ageMin).append(" דקות");
        Reply r = new Reply("המיקום שלך", "location", sb.toString());
        r.hero = near[1] < 8 ? city : null;
        r.speech = near[1] < 8 ? "אתה ב" + city : "העיר הקרובה היא " + city + ", במרחק " + Math.round(near[1]) + " קילומטר";
        String link = String.format(Locale.ROOT, "https://maps.google.com/?q=%.5f,%.5f", l[0], l[1]);
        if (idx != Reminders.intPref(env, "city", 0)) r.act(Action.CITY, "זמני היום לפי " + city, String.valueOf(idx), "sun");
        r.act(Action.VIEW, "מפה", String.format(Locale.ROOT, "geo:%.6f,%.6f?q=%.6f,%.6f", l[0], l[1], l[0], l[1]), "navigation");
        r.act(Action.SHARE, "שתף מיקום", link, "share");
        return r;
    }
}
