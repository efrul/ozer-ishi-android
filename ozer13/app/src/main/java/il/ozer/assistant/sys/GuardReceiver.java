package il.ozer.assistant.sys;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.provider.Telephony;
import android.telephony.SmsMessage;

/** הודעת SMS נכנסת: אם היא מכילה את מילת הקוד של "איפה הטלפון" - הטלפון מצלצל. שום דבר אחר לא נקרא ולא נשמר. */
public final class GuardReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent intent) {
        if (!Prefs.on(c, Prefs.GUARD, false)) return;
        String code = Prefs.get(c, Prefs.GUARD_CODE, "");
        SmsMessage[] msgs = Telephony.Sms.Intents.getMessagesFromIntent(intent);
        if (msgs == null || msgs.length == 0) return;
        StringBuilder body = new StringBuilder();
        String from = null;
        for (SmsMessage m : msgs) {
            if (m == null) continue;
            if (from == null) from = m.getDisplayOriginatingAddress();
            if (m.getMessageBody() != null) body.append(m.getMessageBody());
        }
        if (Guard.codeMatches(code, body.toString())) Guard.ring(c, "הודעה עם מילת הקוד" + (from != null ? " מ-" + from : ""));
    }
}
