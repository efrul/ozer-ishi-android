package il.ozer.assistant.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;

import java.util.Arrays;
import java.util.Calendar;
import java.util.TimeZone;

/** בקשה כפולה ({@link Compound}): "תדליק פנס ותזכיר לי..." - שני החלקים רצים; בקשה אחת עם "ו" בתוכן - לא נחתכת. */
public class CompoundTest {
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
        env.contacts.add(new Env.Contact("אבא", "052-7654321"));
        brain = new Brain(env);
    }

    private Reply say(String s) {
        Reply r = brain.handle(s);
        System.out.println(s + " -> " + r);
        assertNotNull(r);
        return r;
    }

    @Test
    public void splitsOnlyBeforeARequest() {
        assertEquals(Arrays.asList("תדליק פנס", "תזכיר לי בעוד עשר דקות לכבות אותו"), Compound.split("תדליק פנס ותזכיר לי בעוד עשר דקות לכבות אותו"));
        assertEquals(Arrays.asList("מה השעה", "כמה סוללה נשארה"), Compound.split("מה השעה וכמה סוללה נשארה"));
        assertEquals(Arrays.asList("תעביר לשקט", "תכבה את הפנס", "תכוון שעון לשש"), Compound.split("תעביר לשקט, תכבה את הפנס ותכוון שעון לשש"));
        assertEquals(Arrays.asList("תתקשר לאמא", "תזכיר לי להתקשר לאבא"), Compound.split("תתקשר לאמא ואחר כך תזכיר לי להתקשר לאבא"));
        assertEquals(Arrays.asList("תגיד לי מה השעה", "מה יש לי ביומן היום"), Compound.split("תגיד לי מה השעה ומה יש לי ביומן היום"));
    }

    @Test
    public void oneRequestStaysWhole() {
        for (String s : new String[]{
                "תזכיר לי לקנות חלב וביצים", "תוסיף לרשימת הקניות חלב, לחם וביצים", "תשלח לאמא שאני בדרך ואגיע בשמונה",
                "תרשום פתק: לקנות ורדים ולהתקשר לווטרינר", "תעיר אותי בשש ורבע", "תשאל את אמא מה שלומה ומתי היא באה",
                "כשאני אומר לילה טוב, תעביר לשקט ותכבה את הפנס", "מה השעה"}) {
            assertEquals(s, 1, Compound.split(s).size());
        }
    }

    @Test
    public void bothPartsRun() {
        Reply r = say("תדליק פנס ותזכיר לי בעוד עשר דקות לכבות אותו");
        assertEquals(Boolean.TRUE, env.torchOn);
        assertEquals(r.toString(), 1, env.scheduled.size());
        assertFalse(r.toString(), r.error);

        Reply q = say("מה השעה וכמה סוללה נשארה?");
        assertTrue(q.toString(), q.speakText().contains("8:00") && q.speakText().contains("סוללה"));
    }

    @Test
    public void threeParts() {
        say("הדלק פנס");
        Reply r = say("תעביר לשקט, תכבה את הפנס ותכוון שעון לשש");
        assertEquals(Integer.valueOf(0), env.ringerCalls.get(env.ringerCalls.size() - 1));
        assertEquals(Boolean.FALSE, env.torchOn);
        assertNotNull(r.toString(), r.find(Action.ALARM));
    }

    @Test
    public void aPartThatAsksStopsTheRestUntilAnswered() {
        Reply r = say("תתקשר לאמא ותדליק פנס");
        assertTrue(r.toString(), r.ask && r.find(Action.CONFIRM) != null);
        assertNull("הפנס לא נדלק לפני התשובה", env.torchOn);
        assertTrue(r.toString(), r.text.contains("אחר כך: תדליק פנס"));
        Reply yes = say("כן");
        assertNotNull(yes.toString(), yes.find(Action.CALL));
        assertEquals(Boolean.TRUE, env.torchOn);
    }

    @Test
    public void cancelStopsTheRestToo() {
        say("תתקשר לאמא ותדליק פנס");
        Reply no = say("לא");
        assertNull(no.toString(), no.find(Action.CALL));
        assertNull(env.torchOn);
        assertTrue(no.toString(), no.text.contains("לא המשכתי"));
        // והשאר לא רץ גם בתור הבא
        say("מה השעה");
        assertNull(env.torchOn);
    }

    @Test
    public void smsThenCall() {
        Reply r = say("תשלח לאבא שאני מאחר ותתקשר לאמא");
        assertTrue(r.toString(), r.ask && r.title.contains("אבא"));
        assertEquals("אני מאחר", r.hero != null ? r.hero : r.text.split("\n")[0]);
        Reply yes = say("כן");
        assertEquals(1, env.sent.size());
        assertTrue(env.sent.get(0), env.sent.get(0).endsWith("|אני מאחר"));
        assertTrue(yes.toString(), yes.ask && yes.find(Action.CONFIRM) != null);   // עכשיו שואל על השיחה לאמא
    }

    @Test
    public void aPartThatIsNotUnderstoodIsSaidAndNotDone() {
        Reply r = say("תדליק פנס ותעשה משהו מוזר");
        assertEquals(Boolean.TRUE, env.torchOn);
        assertTrue(r.toString(), r.text.contains("לא הבנתי") && r.text.contains("תעשה משהו מוזר"));
    }

    @Test
    public void delayAppliesOnlyToItsPart() {
        // "בעוד" בחלק השני בלבד: הפנס נדלק עכשיו
        say("תדליק פנס ותזכיר לי בעוד עשר דקות לכבות אותו");
        assertEquals(Boolean.TRUE, env.torchOn);
        // "בעוד" בהתחלה: כל הבקשה נדחית, כמו קודם
        Reply later = say("בעוד עשר דקות תכבה פנס ותעביר לשקט");
        assertEquals(later.toString(), Boolean.TRUE, env.torchOn);
        assertTrue(env.ringerCalls.isEmpty());
    }

    @Test
    public void dontAppliesToTheWholeRequest() {
        Reply r = say("אל תתקשר לאמא ותדליק פנס");
        assertNull(env.torchOn);
        assertNull(r.toString(), r.find(Action.CONFIRM));
    }

    @Test
    public void commandDefinitionKeepsBothSteps() {
        Reply r = say("כשאני אומר לילה טוב, תעביר לשקט ותכבה את הפנס");
        assertFalse(r.toString(), r.error);
        assertTrue(env.ringerCalls.isEmpty());   // נשמר כפקודה, לא בוצע עכשיו
        assertEquals("תעביר לשקט ותכבה את הפנס", Commands.load(env).get(0).target);
    }
}
