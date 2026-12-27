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

import java.util.Random;

/** Backgrounds are drawn in code, so they stay sharp at any widget shape. */
final class Theme {
    static final int PHOTO = -2;
    static final int CUSTOM = -1;
    static final int NEW_YEAR = 7;

    /** Indices are saved in widget settings: only append, never reorder. */
    static final String[] NAMES = {"Полночь", "Аврора", "Закат", "Океан", "Изумруд", "Галактика",
            "Минимал", "Новый год", "Космос", "AMOLED", "Сакура", "Стекло"};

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

        boolean drewPhoto = e.theme == PHOTO && drawPhoto(context, c, p, e, id, w, h);
        if (!drewPhoto) {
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
            decorate(c, p, e.theme, w, h);
        }

        if (fraction >= 0) {
            int color = textColor(e);
            float pad = Math.max(radius, w * 0.06f), thick = Math.max(4f, h * 0.022f);
            RectF bar = new RectF(pad, h - thick * 3.2f, w - pad, h - thick * 2.2f);
            p.setColor((color & 0xffffff) | 0x40000000);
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

    private static void decorate(Canvas c, Paint p, int theme, int w, int h) {
        Random r = new Random(41);
        float u = Math.min(w, h) / 100f;
        switch (theme) {
            case 0:
                glow(c, p, w * 0.85f, h * 0.15f, u * 70, 0x555f8cff);
                stars(c, p, r, w, h, 45, u);
                break;
            case 1:
                glow(c, p, w * 0.2f, h * 0.9f, u * 90, 0x8838e6b4);
                glow(c, p, w * 0.75f, h * 0.05f, u * 90, 0x779a5cff);
                stars(c, p, r, w, h, 35, u);
                break;
            case 2:
                glow(c, p, w * 0.8f, h * 0.75f, u * 60, 0xaaffd27a);
                p.setColor(0xccffd58c);
                c.drawCircle(w * 0.8f, h * 0.75f, u * 16, p);
                hills(c, p, w, h, 0.80f, 0x885a2248);
                hills(c, p, w, h, 0.90f, 0xbb35123a);
                break;
            case 3:
                for (int i = 0; i < 3; i++) waves(c, p, w, h, 0.72f + i * 0.09f, i * 1.9f, 0x3372e0ee);
                break;
            case 4:
                hills(c, p, w, h, 0.76f, 0x66104a35);
                hills(c, p, w, h, 0.88f, 0xaa06241b);
                break;
            case 5:
                glow(c, p, w * 0.7f, h * 0.35f, u * 75, 0x77e05cc0);
                glow(c, p, w * 0.2f, h * 0.8f, u * 60, 0x665c7dff);
                stars(c, p, r, w, h, 120, u);
                break;
            case NEW_YEAR:
                stars(c, p, r, w, h, 100, u);
                p.setColor(0x55d7ecff);
                c.drawOval(-w * 0.2f, h * 0.86f, w * 0.75f, h * 1.3f, p);
                c.drawOval(w * 0.3f, h * 0.89f, w * 1.2f, h * 1.3f, p);
                tree(c, p, r, w * 0.08f, h * 0.9f, u * 55);
                tree(c, p, r, w * 0.92f, h * 0.9f, u * 55);
                break;
            case 8:
                stars(c, p, r, w, h, 110, u);
                glow(c, p, w * 0.9f, h * 0.85f, u * 55, 0x66b59aff);
                p.setColor(0xcc9d84f5);
                c.drawCircle(w * 0.9f, h * 0.85f, u * 20, p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(u * 2);
                p.setColor(0x99d9ccff);
                c.drawOval(w * 0.9f - u * 34, h * 0.85f - u * 7, w * 0.9f + u * 34, h * 0.85f + u * 7, p);
                p.setStyle(Paint.Style.FILL);
                break;
            case 10:
                for (int i = 0; i < 40; i++) {
                    float x = r.nextFloat() * w, y = r.nextFloat() * h;
                    p.setColor(i % 2 == 0 ? 0x88ffffff : 0x66d9658d);
                    c.save();
                    c.rotate(r.nextInt(180), x, y);
                    c.drawOval(x - u * 4, y - u * 2.2f, x + u * 4, y + u * 2.2f, p);
                    c.restore();
                }
                break;
            default:
                break;
        }
    }

    private static void glow(Canvas c, Paint p, float x, float y, float radius, int color) {
        p.setColor(Color.BLACK);
        p.setShader(new RadialGradient(x, y, radius, color, color & 0xffffff, Shader.TileMode.CLAMP));
        c.drawCircle(x, y, radius, p);
        p.setShader(null);
    }

    private static void stars(Canvas c, Paint p, Random r, int w, int h, int count, float u) {
        for (int i = 0; i < count; i++) {
            p.setColor((r.nextInt(130) + 50) << 24 | 0xffffff);
            c.drawCircle(r.nextFloat() * w, r.nextFloat() * h, u * (0.25f + r.nextFloat() * 0.6f), p);
        }
    }

    private static void hills(Canvas c, Paint p, int w, int h, float level, int color) {
        Path path = new Path();
        path.moveTo(0, h * level);
        path.cubicTo(w * 0.25f, h * (level - 0.2f), w * 0.4f, h * (level + 0.08f), w * 0.62f, h * level);
        path.cubicTo(w * 0.78f, h * (level - 0.09f), w * 0.9f, h * (level - 0.03f), w, h * (level - 0.11f));
        path.lineTo(w, h);
        path.lineTo(0, h);
        path.close();
        p.setColor(color);
        c.drawPath(path, p);
    }

    private static void waves(Canvas c, Paint p, int w, int h, float level, float phase, int color) {
        Path path = new Path();
        path.moveTo(0, h);
        for (int i = 0; i <= 48; i++) {
            path.lineTo(w * i / 48f, h * level + (float) Math.sin(i / 48f * 9 + phase) * h * 0.035f);
        }
        path.lineTo(w, h);
        path.close();
        p.setColor(color);
        c.drawPath(path, p);
    }

    private static void tree(Canvas c, Paint p, Random r, float x, float ground, float height) {
        for (int tier = 0; tier < 3; tier++) {
            float top = ground - height + tier * height * 0.22f;
            float half = height * (0.16f + tier * 0.07f);
            Path path = new Path();
            path.moveTo(x, top);
            path.lineTo(x - half, top + height * 0.45f);
            path.lineTo(x + half, top + height * 0.45f);
            path.close();
            p.setColor(0xff11454a);
            c.drawPath(path, p);
        }
        for (int i = 0; i < 12; i++) {
            float depth = 0.2f + r.nextFloat() * 0.65f;
            p.setColor(i % 2 == 0 ? 0xffffcb66 : 0xffff6f76);
            c.drawCircle(x + (r.nextFloat() * 2 - 1) * height * 0.22f * depth, ground - height * (1 - depth), height * 0.025f, p);
        }
        p.setColor(0xffffd96b);
        c.drawCircle(x, ground - height, height * 0.05f, p);
    }

    private static int mix(int a, int b, float t) {
        return Color.rgb(
                (int) (Color.red(a) * (1 - t) + Color.red(b) * t),
                (int) (Color.green(a) * (1 - t) + Color.green(b) * t),
                (int) (Color.blue(a) * (1 - t) + Color.blue(b) * t));
    }
}
