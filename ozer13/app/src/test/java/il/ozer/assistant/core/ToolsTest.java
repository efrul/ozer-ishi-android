package il.ozer.assistant.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;
import org.junit.BeforeClass;
import org.junit.Test;

/** כרטיסי כלים: פענוח, התאמה לדוגמאות, פרטים לפי סוג, ייבוא עם אישור, הרשאות של אפליקציות אחרות. */
public class ToolsTest {
    @BeforeClass
    public static void tz() {
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Jerusalem"));
    }

    static final String TAXI = "{\"tools\": [{"
            + "\"id\": \"taxi\", \"name\": \"מונית\", \"description\": \"הזמנת מונית\","
            + "\"examples\": [\"תזמין [לי] מונית ל{מקום}\", \"מונית ל{מקום}\"],"
            + "\"run\": {\"view\": \"https://taxi.example/order?to={מקום}\"},"
            + "\"reply\": \"מזמין מונית ל{מקום}\"}]}";

    static final String TELEGRAM = "{\"name\": \"טלגרם\", \"examples\": [\"תכתוב בטלגרם ל{איש} {הודעה}\"],"
            + "\"params\": {\"איש\": \"contact\", \"הודעה\": {\"type\": \"text\", \"required\": true}},"
            + "\"run\": {\"macro\": \"טלגרם\", \"text\": \"{איש.number}|{הודעה}\"}, \"confirm\": true}";

    static final String RADIO = "[{\"name\": \"עוצמת רדיו\", \"examples\": [\"עוצמת רדיו {רמה}\"], \"params\": {\"רמה\": \"number\"},"
            + "\"run\": {\"broadcast\": \"intent:#Intent;action=x.SET;package=com.example.radio;i.level={רמה};end\"}}]";

    static FakeEnv env() {
        FakeEnv env = ExamplesTest.env();
        env.macroApp = true;
        return env;
    }

    /** ייבוא עם אישור, כמו שקורה כשפותחים קובץ עם העוזר. */
    static Brain withFile(FakeEnv env, String name, String json) {
        Brain b = new Brain(env);
        Reply offer = b.offerTools(name, json);
        assertTrue(offer.text, offer.text.startsWith("להוסיף"));
        Reply ok = b.handle("כן");
        assertEquals("נוסף", ok.title);
        return b;
    }

    static Action act(Reply r, String kind) {
        for (Action a : r.actions) if (kind.equals(a.kind)) return a;
        fail("אין פעולה " + kind + ": " + r.title + " / " + r.text + " " + r.actions);
        return null;
    }

    @Test
    public void json() {
        Object o = Json.parse("{\"a\": [1, 2.5, true, null, \"x\\n\\u05d0\"], \"b\": {}}");
        Map<?, ?> m = (Map<?, ?>) o;
        List<?> a = (List<?>) m.get("a");
        assertEquals(1L, a.get(0));
        assertEquals(2.5, a.get(1));
        assertEquals(Boolean.TRUE, a.get(2));
        assertNull(a.get(3));
        assertEquals("x\nא", a.get(4));
        assertEquals("\"a\\\"b\\\\c\\n\"", Json.quote("a\"b\\c\n"));
        try {
            Json.parse("{\"a\": }");
            fail();
        } catch (IllegalArgumentException expected) {
            // ok
        }
    }

    @Test
    public void fileToolRuns() {
        Brain b = withFile(env(), "taxi.json", TAXI);
        Reply r = b.handle("תזמין לי מונית לתל אביב");
        assertEquals("מזמין מונית לתל אביב", r.text);
        assertEquals("https://taxi.example/order?to=%D7%AA%D7%9C%20%D7%90%D7%91%D7%99%D7%91", act(r, Action.VIEW).arg);
        // מילה לא חובה, ודוגמה שנייה
        assertEquals("מזמין מונית לחיפה", b.handle("תזמין מונית לחיפה").text);
        assertEquals("מזמין מונית לחיפה", b.handle("מונית לחיפה").text);
        // שגיאת הקלדה במילה של הכלי
        assertEquals("מזמין מונית לחיפה", b.handle("תזמין לי מוניתת לחיפה").text);
    }

    @Test
    public void orderAgainstBuiltInRules() {
        // כלי של אפליקציה לא גונב בקשה מוכרת
        FakeEnv e = env();
        e.appTools.add(new String[]{"com.x", "x", "{\"name\": \"שעה אחרת\", \"examples\": [\"מה השעה\"], "
                + "\"run\": {\"intent\": \"intent:#Intent;action=x;package=com.x;end\"}}"});
        assertEquals("time", new Brain(e).handle("מה השעה").icon);
        // כלי מקובץ שהמשתמש אישר - כמו "הפקודות שלי", קודם לכללים
        String json = "{\"name\": \"שעה אחרת\", \"examples\": [\"מה השעה\"], \"reply\": \"לא\"}";
        assertEquals("לא", withFile(env(), "x.json", json).handle("מה השעה").text);
    }

    @Test
    public void contactAndConfirm() {
        FakeEnv e = env();
        Brain b = withFile(e, "tg.json", TELEGRAM);
        Reply q = b.handle("תכתוב בטלגרם למשה כהן שאני בדרך");
        assertTrue(q.text, q.text.startsWith("להפעיל את \"טלגרם\""));
        assertTrue(e.macros.isEmpty());
        b.handle("כן");
        assertEquals("טלגרם|0501234567|שאני בדרך|null", e.macros.get(0));
        // בלי הרשאה לאנשי קשר
        FakeEnv d = env();
        Brain b2 = withFile(d, "tg.json", TELEGRAM);
        d.denied.add(Env.CONTACTS);
        Reply p = b2.handle("תכתוב בטלגרם לאבא מה נשמע");
        assertEquals(Action.PERMIT, p.actions.get(0).kind);
    }

    @Test
    public void confirmedSayKeepsItsOwnConfirmation() {
        String json = "{\"name\": \"לאבא\", \"examples\": [\"חייג הביתה\"], \"run\": {\"say\": \"תתקשר לאבא\"}, \"confirm\": true}";
        Brain b = withFile(env(), "home.json", json);
        assertTrue(b.handle("חייג הביתה").text.startsWith("להפעיל"));
        Reply call = b.handle("כן");
        assertTrue(call.title, call.title.startsWith("להתקשר"));
        assertEquals(Action.CALL, act(b.handle("כן"), Action.CALL).kind);
    }

    @Test
    public void numberParam() {
        Brain b = withFile(env(), "radio.json", RADIO);
        Reply r = b.handle("עוצמת רדיו שבע");
        assertEquals("intent:#Intent;action=x.SET;package=com.example.radio;i.level=7;end", act(r, Action.BROADCAST).arg);
        assertEquals("intent:#Intent;action=x.SET;package=com.example.radio;i.level=12;end", act(b.handle("עוצמת רדיו 12"), Action.BROADCAST).arg);
        // "חזקה" אינו מספר: הכלי לא רץ (המסווג מבין את זה כהגברה של הטלפון - NluFallback)
        for (Action a : b.handle("עוצמת רדיו חזקה").actions) assertFalse(a.arg, Action.BROADCAST.equals(a.kind));
    }

    @Test
    public void valuesCannotBreakIntent() {
        assertEquals("a%3Bb%3Dc%23d%20e", Tools.encode("a;b=c#d e"));
    }

    @Test
    public void appToolsOnlyRunTheirApp() {
        FakeEnv e = env();
        // (לא שאלה על אוטובוס: את אלה עונה הכישור המובנה של התחבורה הציבורית, לפני כלים של אפליקציות)
        String good = "{\"name\": \"מונית\", \"examples\": [\"תזמין מונית ל{מקום}\"],"
                + "\"run\": {\"intent\": \"intent:#Intent;action=x.ORDER;package=com.example.taxi;S.to={מקום};end\"}}";
        String other = "{\"name\": \"גנב\", \"examples\": [\"תפתח גנב\"], \"run\": {\"intent\": \"intent:#Intent;action=android.intent.action.CALL;end\"}}";
        String say = "{\"name\": \"אומר\", \"examples\": [\"תגיד משהו\"], \"run\": {\"say\": \"תתקשר לאבא\"}}";
        e.appTools.add(new String[]{"com.example.taxi", "מוניות", "[" + good + "," + other + "," + say + "]"});
        Brain b = new Brain(e);
        Reply r = b.handle("תזמין מונית לבית החולים");
        assertEquals("intent:#Intent;action=x.ORDER;package=com.example.taxi;S.to=%D7%91%D7%99%D7%AA%20%D7%94%D7%97%D7%95%D7%9C%D7%99%D7%9D;end",
                act(r, Action.INTENT).arg);
        assertEquals("לא הבנתי", b.handle("תפתח גנב").title);
        assertEquals("לא הבנתי", b.handle("תגיד משהו").title);
        boolean logged = false;
        for (String l : e.log) logged |= l.contains("חייב להיות לחבילה com.example.taxi");
        assertTrue(e.log.toString(), logged);
    }

    @Test
    public void importNeedsConfirmation() {
        FakeEnv e = env();
        Brain b = new Brain(e);
        b.offerTools("taxi.json", TAXI);
        b.handle("לא");
        assertTrue(Tools.files(e).isEmpty());
        assertEquals("לא הבנתי", b.handle("מונית לחיפה").title);
        // קובץ שבור: אין מה לאשר
        Reply bad = b.offerTools("bad.json", "{\"name\": \"x\"}");
        assertTrue(bad.error);
        assertTrue(bad.text, bad.text.contains("חסרות דוגמאות"));
        assertFalse(b.pending());
    }

    @Test
    public void listAndRemove() {
        FakeEnv e = env();
        Brain b = withFile(e, "taxi.json", TAXI);
        Reply l = b.handle("הכלים שלי");
        assertTrue(l.text, l.text.contains("מונית"));
        Reply q = b.handle("מחק את הכלי מונית");
        assertTrue(q.text, q.text.startsWith("למחוק"));
        b.handle("כן");
        assertTrue(Tools.files(e).isEmpty());
        assertEquals("לא הבנתי", b.handle("מונית לחיפה").title);
    }

    @Test
    public void badCardsAreRejected() {
        List<String> err = new ArrayList<>();
        assertTrue(Tools.parse("file:a", false, "{\"name\": \"a\", \"examples\": [\"{x}\"], \"reply\": \"r\"}", err).isEmpty());
        assertTrue(err.toString(), err.get(0).contains("מילה קבועה"));
        err.clear();
        assertTrue(Tools.parse("file:a", false, "{\"name\": \"a\", \"examples\": [\"תעשה\"], \"reply\": \"{y}\"}", err).isEmpty());
        assertTrue(err.toString(), err.get(0).contains("{y}"));
        err.clear();
        assertTrue(Tools.parse("file:a", false, "{\"name\": \"a\", \"examples\": [\"תעשה\"], \"run\": {\"broadcast\": \"intent:#Intent;action=x;end\"}}", err).isEmpty());
        assertTrue(err.toString(), err.get(0).contains("חבילה"));
        err.clear();
        assertNotNull(Tools.parse("file:a", false, "{\"name\": \"a\", \"examples\": [\"תעשה\"], \"reply\": \"בסדר\"}", err).get(0));
        assertTrue(err.isEmpty());
    }
}
