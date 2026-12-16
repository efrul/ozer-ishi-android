package il.ozer.assistant.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/** מילון ההטיות ({@link Lex}) וההמרה של תחילת הבקשה ב-{@link Txt#normalize}: נקבה, רבים ושם פועל - לצורה שהכללים מכירים. */
public class LexTest {

    @Test
    public void feminineAndPluralBecomeMasculine() {
        assertEquals("הדלק", Lex.masculine("הדליקי"));
        assertEquals("תדליק", Lex.masculine("תדליקי"));
        assertEquals("תדליק", Lex.masculine("תדליקו"));
        assertEquals("תתקשר", Lex.masculine("תתקשרו"));
        assertEquals("האר", Lex.masculine("האירי"));
        // זכר יחיד נשאר, ומילה שהמילון לא מכיר - בלי שינוי
        assertNull(Lex.masculine("הדלק"));
        assertNull(Lex.masculine("שולחן"));
    }

    @Test
    public void ambiguousWordsAreLeftAlone() {
        // "שלחו" הוא גם עבר ("הם שלחו"), "שני" הוא גם מספר ויום, "דברי" הוא גם "הדברים של"
        assertNull(Lex.masculine("שלחו"));
        assertNull(Lex.masculine("שני"));
        assertNull(Lex.masculine("דברי"));
    }

    @Test
    public void infinitiveBecomesARequest() {
        assertEquals("תדליק", Lex.request("להדליק"));
        assertEquals("תזכיר", Lex.request("להזכיר"));
        assertEquals("תגיד", Lex.request("להגיד"));
        // שמות פועל שכלל אחר מחכה להם נשארים: "צריך לקנות חלב" היא בקשה לרשימת הקניות
        assertNull(Lex.request("לקנות"));
        assertNull(Lex.request("לשולחן"));
    }

    @Test
    public void politeFramesAndForms() {
        assertEquals("תדליק את הפנס", Txt.normalize("אפשר להדליק את הפנס?"));
        assertEquals("תדליק את הפנס", Txt.normalize("תוכלי בבקשה להדליק את הפנס"));
        assertEquals("תדליק את הפנס", Txt.normalize("אני רוצה להדליק את הפנס"));
        assertEquals("תדליק את הפנס", Txt.normalize("הייתי רוצה להדליק את הפנס"));
        assertEquals("תדליק את הפנס", Txt.normalize("בבקשה להדליק את הפנס"));
        assertEquals("הדלק את הפנס", Txt.normalize("הדליקי את הפנס"));
        assertEquals("תדליק את הפנס", Txt.normalize("עוזר, תדליקו את הפנס בבקשה"));
        // פועל שהמילון לא מכיר: "אפשר" יורד, "אני צריך" נשאר
        assertEquals("לדעת מה השעה", Txt.normalize("אפשר לדעת מה השעה"));
        assertEquals("אני צריך לקנות חלב", Txt.normalize("אני צריך לקנות חלב"));
    }

    @Test
    public void fillerRightAfterTheVerb() {
        assertEquals("תפעיל את הפנס", Txt.normalize("תפעיל בבקשה את הפנס"));
        assertEquals("עצור את המוזיקה", Txt.normalize("עצרי רגע את המוזיקה"));
        assertEquals("תפסיק את הפנס", Txt.normalize("בבקשה להפסיק כבר את הפנס"));
        // "רגע" שהוא חלק מהתוכן נשאר
        assertEquals("חכה רגע", Txt.normalize("חכה רגע"));
    }

    @Test
    public void spokenTextKeepsItsCommas() {
        assertEquals("הוסף חלב, ביצים ולחם לרשימת הקניות", Txt.requestForm("הוסיפי חלב, ביצים ולחם לרשימת הקניות"));
        assertEquals("תוסיף חלב, ביצים ולחם לרשימת הקניות", Txt.requestForm("תוכלו להוסיף חלב, ביצים ולחם לרשימת הקניות"));
    }
}
