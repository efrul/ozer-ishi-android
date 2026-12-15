package il.ozer.assistant.sys;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import il.ozer.assistant.core.Reminders;
import il.ozer.assistant.core.Rules;

/** שעונים: תזכורת שהגיע זמנה, כלל שההמתנה שלו נגמרה, נודניק, "בוצע", מצב לילה, ועצירת הצלצול של "איפה הטלפון". */
public final class AlarmReceiver extends BroadcastReceiver {
    public static final String REMIND = "il.ozer.assistant.REMIND";
    public static final String SNOOZE = "il.ozer.assistant.SNOOZE";
    public static final String DONE = "il.ozer.assistant.DONE";
    public static final String NIGHT_START = "il.ozer.assistant.NIGHT_START";
    public static final String NIGHT_END = "il.ozer.assistant.NIGHT_END";
    public static final String GUARD_STOP = "il.ozer.assistant.GUARD_STOP";
    public static final String EXTRA_ID = "id", EXTRA_TEXT = "text";

    @Override
    public void onReceive(Context c, Intent intent) {
        String a = intent.getAction();
        if (a == null) return;
        int id = intent.getIntExtra(EXTRA_ID, 0);
        AndroidEnv env = new AndroidEnv(c);
        switch (a) {
            case REMIND: {
                if (Rules.isAlarm(id)) {
                    RuleRunner.due(c, id);
                    break;
                }
                String text = Reminders.fired(env, id);
                if (text != null) {
                    Logs.w(c, "תזכורת " + id + ": " + text);
                    Notify.reminder(c, id, text);
                }
                break;
            }
            case SNOOZE: {
                Notify.cancel(c, Notify.reminderId(id));
                String text = intent.getStringExtra(EXTRA_TEXT);
                if (text != null) Reminders.snooze(env, text, 10);
                break;
            }
            case DONE:
                Notify.cancel(c, Notify.reminderId(id));
                break;
            case NIGHT_START:
            case NIGHT_END:
                Night.alarm(c, NIGHT_START.equals(a));
                break;
            case GUARD_STOP:
                Guard.stop(c);
                break;
            default:
                break;
        }
    }
}
