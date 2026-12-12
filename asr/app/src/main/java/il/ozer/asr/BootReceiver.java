package il.ozer.asr;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** אחרי הדלקת המכשיר ואחרי עדכון האפליקציה: מחזיר את המודל לזיכרון. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        SystemProvider.ensure(context);
        KeepAliveService.start(context);
    }
}
