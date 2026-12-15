package il.ozer.assistant;

import android.app.Activity;
import android.app.Application;
import android.app.LocaleManager;
import android.content.ComponentCallbacks2;
import android.os.Build;
import android.os.LocaleList;
import android.view.View;

import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.os.LocaleListCompat;

import com.google.android.material.color.DynamicColors;
import com.google.android.material.color.DynamicColorsOptions;

import il.ozer.assistant.sys.Core;
import il.ozer.assistant.sys.Diag;
import il.ozer.assistant.sys.Notify;
import il.ozer.assistant.sys.Prefs;

/** נקודת הכניסה של התהליך: שפה (עברית, מימין לשמאל), ערכת נושא, צבעים דינמיים וערוצי התראות. */
public final class App extends Application {
    /** עולה כשערכת הנושא או הצבעים משתנים - מסכים פתוחים נבנים מחדש כשהם חוזרים לחזית. */
    public static volatile int look;

    @Override
    public void onCreate() {
        super.onCreate();
        Diag.install(this);
        hebrew();
        applyTheme(this);
        DynamicColors.applyToActivitiesIfAvailable(this, new DynamicColorsOptions.Builder()
                .setPrecondition((Activity activity, int theme) -> Prefs.on(activity, Prefs.DYNAMIC, true))
                .build());
        Notify.channels(this);
    }

    /**
     * האפליקציה בעברית בלבד: גם כששפת הטלפון אחרת - טקסטים, כיוון (מימין לשמאל) ופורמטים בעברית.
     * מאנדרואיד 13 AppCompatDelegate.setApplicationLocales לא עושה כלום כשאין עדיין מסך פתוח
     * (הוא מחפש את מנהל השפות דרך מסך פעיל), ולכן כאן פונים ישירות ל-LocaleManager של המערכת.
     */
    private void hebrew() {
        if (Build.VERSION.SDK_INT >= 33) {
            try {
                LocaleManager lm = getSystemService(LocaleManager.class);
                if (lm != null && lm.getApplicationLocales().isEmpty()) {
                    lm.setApplicationLocales(LocaleList.forLanguageTags("he"));
                }
            } catch (RuntimeException ignored) {
            }
        } else if (AppCompatDelegate.getApplicationLocales().isEmpty()) {
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("he"));
        }
    }

    /** כל מסך מימין לשמאל, גם אם שפת המערכת עוד לא הוחלה עליו (רשת ביטחון; הדיאלוגים תלויים בשפה). */
    public static void rtl(Activity a) {
        a.getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
    }

    public static void applyTheme(Application a) {
        int t = Prefs.num(a, Prefs.THEME, 0);
        AppCompatDelegate.setDefaultNightMode(t == 1 ? AppCompatDelegate.MODE_NIGHT_NO
                : t == 2 ? AppCompatDelegate.MODE_NIGHT_YES : AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
    }

    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) Core.get(this).trim();
    }

    @Override
    public void onLowMemory() {
        super.onLowMemory();
        Core.get(this).trim();
    }
}
