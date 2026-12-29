package it.smg.hu.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;

/** Road lane dashes that move only while the connection is being made. */
public class LaneView extends View {
    private static final long FRAME_MS = 40L;

    private final Paint paint_ = new Paint();
    private final float dash_;
    private boolean moving_;

    public LaneView(Context context, AttributeSet attributes) {
        super(context, attributes);
        dash_ = 44 * getResources().getDisplayMetrics().density;
    }

    void show(boolean moving, int color) {
        moving_ = moving;
        paint_.setColor(color);
        setVisibility(moving ? VISIBLE : INVISIBLE);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (!moving_) {
            return;
        }
        float period = dash_ * 1.7f;
        float shift = (SystemClock.uptimeMillis() % 900L) / 900f * period;
        for (float x = -shift; x < getWidth(); x += period) {
            canvas.drawRect(Math.max(x, 0), 0, Math.min(x + dash_, getWidth()), getHeight(), paint_);
        }
        postInvalidateDelayed(FRAME_MS);
    }
}
