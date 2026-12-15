package il.ozer.assistant.sys;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.telephony.TelephonyManager;

import il.ozer.assistant.core.Rules;

/**
 * שיחה נכנסת: כללים ("כשאבא מתקשר...") ו-3 שיחות מאותו מספר תוך 5 דקות -> "איפה הטלפון" (לפי ההגדרה).
 * המספר מגיע רק עם הרשאה ליומן השיחות; עם ההרשאה השידור מגיע פעמיים (בלי מספר ועם מספר) - RuleRunner מונע כפל.
 */
public final class CallReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent intent) {
        if (!TelephonyManager.EXTRA_STATE_RINGING.equals(intent.getStringExtra(TelephonyManager.EXTRA_STATE))) return;
        @SuppressWarnings("deprecation")
        String number = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER);
        RuleRunner.event(c, Rules.CALL, number == null ? "" : number);
        if (!Prefs.on(c, Prefs.GUARD, false) || !Prefs.on(c, Prefs.GUARD_CALLS, true)) return;
        if (number == null) return; // השידור השני (עם המספר) יגיע למי שיש לו הרשאה
        if (Guard.call(c, number, System.currentTimeMillis())) Guard.ring(c, "3 שיחות מ-" + number + " תוך 5 דקות");
    }
}
