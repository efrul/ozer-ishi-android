package il.ozer.assistant.sys;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import il.ozer.assistant.core.Reminders;

/** אחרי הפעלת הטלפון, עדכון האפליקציה או שינוי שעון: תזמון מחדש של התזכורות ומצב הלילה, והשירות הקבוע. */
public final class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent intent) {
        Reminders.rescheduleAll(new AndroidEnv(c));
        Night.apply(c);
        if (Prefs.on(c, Prefs.READY, false)) ReadyService.start(c);
    }
}
