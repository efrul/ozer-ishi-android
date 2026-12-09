package il.ozer.assistant.sys;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.telephony.TelephonyManager;

/** שיחה נכנסת: 3 שיחות מאותו מספר תוך 5 דקות -> "איפה הטלפון" (לפי ההגדרה). המספר מגיע רק עם הרשאה ליומן השיחות. */
public final class CallReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent intent) {
        if (!Prefs.on(c, Prefs.GUARD, false) || !Prefs.on(c, Prefs.GUARD_CALLS, true)) return;
        if (!TelephonyManager.EXTRA_STATE_RINGING.equals(intent.getStringExtra(TelephonyManager.EXTRA_STATE))) return;
        @SuppressWarnings("deprecation")
        String number = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER);
        if (number == null) return; // השידור השני (עם המספר) יגיע למי שיש לו הרשאה
        if (Guard.call(c, number, System.currentTimeMillis())) Guard.ring(c, "3 שיחות מ-" + number + " תוך 5 דקות");
    }
}
