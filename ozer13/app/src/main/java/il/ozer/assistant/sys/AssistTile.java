package il.ozer.assistant.sys;

import android.annotation.SuppressLint;
import android.app.PendingIntent;
import android.content.Intent;
import android.os.Build;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

import il.ozer.assistant.R;
import il.ozer.assistant.ui.QuickActivity;

/** אריח בהגדרות המהירות: לחיצה פותחת את החלון המהיר ומתחילה להקשיב. */
public final class AssistTile extends TileService {
    @Override
    public void onStartListening() {
        Tile t = getQsTile();
        if (t == null) return;
        t.setState(Tile.STATE_INACTIVE);
        t.setLabel(getString(R.string.tile_label));
        if (Build.VERSION.SDK_INT >= 29) t.setSubtitle(getString(R.string.tile_subtitle));
        t.updateTile();
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    @Override
    public void onClick() {
        Intent i = new Intent(this, QuickActivity.class).setAction(QuickActivity.ACTION_LISTEN).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 3, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        } else {
            //noinspection deprecation
            startActivityAndCollapse(i);
        }
    }
}
