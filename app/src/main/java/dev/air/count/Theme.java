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
            "Минимал", "Новый год", "Космос", "AMOLED", "Сакура", "Стекло"};

    /** 0 marks themes that are a plain gradient. */
    private static final int[] SCENES = {R.drawable.theme_0, R.drawable.theme_1, R.drawable.theme_2,
            R.drawable.theme_3, R.drawable.theme_4, R.drawable.theme_5, R.drawable.theme_6,
            R.drawable.theme_7, R.drawable.theme_8, 0, R.drawable.theme_10, 0};

    /** Which part survives cropping: 0 keeps the top of the picture, 1 the bottom. */
    private static final float[] ANCHOR = {0.5f, 0.6f, 0.85f, 0.65f, 0.9f, 0.5f, 0.5f, 0.9f, 0.75f, 0.5f, 0.2f, 0.5f};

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
    };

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
     * @param fraction progress bar position, or a negative number for no bar
     * @param radius   corner radius in bitmap pixels
     */
    static Bitmap art(Context context, Event e, int id, int w, int h, float radius, float fraction) {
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
        } else if (e.theme >= 0 && !isLight(COLORS[e.theme][0])) {
            // A soft shade behind the countdown keeps it readable over detailed pictures.
            p.setColor(Color.BLACK);
            p.setShader(new RadialGradient(w / 2f, h / 2f, Math.max(w, h) * 0.45f,
                    0x55000000, 0x00000000, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, p);
            p.setShader(null);
        }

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
        float scale = Math.max(w / (float) photo.getWidth(), h / (float) photo.getHeight());
        float dw = photo.getWidth() * scale, dh = photo.getHeight() * scale;
        c.drawBitmap(photo, null, new RectF((w - dw) / 2, (h - dh) / 2, (w + dw) / 2, (h + dh) / 2), p);
        photo.recycle();
        // Darken so that white text stays readable on a bright picture.
        c.drawColor(0x73000000);
        return true;
    }

    /** Draws the picture made by tools/render_themes.py, cropped to the widget's shape. */
    private static boolean drawScene(Context context, Canvas c, Paint p, int theme, int w, int h) {
        if (theme < 0 || theme >= SCENES.length || SCENES[theme] == 0) return false;
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inScaled = false;
        options.inSampleSize = w <= 360 && h <= 240 ? 3 : 1;
        Bitmap scene = BitmapFactory.decodeResource(context.getResources(), SCENES[theme], options);
        if (scene == null) return false;
        float scale = Math.max(w / (float) scene.getWidth(), h / (float) scene.getHeight());
        float dw = scene.getWidth() * scale, dh = scene.getHeight() * scale;
        float left = (w - dw) / 2, top = (h - dh) * ANCHOR[theme];
        c.drawBitmap(scene, null, new RectF(left, top, left + dw, top + dh), p);
        scene.recycle();
        return true;
    }

    private static int mix(int a, int b, float t) {
        return Color.rgb(
                (int) (Color.red(a) * (1 - t) + Color.red(b) * t),
                (int) (Color.green(a) * (1 - t) + Color.green(b) * t),
                (int) (Color.blue(a) * (1 - t) + Color.blue(b) * t));
    }
}
