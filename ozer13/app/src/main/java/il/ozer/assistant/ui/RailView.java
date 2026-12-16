package il.ozer.assistant.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

import androidx.core.content.ContextCompat;

import il.ozer.assistant.R;
import il.ozer.assistant.core.Row;

/**
 * הציר של שורה במסלול: קו מהשורה הקודמת עד הנקודה (בסגנון של הקטע הקודם) ומהנקודה עד סוף השורה (בסגנון של הקטע
 * הזה). נסיעה - קו רציף בצבע הראשי; הליכה - נקודות. הנקודה עצמה (סמל בעיגול) היא ImageView מעל הציר.
 */
public final class RailView extends View {
    private final Paint ride = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint walk = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float node, gap, dot;
    private String above, below;

    public RailView(Context c, AttributeSet a) {
        super(c, a);
        float d = c.getResources().getDisplayMetrics().density;
        node = 12 * d; // מרכז הנקודה (24dp בראש השורה)
        gap = 7 * d;
        dot = 1.6f * d;
        ride.setColor(ContextCompat.getColor(c, R.color.tone_primary));
        ride.setStrokeWidth(4 * d);
        ride.setStrokeCap(Paint.Cap.ROUND);
        walk.setColor(ContextCompat.getColor(c, R.color.tone_outline));
    }

    /** above = סוג הקטע שלפני (null בשורה הראשונה); below = סוג הקטע הזה (null ביעד). */
    public void set(String above, String below) {
        this.above = above;
        this.below = below;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        float x = getWidth() / 2f;
        float h = getHeight();
        line(c, x, 0, node, above);
        if (h > node) line(c, x, node, h, below);
    }

    private void line(Canvas c, float x, float from, float to, String kind) {
        if (kind == null || Row.END.equals(kind)) return;
        if (!Row.WALK.equals(kind)) {
            c.drawLine(x, from, x, to, ride);
            return;
        }
        // הליכה: נקודות עגולות, מצוירות אחת-אחת
        for (float y = from + gap / 2; y < to; y += gap) c.drawCircle(x, y, dot, walk);
    }
}
