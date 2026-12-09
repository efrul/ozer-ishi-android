package il.ozer.assistant.sys;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;

import il.ozer.assistant.R;
import il.ozer.assistant.ui.QuickActivity;

/** וידג׳ט: שורת בקשה. הטקסט פותח הקלדה, המיקרופון - הקשבה (בחלון המהיר). */
public final class WidgetProvider extends AppWidgetProvider {
    @Override
    public void onUpdate(Context c, AppWidgetManager mgr, int[] ids) {
        for (int id : ids) mgr.updateAppWidget(id, views(c));
    }

    static RemoteViews views(Context c) {
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget);
        Intent type = new Intent(c, QuickActivity.class).setAction(QuickActivity.ACTION_TYPE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        Intent listen = new Intent(c, QuickActivity.class).setAction(QuickActivity.ACTION_LISTEN).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        int f = PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT;
        v.setOnClickPendingIntent(R.id.w_text, PendingIntent.getActivity(c, 11, type, f));
        v.setOnClickPendingIntent(R.id.w_logo, PendingIntent.getActivity(c, 11, type, f));
        v.setOnClickPendingIntent(R.id.w_mic, PendingIntent.getActivity(c, 12, listen, f));
        return v;
    }
}
