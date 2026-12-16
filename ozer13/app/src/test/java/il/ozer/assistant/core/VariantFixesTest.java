package il.ozer.assistant.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;

import java.util.Calendar;
import java.util.TimeZone;

/**
 * כללים שתוקנו לפי מאגר ההטיות (corpus/variants.tsv): מילים נרדפות שנכנסות רק יחד עם שם העצם שלהן, רשימת קניות בכל
 * הצורות, עוצמה שהיא לא של קול, חשבון בניסוחים נוספים, ו"טיסה" שהיא לא מצב טיסה.
 */
public class VariantFixesTest {
    private FakeEnv env;
    private Brain brain;

    @BeforeClass
    public static void israel() {
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Jerusalem"));
    }

    @Before
    public void setUp() {
        env = new FakeEnv(2026, Calendar.DECEMBER, 9, 8, 0);
        env.contacts.add(new Env.Contact("אמא", "050-1111111"));
        env.contacts.add(new Env.Contact("דני", "058-4444444"));
        env.apps.add(new Env.App("WhatsApp", "com.whatsapp"));
        brain = new Brain(env);
    }

    private Reply say(String s) {
        Reply r = brain.handle(s);
        System.out.println(s + " -> " + r);
        assertNotNull(r);
        return r;
    }

    private String rw(String s) {
        return Phrasing.rewrite(Txt.normalize(s), brain);
    }

    private static boolean understood(Reply r) {
        return !(r.error && "לא הבנתי".equals(r.title));
    }

    @Test
    public void volumeSynonymsOnlyWithTheirNoun() {
        for (String s : new String[]{"תרימי את הווליום", "העלה את הסאונד", "אפשר לחזק את עוצמת הקול", "תגדילו את השמע"}) {
            assertEquals(s, "הגבר את הקול", rw(s));
        }
        for (String s : new String[]{"תורידי את הווליום", "החלש את הסאונד", "תוכל להקטין את הקול"}) {
            assertEquals(s, "הנמך את הקול", rw(s));
        }
        assertEquals("הנמך את הקול", rw("זה חזק מדי"));
        assertEquals("הגבר את הקול", rw("אני לא שומעת"));
        // "הרם" לבד הוא לא "הגבר"
        assertEquals("תרים את היד", rw("תרים את היד"));
    }

    @Test
    public void volumeOfSomethingElseChangesNothing() {
        int before = env.volume;
        for (String s : new String[]{"הנמך את האש", "תגבירי את החום", "תנמיך את המזגן"}) {
            Reply r = say(s);
            assertEquals(s, before, env.volume);
            assertNull(s, r.find(Action.SETTINGS));
        }
        assertTrue(DeviceSkills.notSound("תנמיך את האש"));
        assertFalse(DeviceSkills.notSound("תנמיך את המוזיקה"));
    }

    @Test
    public void screenLight() {
        for (String s : new String[]{"תגבירי את האור של המסך", "אפשר לחזק את האור של המסך", "העלה קצת את הבהירות של הטלפון"}) {
            assertEquals(s, "הגבר את בהירות המסך", rw(s));
        }
        assertEquals("הנמך את בהירות המסך", rw("אני צריכה להוריד את האור של המסך"));
        // אור בלי מסך הוא תאורה בבית, והעוזר אומר שהוא לא שולט בה
        Reply r = say("תגביר את האור בסלון");
        assertTrue(r.toString(), r.error && r.toString().contains("לא שולט"));
    }

    @Test
    public void musicWithFillers() {
        for (String s : new String[]{"עצרי לי את המוזיקה", "תעצור רגע את המוזיקה", "כבי רגע את השיר", "אפשר להפסיק רגע את השיר"}) {
            Reply r = say(s);
            // לשליטה במוזיקה צריך גישה להתראות; בסביבת הבדיקה אין, ולכן התשובה היא הבקשה לאשר - סימן שהכלל זיהה
            assertTrue(s + " -> " + r, r.toString().contains("גישה להתראות"));
        }
        for (String s : new String[]{"דלג שיר", "החליפי את השיר", "תעבירו לשיר הבא", "הבא בתור"}) {
            assertTrue(s, say(s).toString().contains("גישה להתראות"));
        }
        for (String s : new String[]{"שימי לי קצת מוזיקה", "תשמיעו שירים", "הדלק מוזיקה"}) {
            assertEquals(s, "נגן מוזיקה", rw(s));
        }
    }

    @Test
    public void flashlightWords() {
        for (String s : new String[]{"האירי לי", "תאירו לי בבקשה", "תן לי אור"}) {
            env.torchOn = null;
            say(s);
            assertEquals(s, Boolean.TRUE, env.torchOn);
        }
        say("בבקשה להפסיק כבר את הפנס");
        assertEquals(Boolean.FALSE, env.torchOn);
    }

    @Test
    public void shoppingListInEveryForm() {
        say("הוסיפי חלב, ביצים ולחם לרשימת הקניות");
        say("תוכלו להוסיף קמח לקניות");
        say("תרשום סוכר בקניות");
        say("שימי לי את השמן ברשימת הקניות שלי");
        String list = say("מה ברשימת הקניות").toString();
        for (String item : new String[]{"חלב", "ביצים", "לחם", "קמח", "סוכר", "שמן"}) {
            assertTrue(item + " <- " + list, list.contains(item));
        }
    }

    @Test
    public void notesAndNumbers() {
        Reply r = say("שמרי בפתק שהקוד לחניה הוא ארבע שתיים");
        assertTrue(r.toString(), understood(r) && r.toString().contains("לחניה"));
        assertEquals("מה המספר של אמא", rw("תגידי לי מה המספר של אמא"));
        assertEquals("מה המספר של דני", rw("הביאי לי את המספר של דני"));
        assertEquals("מה המספר של דני", rw("אפשר להגיד לי את המספר של דני"));
        assertTrue(say("תמצאו לי את הטלפון של דני").toString().contains("0584444444"));
    }

    @Test
    public void callAndNavigateWithPoliteWords() {
        Reply call = say("תחייג בבקשה לאמא");
        assertTrue(call.toString(), call.ask && call.find(Action.CONFIRM) != null);
        say("ביטול");
        assertEquals("נווט לטבריה", rw("הביאי אותי לטבריה"));
        assertEquals("נווט לטבריה", rw("תוכל להוביל אותי לטבריה"));
        assertEquals("נווט לחיפה", rw("מסלול נסיעה לחיפה"));
        assertEquals("תתקשר לאמא", rw("טלפון לאמא"));
    }

    @Test
    public void appOpensWithPoliteWords() {
        assertNotNull(say("הפעל לי את וואטסאפ").find(Action.OPEN_APP));
        assertNotNull(say("תפעילו בבקשה את וואטסאפ").find(Action.OPEN_APP));
    }

    @Test
    public void sumsInMoreWordings() {
        assertTrue(say("כמה זה 12 כפול 3").toString().contains("36"));
        assertTrue(say("12 כפול 3 כמה זה").toString().contains("36"));
        assertTrue(say("תחשב כמה זה 12 כפול 3").toString().contains("36"));
    }

    @Test
    public void aFlightIsNotAirplaneMode() {
        Reply r = say("תזמין לי טיסה לפריז");
        assertNull(r.toString(), r.find(Action.SETTINGS));
        assertTrue(r.toString(), r.toString().contains("לא מזמין"));
        // "מצב טיסה" עצמו עדיין נפתח
        assertTrue(understood(say("הפעל מצב טיסה")));
    }

    @Test
    public void parkingIsNotABusStop() {
        // "תחנה את האוטו" הוא לא שאלה על תחנת אוטובוס
        Reply r = say("תחנה את האוטו");
        assertFalse(r.toString(), r.ask);
    }
}
