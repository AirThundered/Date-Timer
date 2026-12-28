package dev.air.count;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.graphics.drawable.BitmapDrawable;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Locale;

/** Full screen countdown with milliseconds; a home screen widget can only update once a second. */
public class PreciseActivity extends Activity {
    private TextView title, days;
    /** Hours, minutes, seconds and milliseconds. */
    private final TextView[] parts = new TextView[4];
    private Event event;
    private long end;
    private boolean waiting;

    private final Runnable frame = new Runnable() {
        @Override
        public void run() {
            long now = System.currentTimeMillis();
            boolean up = event.countUp && !event.yearly && end <= now;
            long rest = up ? now - end : Math.max(0, end - now);
            long total = rest / Countdown.DAY;
            days.setText(rest == 0 && !up
                    ? (event.finishText.isEmpty() ? "Дождались! 🎉" : event.finishText)
                    : total + " " + Countdown.plural((int) (total % 100), "день", "дня", "дней"));
            two(parts[0], rest / 3_600_000 % 24);
            two(parts[1], rest / 60_000 % 60);
            two(parts[2], rest / 1000 % 60);
            parts[3].setText(String.format(Locale.US, "%03d", rest % 1000));
            if (waiting && now >= end) {
                waiting = false;
                days.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
                addContentView(new Confetti(PreciseActivity.this), new android.view.ViewGroup.LayoutParams(-1, -1));
            }
            if (rest > 0 || up) days.postOnAnimation(this);
        }
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        event = Event.fromBundle(getIntent().getExtras());
        end = state != null ? state.getLong("end") : event.target(System.currentTimeMillis());
        waiting = end > System.currentTimeMillis();
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        int id = getIntent().getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0);
        if (event.daily) event.theme = Theme.ofTheDay(System.currentTimeMillis(), id);
        int color = Theme.textColor(event);
        // Tiles are shaded against the text colour, so digits stay readable on any picture.
        int tile = Theme.isLight(color) ? 0x66000000 : 0x99ffffff;

        LinearLayout root = Ui.column(this);
        root.setGravity(Gravity.CENTER);
        int pad = Ui.dp(this, 16);
        root.setPadding(pad, pad, pad, pad);

        title = label(event.name, 26, color);
        Ui.add(root, title, 0);
        boolean up = event.countUp && !event.yearly && end <= System.currentTimeMillis();
        Ui.add(root, label(up ? "прошло" : "осталось", 14, color), 4);
        days = label("", 44, color);
        Ui.add(root, days, 12);

        LinearLayout row = new LinearLayout(this);
        String[] captions = {"часы", "минуты", "секунды", "мс"};
        for (int i = 0; i < parts.length; i++) {
            LinearLayout box = Ui.column(this);
            box.setBackground(Ui.rounded(this, tile, 18));
            box.setPadding(Ui.dp(this, 2), Ui.dp(this, 12), Ui.dp(this, 2), Ui.dp(this, 10));
            parts[i] = label("", 30, color);
            parts[i].setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
            parts[i].setMaxLines(1);
            // Digits shrink to fit on narrow screens.
            parts[i].setAutoSizeTextTypeUniformWithConfiguration(14, 34, 1, android.util.TypedValue.COMPLEX_UNIT_DIP);
            box.addView(parts[i], new LinearLayout.LayoutParams(-1, Ui.dp(this, 42)));
            Ui.add(box, label(captions[i], 11, color), 2);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, i == 3 ? 1.2f : 1);
            lp.setMargins(Ui.dp(this, 3), 0, Ui.dp(this, 3), 0);
            row.addView(box, lp);
        }
        Ui.add(root, row, 16);
        Ui.add(root, label(android.text.format.DateFormat.format("d MMMM yyyy, HH:mm:ss", up ? event.date : end)
                .toString(), 15, color), 16);
        Ui.add(root, Ui.button(this, "📤 Поделиться", false, v -> Ui.share(this, event, end)), 28);
        Ui.screen(this, root);

        android.util.DisplayMetrics screen = getResources().getDisplayMetrics();
        root.setBackground(new BitmapDrawable(getResources(), Theme.art(this, event, id,
                screen.widthPixels / 2, screen.heightPixels / 2, 0, -1, 0.5f)));
    }

    private TextView label(String value, float sp, int color) {
        TextView t = Ui.title(this, value, sp);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER);
        t.setShadowLayer(8, 0, 2, Theme.isLight(color) ? 0xaa000000 : 0xaaffffff);
        return t;
    }

    private static void two(TextView view, long value) {
        view.setText(String.format(Locale.US, "%02d", value));
    }

    @Override
    protected void onResume() {
        super.onResume();
        days.post(frame);
    }

    @Override
    protected void onPause() {
        days.removeCallbacks(frame);
        super.onPause();
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putLong("end", end);
    }
}
