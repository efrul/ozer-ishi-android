package il.ozer.assistant.sys;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

/** העדכון מתוך האפליקציה: השוואת גרסאות, ובחירת ה-APK - מלא או קל, כמו המותקן. */
public class UpdaterTest {

    @Test
    public void picksTheSameKindAsInstalled() {
        // כמו בדף הגרסה: המלא, הקל ו-zip של המודל
        java.util.List<String> names = Arrays.asList("ozer13-v1.1-full.apk", "ozer13-asr-model.zip", "ozer13-v1.1-lite.apk");
        assertEquals("מותקנת המלאה -> המלאה", 0, Updater.pickApk(names, false));
        assertEquals("מותקנת הקלה -> הקלה", 2, Updater.pickApk(names, true));
        // בכל סדר
        java.util.List<String> other = Arrays.asList("ozer13-v1.1-lite.apk", "ozer13-asr-model.zip", "ozer13-v1.1-full.apk");
        assertEquals(2, Updater.pickApk(other, false));
        assertEquals(0, Updater.pickApk(other, true));
    }

    @Test
    public void releaseWithOneApk() {
        // עד v1.0 היה APK אחד (מלא) - מתאים לשני הסוגים
        java.util.List<String> names = Collections.singletonList("ozer13-v1.0.apk");
        assertEquals(0, Updater.pickApk(names, false));
        assertEquals(0, Updater.pickApk(names, true));
        assertEquals(-1, Updater.pickApk(Collections.singletonList("ozer13-asr-model.zip"), false));
        assertEquals(-1, Updater.pickApk(Collections.<String>emptyList(), true));
    }

    @Test
    public void versions() {
        assertTrue(Updater.newer("v1.1", "v1.0"));
        assertTrue(Updater.newer("ozer13-v1.10", "v1.9"));
        assertFalse(Updater.newer("v1.0", "v1.0"));
        assertFalse(Updater.newer("v1.1", "dev"));
    }
}
