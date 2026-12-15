package il.ozer.assistant.sys;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import il.ozer.assistant.core.Reminders;
import il.ozer.assistant.core.Rules;

/** אחרי הפעלת הטלפון, עדכון האפליקציה או שינוי שעון: תזמון מחדש של התזכורות, הכללים שממתינים ומצב הלילה, והשירות הקבוע. */
public final class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent intent) {
        AndroidEnv env = new AndroidEnv(c);
        Reminders.rescheduleAll(env);
        Rules.rescheduleAll(env);
        Night.apply(c);
        if (Prefs.on(c, Prefs.READY, false)) ReadyService.start(c);
    }
}
