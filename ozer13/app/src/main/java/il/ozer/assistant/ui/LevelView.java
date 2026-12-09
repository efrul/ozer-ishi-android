package il.ozer.assistant.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;

import androidx.core.content.ContextCompat;

import il.ozer.assistant.R;

/**
 * עוצמת הקול בזמן הקשבה: חמישה עמודים מעוגלים. בלי דיבור הם "נושמים" לאט, כדי שיהיה ברור שהמיקרופון פתוח.
 * כשמכינים את ההכתבה (טעינה) - גל שעובר מצד לצד.
 */
public final class LevelView extends View {
    private static final int N = 5;
    private static final float[] SHAPE = {0.55f, 0.8f, 1f, 0.8f, 0.55f};
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[] bars = new float[N];
    private final RectF r = new RectF();
    private float level;
    private boolean active, loading;

    public LevelView(Context c, AttributeSet a) {
        super(c, a);
        paint.setColor(ContextCompat.getColor(c, R.color.tone_primary));
    }

    /** 0..1 */
    public void setLevel(float l) {
        level = Math.max(0f, Math.min(1f, l));
        invalidate();
    }

    public void setActive(boolean on, boolean isLoading) {
        active = on;
        loading = isLoading;
        if (!on) level = 0;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth() - getPaddingLeft() - getPaddingRight();
        int h = getHeight() - getPaddingTop() - getPaddingBottom();
        if (w <= 0 || h <= 0) return;
        float gap = w / (N * 2f - 1);
        float bw = gap;
        float t = SystemClock.uptimeMillis() / 1000f;
        float min = bw;
        for (int i = 0; i < N; i++) {
            float target;
            if (loading) target = 0.25f + 0.35f * (0.5f + 0.5f * (float) Math.sin(t * 6 - i * 0.9f));
            else if (active) target = Math.max(0.18f + 0.06f * (float) Math.sin(t * 3 + i), level * SHAPE[i]);
            else target = 0.18f;
            bars[i] += (target - bars[i]) * 0.35f;
            float bh = Math.max(min, bars[i] * h);
            float x = getPaddingLeft() + i * (bw + gap);
            float y = getPaddingTop() + (h - bh) / 2f;
            r.set(x, y, x + bw, y + bh);
            c.drawRoundRect(r, bw / 2f, bw / 2f, paint);
        }
        if (active || loading) postInvalidateOnAnimation();
    }
}
