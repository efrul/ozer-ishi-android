package il.ozer.assistant;

import android.app.Activity;
import android.app.Application;
import android.content.ComponentCallbacks2;

import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.os.LocaleListCompat;

import com.google.android.material.color.DynamicColors;
import com.google.android.material.color.DynamicColorsOptions;

import il.ozer.assistant.sys.Core;
import il.ozer.assistant.sys.Notify;
import il.ozer.assistant.sys.Prefs;

/** נקודת הכניסה של התהליך: שפה (עברית, מימין לשמאל), ערכת נושא, צבעים דינמיים וערוצי התראות. */
public final class App extends Application {
    /** עולה כשערכת הנושא או הצבעים משתנים - מסכים פתוחים נבנים מחדש כשהם חוזרים לחזית. */
    public static volatile int look;

    @Override
    public void onCreate() {
        super.onCreate();
        // האפליקציה בעברית בלבד: גם כששפת הטלפון אחרת - טקסטים, כיוון ופורמטים בעברית
        if (AppCompatDelegate.getApplicationLocales().isEmpty()) {
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("he"));
        }
        applyTheme(this);
        DynamicColors.applyToActivitiesIfAvailable(this, new DynamicColorsOptions.Builder()
                .setPrecondition((Activity activity, int theme) -> Prefs.on(activity, Prefs.DYNAMIC, true))
                .build());
        Notify.channels(this);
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
