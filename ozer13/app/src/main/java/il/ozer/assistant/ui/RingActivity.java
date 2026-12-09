package il.ozer.assistant.ui;

import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

import il.ozer.assistant.App;
import il.ozer.assistant.R;
import il.ozer.assistant.sys.AlarmReceiver;
import il.ozer.assistant.sys.Core;
import il.ozer.assistant.sys.Guard;
import il.ozer.assistant.sys.Notify;
import il.ozer.assistant.sys.Prefs;

/** תזכורת שהגיע זמנה, או "הטלפון כאן!" - מסך מלא, גם על מסך נעול. */
public final class RingActivity extends AppCompatActivity {
    public static final String EXTRA_MODE = "mode", EXTRA_TEXT = "text", EXTRA_ID = "id";
    public static final int MODE_REMINDER = 0, MODE_GUARD = 1;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        App.rtl(this);
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setContentView(R.layout.activity_ring);
        bind(getIntent(), b == null);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        bind(intent, true);
    }

    private void bind(Intent i, boolean fresh) {
        int mode = i.getIntExtra(EXTRA_MODE, MODE_REMINDER);
        String text = i.getStringExtra(EXTRA_TEXT);
        int id = i.getIntExtra(EXTRA_ID, 0);
        ImageView icon = findViewById(R.id.ring_icon);
        TextView title = findViewById(R.id.ring_title);
        TextView body = findViewById(R.id.ring_text);
        TextView time = findViewById(R.id.ring_time);
        MaterialButton main = findViewById(R.id.ring_main);
        MaterialButton second = findViewById(R.id.ring_second);
        time.setText(new SimpleDateFormat("HH:mm", Locale.ROOT).format(new Date()));
        body.setText(text);
        body.setVisibility(text == null || text.isEmpty() ? View.GONE : View.VISIBLE);
        if (mode == MODE_GUARD) {
            icon.setImageResource(R.drawable.ic_notifications);
            title.setText(R.string.ring_here);
            main.setText(R.string.ring_stop);
            main.setIconResource(R.drawable.ic_stop);
            main.setOnClickListener(v -> {
                Guard.stop(this);
                finish();
            });
            second.setVisibility(View.GONE);
        } else {
            icon.setImageResource(R.drawable.ic_alarm);
            title.setText(R.string.reminder_title);
            main.setText(R.string.reminder_done);
            main.setIconResource(R.drawable.ic_check);
            main.setOnClickListener(v -> {
                Notify.cancel(this, Notify.reminderId(id));
                Core.get(this).stopSpeaking();
                finish();
            });
            second.setVisibility(View.VISIBLE);
            second.setText(R.string.ring_snooze);
            second.setOnClickListener(v -> {
                sendBroadcast(new Intent(this, AlarmReceiver.class).setAction(AlarmReceiver.SNOOZE)
                        .putExtra(AlarmReceiver.EXTRA_ID, id).putExtra(AlarmReceiver.EXTRA_TEXT, text));
                Core.get(this).stopSpeaking();
                finish();
            });
            if (fresh && text != null && !"never".equals(Prefs.get(this, Prefs.SPEAK, "voice"))) {
                Core.get(this).speak("תזכורת. " + text, false);
            }
        }
        main.requestFocus();
    }
}
