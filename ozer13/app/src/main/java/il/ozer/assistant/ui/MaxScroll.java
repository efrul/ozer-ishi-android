package il.ozer.assistant.ui;

import android.content.Context;
import android.util.AttributeSet;

import androidx.core.widget.NestedScrollView;

/** אזור גלילה שגובהו לפי התוכן, אבל לא יותר מחלק מהמסך (התשובה בחלון המהיר). */
public final class MaxScroll extends NestedScrollView {
    private int max;

    public MaxScroll(Context c, AttributeSet a) {
        super(c, a);
    }

    public void setMax(int px) {
        if (px != max) {
            max = px;
            requestLayout();
        }
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int limit = max > 0 ? max : (int) (getResources().getDisplayMetrics().heightPixels * 0.5f);
        int mode = MeasureSpec.getMode(heightSpec), size = MeasureSpec.getSize(heightSpec);
        if (mode == MeasureSpec.UNSPECIFIED || size > limit) heightSpec = MeasureSpec.makeMeasureSpec(limit, MeasureSpec.AT_MOST);
        super.onMeasure(widthSpec, heightSpec);
    }
}
