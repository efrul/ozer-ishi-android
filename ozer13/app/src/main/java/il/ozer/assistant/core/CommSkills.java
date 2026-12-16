package il.ozer.assistant.core;

import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** אנשי קשר: חיוג, מספר, SMS, וואטסאפ, יומן שיחות, הודעות נכנסות, התראות, כינויים וחירום. */
final class CommSkills {
    private final Brain b;
    private final Env env;

    CommSkills(Brain b) {
        this.b = b;
        env = b.env;
    }

    private static final String CONTACTS_WHY = "כדי למצוא אנשי קשר צריך הרשאה לאנשי הקשר.";

    /** כינוי מההגדרות ("אמא" -> "רחל כהן"), או השם כפי שהוא. */
    String nick(String name) {
        String n = People.nickname(env, name);
        return n != null ? n : name;
    }

    /** האם יש איש קשר (או כינוי) בשם הזה. בלי הרשאה - לא. */
    boolean knows(String name) {
        try {
            if (name == null || name.trim().isEmpty() || !env.granted(Env.CONTACTS)) return false;
            return !People.find(env.contacts(), nick(name.trim()), 4).isEmpty();
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** אנשי קשר לפי שם. err[0] = תשובת שגיאה (אין הרשאה / לא נמצא). */
    List<People.Person> people(String name, String retry, Reply[] err) {
        if (!env.granted(Env.CONTACTS)) {
            err[0] = Brain.needPerm(CONTACTS_WHY, retry, Env.CONTACTS);
            return new ArrayList<>();
        }
        String mapped = nick(name);
        List<People.Person> p = People.find(env.contacts(), mapped, 4);
        if (p.isEmpty()) err[0] = Reply.fail("לא מצאתי איש קשר בשם \"" + mapped + "\".").icon("person");
        return p;
    }

    static boolean tie(List<People.Person> l) {
        return l.size() > 1 && l.get(0).score == l.get(1).score;
    }

    Reply choose(List<People.Person> list, String question, String prefix) {
        Reply r = new Reply(question).asking().icon("contacts");
        List<String> names = new ArrayList<>();
        for (People.Person p : list) {
            r.choice(p.name, prefix + p.name);
            names.add(p.name);
        }
        r.speech = question + " " + Txt.orList(names);
        return r;
    }

    private void remember(People.Person p) {
        b.lastPerson = p;
        b.lastCaller = null;
        b.lastSms = null;
    }

    // ---------- חיוג ומספר ----------

    Reply number(String name, String raw) {
        Reply[] err = {null};
        List<People.Person> list = people(name, raw, err);
        if (err[0] != null) return err[0];
        if (tie(list)) return choose(list, "למי התכוונת?", "מה המספר של ");
        People.Person p = list.get(0);
        remember(p);
        Reply r = new Reply(p.name, "person", Txt.join(p.numbers, "\n"));
        r.speech = "המספר של " + p.name + ": " + Txt.speakable(p.numbers.get(0));
        for (String n : p.numbers) r.act(Action.CALL, p.numbers.size() == 1 ? "התקשר" : "התקשר " + n, n, "call");
        r.act(Action.SAY, "הודעה", "שלח הודעה ל" + p.name + " ", "sms");
        r.act(Action.COPY, "העתק", p.numbers.get(0), "copy");
        return r;
    }

    Reply call(String name, String raw) {
        // "תתקשר ל-0501234567", "חייג אפס חמש אפס..." - מספר ישיר, תמיד עם אישור
        String direct = Brain.rawNumber(name);
        if (direct != null) {
            b.lastPerson = null;
            return askCall("מספר " + Txt.speakable(direct), direct);
        }
        // מד"א / משטרה / כיבוי אש - המספר ידוע גם בלי איש קשר (ועדיין עם אישור)
        String[] svc = service(name);
        if (svc != null && !knows(name)) {
            b.lastPerson = null;
            return askCall(svc[0], svc[1]);
        }
        Reply[] err = {null};
        List<People.Person> list = people(name, raw, err);
        if (err[0] != null) return err[0];
        if (tie(list)) return choose(list, "למי להתקשר?", "תתקשר ל");
        People.Person p = list.get(0);
        remember(p);
        if ("1".equals(env.pref("auto_call", "0")) && !p.loose) {
            // לפי ההגדרות: התאמה אחת ברורה -> חיוג מיד, בלי שאלת אישור. שם שרק דומה למה שנאמר - שואלים.
            return new Reply("מתקשר ל" + p.name, "call", p.numbers.get(0)).act(Action.CALL, null, p.numbers.get(0));
        }
        return askCall(p.name, p.numbers.get(0));
    }

    /** שירותי החירום: {שם, מספר}, או null. */
    static String[] service(String name) {
        String n = name == null ? "" : name.trim().replaceFirst("^ה", "");
        if (n.matches("^(מד\"א|מדא|מגן דוד אדום|מגן דוד|אמבולנס)( 101)?$")) return new String[]{"מד\"א (101)", "101"};
        if (n.matches("^(משטרה|משטרת ישראל)( 100)?$")) return new String[]{"המשטרה (100)", "100"};
        if (n.matches("^(כיבוי אש|מכבי אש|מכבי האש|כבאות|כבאים|כיבוי והצלה)( 102)?$")) return new String[]{"כיבוי אש (102)", "102"};
        return null;
    }

    Reply askCall(String name, String number) {
        b.pendingCall = number;
        b.pendingCallName = name;
        Reply r = new Reply("להתקשר ל" + name + "?", "call", number).asking();
        r.speech = "להתקשר ל" + name + "?";
        // המספר נשמר בכפתור: לחיצה עליו גם מאוחר יותר עדיין מחייגת
        r.act(Action.CONFIRM, "התקשר", number, "call").act(Action.CANCEL, "ביטול", null, "close");
        return r;
    }

    // ---------- SMS ו-וואטסאפ ----------

    /** נמען וגוף הודעה מתוך "אבא שאני מאחר" / "0501234567 שאני מאחר". */
    private static final class Msg {
        String name, number, body;
        Reply reply;   // שגיאה, שאלה או בחירה
    }

    private static final String FILLER = "^(הודעה|תכתוב|תכתבי|כתוב|תגיד|תגידי|ותגיד|ותכתוב|ותגידי|לו|לה|להם|ש)$";

    private static String body(List<String> words) {
        List<String> b = new ArrayList<>(words);
        while (!b.isEmpty() && b.get(0).matches(FILLER)) b.remove(0);
        if (!b.isEmpty()) b.set(0, Txt.dropShin(b.get(0)));
        return Txt.join(b, " ").trim();
    }

    private Msg target(String rest, String raw, String verb) {
        Msg m = new Msg();
        String[] w = rest.trim().split("\\s+");
        if (w.length < 2) {
            if (rest.trim().isEmpty()) {
                b.expect(verb + "ל%s", "name");
                m.reply = new Reply("למי לשלוח? למשל: \"" + verb + "לאבא שאני מאחר\".").asking().icon("sms");
                return m;
            }
            b.expect(verb + "ל" + rest.trim() + " %s", "text");
            m.reply = new Reply("מה לכתוב בהודעה? למשל: \"" + verb + "לאבא שאני מאחר\".").asking().icon("sms");
            return m;
        }
        HebNum.Digits dg = HebNum.digits(w, 0);
        if (dg != null && dg.digits.replace("+", "").length() >= 7 && dg.words < w.length) {
            m.number = dg.digits;
            m.name = dg.digits;
            m.body = body(Arrays.asList(w).subList(dg.words, w.length));
            if (m.body.isEmpty()) m.reply = new Reply("מה לכתוב בהודעה?").asking();
            return m;
        }
        if (!env.granted(Env.CONTACTS)) {
            m.reply = Brain.needPerm(CONTACTS_WHY, raw, Env.CONTACTS);
            return m;
        }
        // שם איש הקשר: 1-3 המילים הראשונות - הצירוף עם ההתאמה הטובה ביותר (כינוי מההגדרות קודם)
        List<Env.Contact> all = env.contacts();
        List<People.Person> best = null;
        int bestK = 0;
        for (int k = Math.min(3, w.length - 1); k >= 1; k--) {
            String who = Txt.join(Arrays.asList(w).subList(0, k), " ");
            String mapped = nick(who);
            List<People.Person> p = People.find(all, mapped, 4);
            if (!p.isEmpty() && !mapped.equals(who)) {
                best = p;
                bestK = k;
                break;
            }
            if (p.isEmpty()) continue;
            if (best == null || p.get(0).score > best.get(0).score) {
                best = p;
                bestK = k;
            }
        }
        if (best == null) {
            m.reply = Reply.fail("לא מצאתי איש קשר בשם \"" + w[0] + "\".").icon("person");
            return m;
        }
        m.body = body(Arrays.asList(w).subList(bestK, w.length));
        if (m.body.isEmpty()) {
            b.expect(verb + "ל" + rest.trim() + " %s", "text");
            m.reply = new Reply("מה לכתוב בהודעה?").asking().icon("sms");
            return m;
        }
        if (tie(best)) {
            Reply r = new Reply("למי לשלוח?").asking().icon("contacts");
            for (People.Person p : best) r.choice(p.name, verb + "ל" + p.name + " " + m.body);
            m.reply = r;
            return m;
        }
        People.Person p = best.get(0);
        m.name = p.name;
        m.number = p.numbers.get(0);
        remember(p);
        return m;
    }

    Reply sms(String rest, String raw) {
        Msg m = target(rest, raw, "שלח הודעה ");
        if (m.reply != null) return m.reply;
        return askSms(m.number, m.name, m.body);
    }

    Reply askSms(String number, String name, String text) {
        b.pendingSmsNumber = number;
        b.pendingSmsName = name;
        b.pendingSmsText = text;
        Reply r = new Reply("לשלוח ל" + name + "?", "sms", text).asking();
        r.speech = "לשלוח ל" + name + ": " + text + "?";
        r.act(Action.CONFIRM, "שלח", null, "send").act(Action.CANCEL, "ביטול", null, "close");
        return r;
    }

    /** "וגם לאמא" כשהודעה מחכה לאישור: מוסיפים נמען, ושואלים שוב על כולם. null = לא נמצא איש קשר אחד ברור. */
    Reply addRecipient(String name) {
        if (!env.granted(Env.CONTACTS)) return null;
        List<People.Person> p = People.find(env.contacts(), nick(name.trim()), 4);
        if (p.isEmpty() || tie(p) || p.get(0).numbers.isEmpty()) return null;
        String num = p.get(0).numbers.get(0);
        if (!num.equals(b.pendingSmsNumber)) {
            boolean has = false;
            for (String[] x : b.pendingSmsMore) if (x[0].equals(num)) has = true;
            if (!has) b.pendingSmsMore.add(new String[]{num, p.get(0).name});
        }
        List<String> names = new ArrayList<>();
        names.add(b.pendingSmsName);
        for (String[] x : b.pendingSmsMore) names.add(x[1]);
        Reply r = new Reply("לשלוח " + Txt.toList(names) + "?", "sms", b.pendingSmsText).asking();
        r.speech = "לשלוח " + Txt.toList(names) + ": " + b.pendingSmsText + "?";
        r.act(Action.CONFIRM, "שלח", null, "send").act(Action.CANCEL, "ביטול", null, "close");
        return r;
    }

    Reply whatsapp(String rest, String raw) {
        Msg m = target(rest, raw, "שלח בוואטסאפ ");
        if (m.reply != null) return m.reply;
        String phone = m.number.replaceAll("[^0-9+]", "");
        if (phone.startsWith("+")) phone = phone.substring(1);
        else if (phone.startsWith("0")) phone = "972" + phone.substring(1);
        String url;
        try {
            url = "whatsapp://send?phone=" + phone + "&text=" + URLEncoder.encode(m.body, "UTF-8").replace("+", "%20");
        } catch (UnsupportedEncodingException e) {
            return Reply.fail("לא הצלחתי להכין את ההודעה.");
        }
        Reply r = new Reply("וואטסאפ ל" + m.name, "sms", m.body + "\n\nנפתח וואטסאפ עם ההודעה - נשאר רק ללחוץ על שליחה.");
        r.speech = "פותח את וואטסאפ עם ההודעה ל" + m.name;
        r.act(Action.VIEW, null, url);
        return r;
    }

    // ---------- שיחות, הודעות, התראות, אנשי קשר ----------

    Reply tools(String t, String raw) {
        Matcher m;
        if (t.matches(".*(שיחות שלא נענו|שיחה שלא נענתה|שיחות שפספסתי|שיחה שפספסתי|פספסתי שיחה|שיחות שהחמצתי|מי חיפש אותי|שיחות שלא עניתי).*")) {
            return calls(true);
        }
        if (t.matches(".*(מי התקשר|מי יתקשר|מה התקשר|מי היתקשר|מי צלצל|מי התקשרה|שיחות אחרונות|השיחות האחרונות|יומן השיחות|יומן שיחות|השיחה האחרונה|רשימת השיחות).*")) {
            return calls(false);
        }
        if (t.matches("^(תחזור|חזור|תחזרי|חזרי|תתקשר|התקשר|חייג|תחייג) (אליו|אליה|בחזרה|למי שהתקשר|לשיחה האחרונה|לשיחה שפספסתי)( בחזרה)?$")
                && (b.lastCaller != null || !t.contains("אלי") || b.lastPerson == null)) {
            return callBack();
        }
        // של מי המספר? "מי זה 0501234567"
        if ((m = Pattern.compile("^(של מי|למי שייך|מי זה|מי זאת|מי בעל)( ה)?( המספר| מספר| הטלפון)?\\s+(.+)$").matcher(t)).find()) {
            String num = Brain.rawNumber(m.group(4));
            if (num != null && num.length() >= 7) return whose(num, raw);
        }
        // הודעות נכנסות
        if ((m = Pattern.compile("^(מה|מה הוא|מה היא) (כתב|כתבה|שלח|שלחה|רשם) לי\\s+(.+)$").matcher(t)).find()) return inbox(m.group(3), false, raw);
        if ((m = Pattern.compile("^(מה|מה ש)?(.+?) (כתב|כתבה|שלח|שלחה|כתבו|שלחו) לי( בוואטסאפ| בווטסאפ| בסמס| בהודעה)?$").matcher(t)).find()) {
            return inbox(m.group(2), false, raw);
        }
        if ((m = Pattern.compile("^(הקרא |תקריא |הראה |תראה |הצג |תציג )?(לי )?(את )?(ה)?(הודעות|הודעה|סמס|מסרונים)( האחרונות| האחרונה)? (מ-|של |מאת |מ)\\s*(.+)$").matcher(t)).find()
                && !t.matches(".*(שלח|תשלח).*")) {
            return inbox(m.group(8), false, raw);
        }
        if (t.matches(".*(הודעות חדשות|הודעה חדשה|הודעות שלא קראתי|הודעות שלא נקראו|יש לי הודעות|יש הודעות|קיבלתי הודעה|קיבלתי הודעות|הגיעה הודעה|הגיעו הודעות).*")) {
            return inbox(null, true, raw);
        }
        if (t.matches("^(הקרא |תקריא |הראה |תראה |הצג |תציג |מה )?(לי )?(את )?(ה)?(הודעות|הודעה|מסרונים|סמסים)(( ה| )(אחרונות|אחרונה))?( שלי)?$")) {
            return inbox(null, false, raw);
        }
        // התראות (וואטסאפ, מיילים...) דרך גישה להתראות
        // "קבע התראה לשבע" / "תמחק את ההתראה" - בקשה לקבוע או למחוק, לא לקרוא את ההתראות
        if (t.matches(".*(התראות|התראה|נוטיפיקציות).*") && !t.matches(".*(השתק|תשתיק|כבה|תכבה|בטל|תבטל|הפעל|תפעיל|הגדרות|פתח|תפתח|שעון|שעונים).*")
                && !t.matches("^(קבע|תקבע|שים|תשים|כוון|תכוון|צור|תיצור|הוסף|תוסיף|הגדר|תגדיר|עשה|תעשה|תן|מחק|תמחק|הסר|תסיר|שלח|תשלח|תזכיר|הזכר|שנה|תשנה|עדכן|תעדכן)( לי)? .*")) {
            return notifications(null);
        }
        if (t.matches(".*(מה חדש בוואטסאפ|הודעות וואטסאפ|הודעות בוואטסאפ|וואטסאפ חדש|הודעות ווטסאפ).*")) return notifications("וואטסאפ");
        // איש קשר חדש
        if (t.matches("^(שמור|תשמור|שמרי|תשמרי|הוסף|תוסיף|הוסיפי|תוסיפי|צור|תיצור) (את )?(ה)?(מספר|איש קשר|איש הקשר|כאיש קשר|לאנשי הקשר|לאנשי קשר).*")
                || t.matches(".*(איש קשר חדש).*")) {
            return addContact(t);
        }
        return null;
    }

    static String typeName(int type) {
        switch (type) {
            case Env.Call.IN: return "נכנסת";
            case Env.Call.OUT: return "יוצאת";
            case Env.Call.MISSED: return "לא נענתה";
            case Env.Call.REJECTED: return "נדחתה";
            default: return "שיחה";
        }
    }

    Reply calls(boolean missed) {
        String retry = missed ? "שיחות שלא נענו" : "מי התקשר";
        if (!env.granted(Env.CALLLOG)) return Brain.needPerm("כדי לדעת מי התקשר צריך הרשאה ליומן השיחות.", retry, Env.CALLLOG);
        List<Env.Call> all = env.calls(40), l = new ArrayList<>();
        for (Env.Call c : all) {
            if (missed && c.type != Env.Call.MISSED) continue;
            l.add(c);
            if (l.size() >= 6) break;
        }
        if (l.isEmpty()) return new Reply(missed ? "אין שיחות שלא נענו." : "יומן השיחות ריק.").icon("call");
        Calendar now = env.now();
        StringBuilder sb = new StringBuilder(), sp = new StringBuilder();
        for (int i = 0; i < l.size(); i++) {
            Env.Call c = l.get(i);
            sb.append("• ").append(c.who()).append(" - ").append(missed ? "" : typeName(c.type) + ", ").append(Txt.ago(c.time, now)).append('\n');
            if (i < 3) sp.append(c.who()).append(", ").append(Txt.ago(c.time, now)).append(". ");
        }
        // "תחזור אליו" = השיחה הנכנסת/שלא נענתה האחרונה
        b.lastCaller = null;
        b.lastPerson = null;
        for (Env.Call c : l) {
            if (c.type != Env.Call.OUT) {
                b.lastCaller = c;
                b.lastSource = "call";
                break;
            }
        }
        Reply r = new Reply(missed ? "שיחות שלא נענו" : "שיחות אחרונות", "call", sb.toString().trim());
        r.speech = r.title + ": " + sp;
        if (b.lastCaller != null && b.lastCaller.number != null && !b.lastCaller.number.isEmpty()) {
            r.act(Action.CALL, "חזור ל" + b.lastCaller.who(), b.lastCaller.number, "call");
        }
        return r;
    }

    Reply callBack() {
        if (b.lastCaller == null) {
            if (!env.granted(Env.CALLLOG)) {
                return Brain.needPerm("כדי לחזור למי שהתקשר צריך הרשאה ליומן השיחות.", "תחזור אליו", Env.CALLLOG);
            }
            for (Env.Call c : env.calls(10)) {
                if (c.type != Env.Call.OUT) {
                    b.lastCaller = c;
                    break;
                }
            }
        }
        if (b.lastCaller == null) return new Reply("אין שיחה נכנסת ביומן.").icon("call");
        if (b.lastCaller.number == null || b.lastCaller.number.isEmpty()) return new Reply("השיחה האחרונה הייתה ממספר חסוי.").icon("call");
        if ("1".equals(env.pref("auto_call", "0"))) {
            return new Reply("מתקשר ל" + b.lastCaller.who(), "call", b.lastCaller.number).act(Action.CALL, null, b.lastCaller.number);
        }
        return askCall(b.lastCaller.who(), b.lastCaller.number);
    }

    static String tail(String num) {
        String d = num == null ? "" : num.replaceAll("[^0-9]", "");
        return d.length() > 9 ? d.substring(d.length() - 9) : d;
    }

    Reply whose(String num, String raw) {
        if (!env.granted(Env.CONTACTS)) return Brain.needPerm(CONTACTS_WHY, raw, Env.CONTACTS);
        String k = tail(num);
        for (Env.Contact c : env.contacts()) {
            for (String n : c.numbers) {
                if (!k.isEmpty() && tail(n).equals(k)) {
                    Reply r = new Reply(c.name, "person", num);
                    r.speech = "המספר שייך ל" + c.name;
                    r.act(Action.CALL, "התקשר", num, "call");
                    return r;
                }
            }
        }
        return new Reply("המספר " + num + " לא שמור באנשי הקשר.").icon("person")
                .act(Action.CONTACT_ADD, "שמור כאיש קשר", "|" + num, "add");
    }

    boolean matchesSender(String who, String number, String from) {
        String f = People.norm(nick(from));
        if (f.isEmpty()) return false;
        if (who != null && People.score(People.norm(who), f) > 0) return true;
        String d = from.replaceAll("[^0-9]", "");
        return d.length() >= 4 && number != null && number.replaceAll("[^0-9]", "").contains(d);
    }

    Reply inbox(String from, boolean unreadOnly, String raw) {
        if (from != null) from = from.trim().replaceFirst("^את ", "").trim();
        boolean sms = env.granted(Env.SMS);
        boolean notif = env.notifAccess();
        if (!sms && !notif) {
            String retry = from != null ? "הודעות מ" + from : unreadOnly ? "יש לי הודעות חדשות" : "הקרא את ההודעות";
            return Brain.needPerm("כדי לקרוא הודעות צריך הרשאה להודעות SMS.", retry, Env.SMS);
        }
        List<Env.Sms> l = new ArrayList<>();
        if (sms) {
            for (Env.Sms s : env.messages(unreadOnly, from != null ? 300 : 5)) {
                if (from != null && !matchesSender(s.name, s.number, from)) continue;
                l.add(s);
                if (l.size() >= 5) break;
            }
        }
        if (l.isEmpty() && from != null && notif) {
            Reply n = notifications(from);
            if (!n.error) return n;
        }
        if (l.isEmpty()) {
            if (unreadOnly) {
                Reply r = new Reply("אין הודעות חדשות.").icon("sms").act(Action.SAY, "הודעות אחרונות", "הקרא את ההודעות האחרונות");
                if (notif) r.act(Action.SAY, "התראות", "מה ההתראות שלי", "notifications");
                return r;
            }
            return new Reply(from != null ? "לא מצאתי הודעות מ" + from + "." : "אין הודעות.").icon("sms");
        }
        Calendar now = env.now();
        StringBuilder sb = new StringBuilder(), sp = new StringBuilder();
        for (int i = 0; i < l.size(); i++) {
            Env.Sms s = l.get(i);
            sb.append(s.who()).append(" · ").append(Txt.ago(s.time, now)).append("\n").append(s.body).append("\n\n");
            if (i < 3) sp.append("מ").append(s.who()).append(": ").append(s.body).append(". ");
        }
        b.lastSms = l.get(0);
        b.lastSource = "sms";
        b.lastPerson = null;
        String title = unreadOnly ? (l.size() == 1 ? "הודעה חדשה" : l.size() + " הודעות חדשות")
                : from != null ? "הודעות מ" + b.lastSms.who() : "הודעות אחרונות";
        Reply r = new Reply(title, "sms", sb.toString().trim());
        r.speech = title + ". " + sp;
        r.act(Action.SAY, "ענה", "תענה לו ", "sms");
        if (b.lastSms.number != null) r.act(Action.CALL, "התקשר ל" + b.lastSms.who(), b.lastSms.number, "call");
        return r;
    }

    /** התראות אחרונות (וואטסאפ, מייל...). filter = שם השולח/האפליקציה, או null. */
    /** שם האפליקציה בהתראה מול מה שנאמר: "וואטסאפ" מתאים גם ל-WhatsApp. */
    static boolean appMatches(String app, String filter) {
        if (app == null) return false;
        String a = app.toLowerCase(java.util.Locale.ROOT), f = filter.toLowerCase(java.util.Locale.ROOT);
        if (a.contains(f)) return true;
        String[][] same = {{"וואטסאפ", "ווטסאפ", "וואצאפ", "ווצאפ", "whatsapp"}, {"טלגרם", "telegram"}, {"ג'ימייל", "גימייל", "מייל", "gmail"},
                {"סיגנל", "signal"}, {"פייסבוק", "facebook"}, {"מסנג'ר", "messenger"}};
        for (String[] g : same) {
            boolean inF = false, inA = false;
            for (String x : g) {
                if (f.contains(x)) inF = true;
                if (a.contains(x)) inA = true;
            }
            if (inF && inA) return true;
        }
        return false;
    }

    Reply notifications(String filter) {
        if (!env.notifAccess()) {
            Reply r = Reply.fail("כדי לקרוא התראות צריך לאשר לעוזר גישה להתראות (פעם אחת).").icon("notifications");
            r.act(Action.SETTINGS, "אישור גישה להתראות", "notif_access", "open");
            return r;
        }
        List<Env.Notif> all = env.notifications(), l = new ArrayList<>();
        for (Env.Notif n : all) {
            if (filter != null && !appMatches(n.app, filter) && !matchesSender(n.title, null, filter)) continue;
            l.add(n);
            if (l.size() >= 6) break;
        }
        if (l.isEmpty()) {
            return filter == null ? new Reply("אין התראות חדשות.").icon("notifications")
                    : Reply.fail("לא מצאתי התראות מ" + filter + ".").icon("notifications");
        }
        Calendar now = env.now();
        StringBuilder sb = new StringBuilder(), sp = new StringBuilder();
        b.lastNotif = null;
        for (int i = 0; i < l.size(); i++) {
            Env.Notif n = l.get(i);
            sb.append(n.app == null ? "" : n.app + " · ").append(Txt.ago(n.time, now)).append("\n");
            if (n.title != null && !n.title.isEmpty()) sb.append(n.title).append(": ");
            sb.append(n.text == null ? "" : n.text).append("\n\n");
            if (i < 3) sp.append(n.title == null ? "" : n.title + ": ").append(n.text == null ? "" : n.text).append(". ");
            if (b.lastNotif == null && n.canReply) b.lastNotif = n;
        }
        if (b.lastNotif != null) b.lastSource = "notif";
        Reply r = new Reply(filter != null ? "מ" + filter : l.size() == 1 ? "התראה אחת" : l.size() + " התראות", "notifications", sb.toString().trim());
        r.speech = r.title + ". " + sp;
        if (b.lastNotif != null) r.act(Action.SAY, "ענה ל" + Txt.clip(b.lastNotif.title == null ? "" : b.lastNotif.title, 18), "תענה לו ", "sms");
        return r;
    }

    Reply replyMsg(String text) {
        String body = Txt.dropShin(text.trim());
        if (body.isEmpty()) return new Reply("מה לכתוב?").asking();
        if ("notif".equals(b.lastSource) && b.lastNotif != null) {
            b.pendingNotifKey = b.lastNotif.key;
            b.pendingNotifName = b.lastNotif.title == null || b.lastNotif.title.isEmpty() ? b.lastNotif.app : b.lastNotif.title;
            b.pendingNotifText = body;
            Reply r = new Reply("לענות ל" + b.pendingNotifName + "?", "sms", body).asking();
            r.speech = "לענות ל" + b.pendingNotifName + ": " + body + "?";
            r.act(Action.CONFIRM, "שלח", null, "send").act(Action.CANCEL, "ביטול", null, "close");
            return r;
        }
        String number = null, name = null;
        if ("sms".equals(b.lastSource) && b.lastSms != null) {
            number = b.lastSms.number;
            name = b.lastSms.who();
        } else if (b.lastCaller != null && b.lastCaller.number != null && !b.lastCaller.number.isEmpty()) {
            number = b.lastCaller.number;
            name = b.lastCaller.who();
        } else if (b.lastSms != null) {
            number = b.lastSms.number;
            name = b.lastSms.who();
        }
        if (number == null) return new Reply("למי לענות? קודם אפשר לומר \"הקרא את ההודעות\" או \"מה ההתראות שלי\".").icon("sms");
        return askSms(number, name, body);
    }

    Reply addContact(String t) {
        Matcher n = Pattern.compile("(\\+?\\d[\\d\\- ]{5,}\\d)").matcher(t);
        String number = n.find() ? n.group(1).replaceAll("[\\s\\-]", "") : null;
        String name = null;
        String rest = (number != null ? t.replace(n.group(1), " ") : t).replaceAll("\\s+", " ").trim();
        if (number == null) {
            // מספר שהוכתב במילים: "שמור את המספר אפס חמש אפס... בשם יוסי"
            String[] w = t.split(" ");
            for (int i = 0; i < w.length; i++) {
                HebNum.Digits d = HebNum.digits(w, i);
                if (d == null || d.digits.length() < 7) continue;
                number = d.digits;
                List<String> keep = new ArrayList<>(Arrays.asList(w));
                keep.subList(i, i + d.words).clear();
                rest = Txt.join(keep, " ");
                break;
            }
        }
        Matcher nm = Pattern.compile("(בשם|של|עבור|ל)\\s+([^\\d]+?)$").matcher(rest);
        if (nm.find()) name = nm.group(2).trim();
        if (name != null && name.matches("^(איש קשר|אנשי הקשר|אנשי קשר|איש הקשר)$")) name = null;
        Reply r = new Reply("איש קשר חדש", "person", (name != null ? name : "") + (number != null ? (name != null ? "\n" : "") + number : "")
                + "\n\nנפתח מסך אנשי הקשר - נשאר רק לשמור.");
        r.speech = "פותח איש קשר חדש" + (name != null ? " בשם " + name : "");
        r.act(Action.CONTACT_ADD, null, (name == null ? "" : name) + "|" + (number == null ? "" : number));
        return r;
    }

    // ---------- כינויים ----------

    Reply saveNickname(String who, String nickName, String raw) {
        String nk = Brain.unquote(nickName);
        String target = who.trim();
        if (nk.isEmpty() || target.isEmpty()) return null;
        if (!env.granted(Env.CONTACTS)) return Brain.needPerm("כדי לשמור כינוי צריך הרשאה לאנשי הקשר.", raw, Env.CONTACTS);
        List<People.Person> list = People.find(env.contacts(), target, 4);
        if (list.isEmpty()) return Reply.fail("לא מצאתי איש קשר בשם \"" + target + "\".").icon("person");
        if (tie(list)) {
            Reply r = new Reply("את מי לשמור בתור \"" + nk + "\"?").asking().icon("contacts");
            for (People.Person p : list) r.choice(p.name, "תשמור את " + p.name + " בתור " + nk);
            return r;
        }
        People.Person p = list.get(0);
        People.setNickname(env, nk, p.name);
        Reply r = new Reply("הכינוי נשמר", "person", "מעכשיו \"" + nk + "\" = " + p.name + ".\nאפשר לומר למשל \"תתקשר ל" + nk + "\".");
        r.speech = "בסדר. מעכשיו " + nk + " זה " + p.name;
        r.act(Action.SAY, "הכינויים שלי", "הכינויים שלי");
        return r;
    }

    Reply listNicknames() {
        java.util.LinkedHashMap<String, String> m = People.nicknames(env);
        if (m.isEmpty()) {
            return new Reply("אין כינויים. אפשר לומר למשל \"תשמור את רחל כהן בתור אמא\", או להוסיף בהגדרות.").icon("person");
        }
        StringBuilder sb = new StringBuilder();
        for (java.util.Map.Entry<String, String> e : m.entrySet()) sb.append("• ").append(e.getKey()).append(" = ").append(e.getValue()).append('\n');
        return new Reply("כינויים", "person", sb.toString().trim());
    }

    Reply deleteNickname(String nk) {
        if (People.nickname(env, nk) == null) return Reply.fail("אין כינוי \"" + nk + "\".");
        People.setNickname(env, nk, null);
        return new Reply("הכינוי \"" + nk + "\" נמחק.").icon("person");
    }

    // ---------- חירום ----------

    /** קישור מפה למיקום האחרון הידוע (בלי לחכות ל-GPS), או null. */
    String emergencyLocation() {
        if (!env.granted(Env.LOCATION)) return null;
        double[] l = env.lastLocation();
        if (l == null) return null;
        long min = (env.now().getTimeInMillis() - (long) l[3]) / 60000;
        return String.format(Locale.ROOT, "https://maps.google.com/?q=%.5f,%.5f", l[0], l[1]) + (min > 10 ? " (מלפני " + min + " דקות)" : "");
    }

    /** "חירום": SMS עם המיקום לאיש הקשר לחירום (רק אחרי אישור), וכפתורי חיוג למד"א, משטרה וכבאות. */
    Reply emergency() {
        String em = env.pref("emergency", "").trim();
        String num = null, name = null;
        int bar = em.indexOf('|');
        if (bar >= 0) {
            // נבחר מאנשי הקשר בהגדרות: "שם|מספר" - לא צריך הרשאת אנשי קשר ברגע החירום
            String digits = em.substring(bar + 1).replaceAll("[^0-9+*#]", "");
            name = em.substring(0, bar).trim();
            em = name;
            if (digits.replace("+", "").length() >= 3) {
                num = digits;
                if (name.isEmpty()) name = digits;
            }
        } else if (!em.isEmpty()) {
            String raw = Brain.rawNumber(em);
            if (raw != null) {
                num = raw;
                name = em;
            } else if (env.granted(Env.CONTACTS)) {
                List<People.Person> p = People.find(env.contacts(), nick(em), 1);
                if (!p.isEmpty() && !p.get(0).numbers.isEmpty()) {
                    num = p.get(0).numbers.get(0);
                    name = p.get(0).name;
                }
            }
        }
        Reply r;
        if (num != null) {
            String loc = emergencyLocation();
            String text = "הודעת חירום: צריך עזרה דחופה." + (loc != null ? " המיקום שלי: " + loc : "");
            b.pendingSmsNumber = num;
            b.pendingSmsName = name;
            b.pendingSmsText = text;
            r = new Reply("הודעה ל" + name + ":\n" + text + (loc == null ? "\n(המיקום לא ידוע)" : "") + "\n\nההודעה תישלח רק אחרי אישור.");
            r.speech = "מצב חירום. לשלוח ל" + name + " הודעה" + (loc != null ? " עם המיקום" : "") + "? אמור כן או לחץ שלח. "
                    + "אפשר גם להתקשר למד\"א, מאה ואחת.";
            r.ask = true;
            r.act(Action.CONFIRM, "שלח הודעת חירום", null, "send");
            r.act(Action.CALL, "התקשר ל" + name, num, "call");
        } else {
            r = new Reply(!em.isEmpty()
                    ? "לא מצאתי את איש הקשר לחירום \"" + em + "\". אפשר לתקן בהגדרות."
                    : "לא הוגדר איש קשר לחירום. אפשר להגדיר בהגדרות.");
            r.speech = "מצב חירום. אפשר להתקשר למד\"א, מאה ואחת, למשטרה, מאה, או לכבאות, מאה ושתיים.";
            r.act(Action.OUR_SETTINGS, "הגדרת איש קשר לחירום", "emergency", "settings");
        }
        r.title = "מצב חירום";
        r.icon = "emergency";
        r.style = "error";
        r.act(Action.CALL, "מד״א 101", "101", "call").act(Action.CALL, "משטרה 100", "100", "call").act(Action.CALL, "כבאות 102", "102", "call");
        if (num != null) r.act(Action.CANCEL, "ביטול", null, "close");
        return r;
    }
}
