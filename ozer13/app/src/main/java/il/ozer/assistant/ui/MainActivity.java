package il.ozer.assistant.ui;

import android.os.Bundle;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

/** שלד זמני - המסך המלא נכתב בהמשך. */
public final class MainActivity extends AppCompatActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        TextView t = new TextView(this);
        t.setText(il.ozer.assistant.R.string.app_name);
        setContentView(t);
    }
}
