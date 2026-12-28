package dev.air.count;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;


/** Widget backgrounds: pre-rendered scenes, plain gradients, a chosen colour or a photo. */
final class Theme {
    static final int PHOTO = -2;
    static final int CUSTOM = -1;
    static final int NEW_YEAR = 7;

    /** Indices are saved in widget settings: only append, never reorder. */
    static final String[] NAMES = {"Полночь", "Аврора", "Закат", "Океан", "Изумруд", "Галактика",
            "Минимал", "Новый год", "Космос", "AMOLED", "Сакура", "Стекло",
            "Цилиндр", "Цилиндр: пляж", "Цилиндр: зима", "Девушка и луна", "Неон", "Пиксели", "Дождь"};

    /** Themes without a picture are a plain gradient. */
    private static boolean hasScene(int theme) {
        return theme >= 0 && theme < NAMES.length && theme != 9 && theme != 11;
    }

    /** Pictures whose subject is on the right, so wide widgets put the text on the left. */
    static boolean hasSubject(int theme) {
        return theme >= 12 && theme <= 15;
    }

    private static final int[][] COLORS = {
            {0xff0d1530, 0xff2b4478, 0xffc9e0ff},
            {0xff06202e, 0xff2a2a63, 0xffc4fff2},
            {0xff451a52, 0xffef7a4a, 0xfffff0d6},
            {0xff042a47, 0xff0b86a3, 0xffd9faff},
            {0xff082a22, 0xff2c7350, 0xffdcffd0},
            {0xff130c2b, 0xff4b2473, 0xffefdfff},
            {0xfff4f6fa, 0xffd5ddea, 0xff1d2b45},
            {0xff06132b, 0xff1f548a, 0xfff6faff},
            {0xff0b0926, 0xff432670, 0xfff6ecff},
            {0xff000000, 0xff000000, 0xffffffff},
            {0xffffe3ee, 0xfff5a9c4, 0xff55162f},
            {0x66101522, 0x99101522, 0xffffffff},
            {0xff0d0c11, 0xff2a242a, 0xfffff1e4},
            {0xff3f8fe0, 0xffdca66a, 0xffffffff},
            {0xff12151f, 0xff6a7288, 0xffffffff},
            {0xff0b0b2e, 0xffd985a8, 0xfffff0f8},
            {0xff10052b, 0xff3b0d5e, 0xffffffff},
            {0xff0e0b2a, 0xff753b86, 0xfffff3c4},
            {0xff07111f, 0xff10263a, 0xffdcefff},
    };

    /** The theme shown today when "new background every day" is on. */
    static int ofTheDay(long now, int id) {
        long day = (now + java.util.TimeZone.getDefault().getOffset(now)) / Countdown.DAY;
        int[] pool = {0, 1, 2, 3, 4, 5, 6, 7, 8, 10, 12, 13, 14, 15, 16, 17, 18};
        return pool[(int) ((day + id) % pool.length)];
    }

    static int textColor(Event e) {
        if (e.textColor != 0) return e.textColor;
        if (e.theme >= 0 && e.theme < COLORS.length) return COLORS[e.theme][2];
        if (e.theme == PHOTO) return Color.WHITE;
        return isLight(e.background) ? 0xff17233b : Color.WHITE;
    }

    static boolean isLight(int color) {
        return Color.red(color) * 299 + Color.green(color) * 587 + Color.blue(color) * 114 > 150_000;
    }

    /**
     * @param fraction   progress bar position, or a negative number for no bar
     * @param radius     corner radius in bitmap pixels
     * @param textCenter horizontal middle of the countdown, 0..1
     */
    static Bitmap art(Context context, Event e, int id, int w, int h, float radius, float fraction, float textCenter) {
        Bitmap bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bitmap);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);

        boolean picture = e.theme == PHOTO && drawPhoto(context, c, p, e, id, w, h);
        if (!picture) picture = drawScene(context, c, p, e.theme, w, h);
        if (!picture) {
            int top, bottom;
            if (e.theme >= 0 && e.theme < COLORS.length) {
                top = COLORS[e.theme][0];
                bottom = COLORS[e.theme][1];
            } else {
                top = e.background;
                bottom = mix(e.background, isLight(e.background) ? Color.BLACK : Color.WHITE, 0.18f);
            }
            p.setShader(new LinearGradient(0, 0, w * 0.35f, h, top, bottom, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, p);
            p.setShader(null);
        } else if (e.theme != 6 && e.theme != 10) {
            // A soft shade behind the countdown keeps it readable over detailed pictures.
            int shade = e.theme == 13 ? 0x99000000 : 0x55000000;
            p.setColor(Color.BLACK);
            p.setShader(new RadialGradient(w * textCenter, h / 2f, Math.max(Math.min(w, h), w * 0.4f),
                    shade, 0x00000000, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, p);
            p.setShader(null);
        }
        if (e.dim > 0) c.drawColor(Math.min(90, e.dim) * 255 / 100 << 24);

        if (fraction >= 0) {
            int color = textColor(e);
            float pad = Math.max(radius, w * 0.06f), thick = Math.max(4f, h * 0.022f);
            RectF bar = new RectF(pad, h - thick * 3.2f, w - pad, h - thick * 2.2f);
            // Dark backing so the bar also shows over snow and other bright areas.
            p.setColor(isLight(color) ? 0x80000000 : 0x80ffffff);
            c.drawRoundRect(bar, thick, thick, p);
            p.setColor(color);
            bar.right = bar.left + Math.max(thick, bar.width() * fraction);
            c.drawRoundRect(bar, thick, thick, p);
        }

        // Round the corners in the bitmap itself so Android 8-11 look the same as 12+.
        Path outside = new Path();
        outside.addRoundRect(new RectF(0, 0, w, h), radius, radius, Path.Direction.CW);
        outside.setFillType(Path.FillType.INVERSE_WINDING);
        p.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
        c.drawPath(outside, p);
        return bitmap;
    }

    private static boolean drawPhoto(Context context, Canvas c, Paint p, Event e, int id, int w, int h) {
        Bitmap photo = BitmapFactory.decodeFile(
                (e.pendingPhoto != null ? e.pendingPhoto : Event.photo(context, id)).getPath());
        if (photo == null) return false;
        cover(c, p, photo, w, h, e.focusX / 100f, e.focusY / 100f);
        // Darken so that white text stays readable on a bright picture.
        c.drawColor(0x55000000);
        return true;
    }

    /** Draws the version of the picture whose shape is closest to the widget's (see render_themes.py). */
    private static boolean drawScene(Context context, Canvas c, Paint p, int theme, int w, int h) {
        if (!hasScene(theme)) return false;
        float ratio = w / (float) h;
        String shape = ratio > 2.83f ? "w" : ratio > 1.41f ? "m" : ratio > 0.87f ? "s" : "t";
        int resource = context.getResources().getIdentifier(
                "theme_" + theme + "_" + shape, "drawable", context.getPackageName());
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inScaled = false;
        options.inSampleSize = Math.max(w, h) <= 360 ? 2 : 1;
        Bitmap scene = BitmapFactory.decodeResource(context.getResources(), resource, options);
        if (scene == null) return false;
        cover(c, p, scene, w, h, hasSubject(theme) ? 1f : 0.5f, hasSubject(theme) ? 1f : 0.65f);
        return true;
    }

    private static void cover(Canvas c, Paint p, Bitmap image, int w, int h, float ax, float ay) {
        float scale = Math.max(w / (float) image.getWidth(), h / (float) image.getHeight());
        float dw = image.getWidth() * scale, dh = image.getHeight() * scale;
        float left = (w - dw) * ax, top = (h - dh) * ay;
        c.drawBitmap(image, null, new RectF(left, top, left + dw, top + dh), p);
        image.recycle();
    }

    private static int mix(int a, int b, float t) {
        return Color.rgb(
                (int) (Color.red(a) * (1 - t) + Color.red(b) * t),
                (int) (Color.green(a) * (1 - t) + Color.green(b) * t),
                (int) (Color.blue(a) * (1 - t) + Color.blue(b) * t));
    }
}
