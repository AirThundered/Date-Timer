package dev.air.count;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Small helpers for building the screens without libraries. */
final class Ui {
    static final int TEXT = 0xffeef3ff;
    static final int MUTED = 0xff9aa7c4;
    static final int ACCENT = 0xff8ab4ff;
    static final int CARD = 0xff171f36;
    static final int FIELD = 0xff222c49;

    static void share(Context c, Event e, long end) {
        long now = System.currentTimeMillis();
        long rest = Math.abs(end - now);
        String time = rest / Countdown.DAY + " дн " + rest / 3_600_000 % 24 + " ч " + rest / 60_000 % 60 + " мин";
        String text = end > now ? "До «" + e.name + "» осталось " + time : "С «" + e.name + "» прошло " + time;
        c.startActivity(android.content.Intent.createChooser(new android.content.Intent(android.content.Intent.ACTION_SEND)
                .setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, text), null));
    }

    static int dp(Context c, float value) {
        return Math.round(value * c.getResources().getDisplayMetrics().density);
    }

    /** Screen width minus the 16dp margins: how wide the previews are. */
    static int previewWidth(Context c) {
        return c.getResources().getConfiguration().screenWidthDp - 32;
    }

    static GradientDrawable rounded(Context c, int color, float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(c, radiusDp));
        return d;
    }

    static TextView text(Context c, String value, float sp, int color) {
        TextView t = new TextView(c);
        t.setText(value);
        t.setTextSize(sp);
        t.setTextColor(color);
        return t;
    }

    static TextView title(Context c, String value, float sp) {
        TextView t = text(c, value, sp, TEXT);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    static Button button(Context c, String value, boolean primary, View.OnClickListener click) {
        Button b = new Button(c);
        b.setText(value);
        b.setAllCaps(false);
        b.setTextSize(16);
        b.setStateListAnimator(null);
        b.setTextColor(primary ? Color.BLACK : TEXT);
        GradientDrawable back = rounded(c, primary ? ACCENT : FIELD, 14);
        if (primary) {
            back.setOrientation(GradientDrawable.Orientation.LEFT_RIGHT);
            back.setColors(new int[]{0xff8ab4ff, 0xffc3a6ff});
        }
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33ffffff), back, null));
        b.setMinHeight(dp(c, 48));
        b.setPadding(dp(c, 16), dp(c, 8), dp(c, 16), dp(c, 8));
        b.setOnClickListener(click);
        return b;
    }

    static LinearLayout column(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    static LinearLayout card(Context c, LinearLayout parent, String heading) {
        LinearLayout card = column(c);
        GradientDrawable back = rounded(c, CARD, 22);
        back.setStroke(dp(c, 1), 0x1affffff);
        card.setBackground(back);
        card.setPadding(dp(c, 16), dp(c, 14), dp(c, 16), dp(c, 16));
        add(parent, card, 12);
        if (heading != null) {
            TextView t = title(c, heading.toUpperCase(), 13);
            t.setTextColor(ACCENT);
            t.setLetterSpacing(0.08f);
            add(card, t, 0);
        }
        return card;
    }

    static void add(LinearLayout parent, View child, int topDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(parent.getContext(), topDp);
        parent.addView(child, lp);
    }

    /** Keeps content clear of system bars and the keyboard (mandatory edge-to-edge on Android 15). */
    @SuppressWarnings("deprecation")
    static void screen(Activity a, View root) {
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xff151d3b, 0xff0b1020, 0xff0b1020}));
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            v.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                    insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            return insets;
        });
        a.setContentView(root);
    }
}
