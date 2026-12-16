package il.ozer.assistant.core;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * בקשה כפולה: "תדליק פנס ותזכיר לי בעוד עשר דקות לכבות אותו", "מה השעה וכמה סוללה נשארה". עד עכשיו המוח קרא
 * אותה כבקשה אחת, ושאר המשפט נכנס לפרטים ("אני מאחר ותתקשר לאמא" נשלח כהודעה). כאן חותכים אותה לחלקים,
 * ו-{@link Brain#compound} מריץ אותם לפי הסדר.
 *
 * חותכים רק לפני פועל מרשימה סגורה של פעולות לעוזר (או מילת שאלה), אחרי ו' החיבור, פסיק, נקודה, "ואז",
 * "ואחר כך", "וגם". לא לפני שם עצם ("חלב וביצים"), שם פועל ("ולהתקשר"), גוף ראשון ("ואגיע") או מילה אחרת
 * שמתחילה בת' ("תשעים ותשע", "לאבא ותמר", "ותתחילו בלעדיי").
 * מקור: האב-טיפוס של המחקר, scripts/research/compound_split.py (מצב verbs), שנמדד על corpus/compound.tsv.
 */
final class Compound {
    private Compound() {}

    private static final String IMP = "שלח|התקשר|חייג|הדלק|כבה|נווט|הפעל|קבע|רשום|הוסף|שים|פתח|עצור|הקרא|תן|הגבר|הנמך|העבר|נגן|צלם|מחק|ספר|"
            + "אמור|הזכר|כוון|הורד|נעל|ענה|בדוק|מצא|הראה";
    private static final String[] FUT = ("תשלח תתקשר תחייג תדליק תכבה תנווט תפעיל תקבע תרשום תוסיף תשים תפתח תעצור תקריא תיתן תתן תגביר תנמיך "
            + "תעביר תנגן תצלם תמחק תספר תגיד תאמר תזכיר תכוון תוריד תנעל תענה תבדוק תמצא תראה תעשה תכתוב תקרא תחפש "
            + "תבטל תעלה תכניס תסגור תשמור תחזיר תעדכן תעיר תשמיע תחבר תנתק תדלג תמשיך תציג תשתיק תפסיק תחשב תמיר "
            + "תסמן תעבור תוציא תשנה תכין תבחר תשתף תצור תתחבר תתנתק תנקה תאפס").split(" ");
    private static final String[][] STEM = {{"תרשום", "תרשמ"}, {"תכתוב", "תכתב"}, {"תעצור", "תעצר"}, {"תבדוק", "תבדק"}, {"תשמור", "תשמר"},
            {"תסגור", "תסגר"}, {"תתן", "תתנ"}, {"תיתן", "תיתנ"}};

    private static final Pattern CUT;
    /** חלק שמתחיל בטקסט חופשי (הודעה, פתק, תזכורת): מילת שאלה בהמשך היא כנראה חלק מהתוכן ("תשאל את אמא מה שלומה ומתי היא באה"). */
    private static final Pattern FREE_TEXT = Pattern.compile("^(שלח|תשלח|תשלחי|כתוב|תכתוב|רשום|תרשום|תזכיר|הזכר|תגיד|תאמר|תענה|ענה|תודיע|תשאל|שאל|וואטסאפ|סמס|פתק|הודעה)( |$)");
    /** "תגיד לי מה השעה ומה יש לי ביומן" - פנייה לעוזר, לא הודעה למישהו. */
    private static final Pattern TELL_ME = Pattern.compile("^(תגיד|תגידי|תאמר|תאמרי) לי ");
    private static final Pattern QUESTION = Pattern.compile("^(מה|כמה|מתי|איפה|האם)( |$)");
    /** הגדרה של פקודה או כלל ("כשאני אומר לילה טוב, תעביר לשקט ותכבה את הפנס") - הבקשה כולה נשמרת, לא נחתכת. */
    private static final Pattern DEFINITION = Pattern.compile("^(כש|אם |ברגע ש|כל פעם|בכל פעם|מעכשיו|כל יום|בכל יום|כל בוקר|בכל בוקר|כל ערב|תיצור פקודה|צור פקודה|תעשה ש|"
            + "מי שאני אומר|מה שאני אומר|חצי שעה אחרי|שעה אחרי|אחרי ש|לפני ש).*");

    static {
        Set<String> forms = new LinkedHashSet<>();
        for (String v : FUT) {
            String s = v;
            if (v.endsWith("ה")) s = v.substring(0, v.length() - 1);
            else for (String[] st : STEM) if (st[0].equals(v)) s = st[1];
            forms.add(v);
            forms.add(s + "י");
            forms.add(s + "ו");
        }
        List<String> sorted = new ArrayList<>(forms);
        sorted.sort((a, b) -> b.length() - a.length());
        String head = "(?:(?:" + String.join("|", sorted) + ")(?![א-ת])|(?:" + IMP + ")[יו]?(?![א-ת])|(?:מה|כמה|מתי|איפה|האם)(?![א-ת]))";
        CUT = Pattern.compile("[?.!]\\s+(?=" + head + ")|\\s*,\\s*(?=" + head + ")|\\s+(?:ואחר כך|ואחרי זה|אחר כך|ואז|וגם)\\s+(?=" + head + ")|\\s+ו(?=" + head + ")");
    }

    /** החלקים של הבקשה לפי הסדר. חלק אחד = הבקשה לא נחתכה. */
    static List<String> split(String raw) {
        List<String> out = new ArrayList<>();
        String s = raw == null ? "" : raw.trim();
        if (s.isEmpty()) return out;
        if (DEFINITION.matcher(Txt.normalize(s)).matches()) {
            out.add(s);
            return out;
        }
        Matcher m = CUT.matcher(s);
        int from = 0;
        while (m.find()) {
            String before = s.substring(from, m.start()).replaceAll("^[\\s,.?!;:]+|[\\s,.?!;:]+$", "");
            String after = s.substring(m.end());
            if (before.isEmpty()) continue;
            // מילת שאלה אחרי בקשה של טקסט חופשי נשארת בתוכן שלה
            String nb = Txt.normalize(before);
            if (QUESTION.matcher(after).find() && FREE_TEXT.matcher(nb).find() && !TELL_ME.matcher(nb).find()) continue;
            out.add(before);
            from = m.end();
        }
        String last = s.substring(from).replaceAll("^[\\s,.?!;:]+|[\\s,.?!;:]+$", "");
        if (!last.isEmpty()) out.add(last);
        return out;
    }
}
