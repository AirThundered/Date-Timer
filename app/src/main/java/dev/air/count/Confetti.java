package dev.air.count;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;
import android.view.View;

import java.util.Random;

/** A few seconds of falling paper for the moment the countdown reaches zero. */
final class Confetti extends View {
    private static final long LENGTH = 6000;
    private static final int[] COLORS = {0xffff5d73, 0xffffd36a, 0xff80ffbf, 0xff8ad8ff, 0xffc9a8ff, 0xffffffff};
    private final long start = SystemClock.uptimeMillis();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[][] pieces = new float[180][5];

    Confetti(Context c) {
        super(c);
        Random r = new Random();
        for (float[] p : pieces) {
            for (int i = 0; i < p.length; i++) p[i] = r.nextFloat();
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        long passed = SystemClock.uptimeMillis() - start;
        if (passed > LENGTH) return;
        float t = passed / 1000f, unit = getResources().getDisplayMetrics().density;
        for (int i = 0; i < pieces.length; i++) {
            float[] p = pieces[i];
            float x = p[0] * getWidth() + (float) Math.sin(t * 3 + p[1] * 6) * 18 * unit;
            float y = -p[2] * getHeight() + t * getHeight() * (0.3f + p[3] * 0.3f);
            paint.setColor(COLORS[i % COLORS.length]);
            canvas.save();
            canvas.rotate(t * 220 * (p[4] - 0.5f) + p[1] * 360, x, y);
            canvas.drawRect(x - 4 * unit, y - 2.5f * unit, x + 4 * unit, y + 2.5f * unit, paint);
            canvas.restore();
        }
        postInvalidateOnAnimation();
    }
}
