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
    private TextView days, clock;
    private Event event;
    private long end;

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
            clock.setText(String.format(Locale.US, "%02d:%02d:%02d.%03d",
                    rest / 3_600_000 % 24, rest / 60_000 % 60, rest / 1000 % 60, rest % 1000));
            if (rest > 0 || up) clock.postOnAnimation(this);
        }
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        event = Event.fromBundle(getIntent().getExtras());
        end = state != null ? state.getLong("end") : event.target(System.currentTimeMillis());
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        LinearLayout root = Ui.column(this);
        root.setGravity(Gravity.CENTER);
        TextView name = Ui.title(this, event.name, 24);
        days = Ui.title(this, "", 40);
        clock = Ui.title(this, "", 44);
        clock.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        // Fits the line on narrow screens and with a large system font.
        clock.setAutoSizeTextTypeUniformWithConfiguration(20, 48, 1, android.util.TypedValue.COMPLEX_UNIT_DIP);
        clock.setMaxLines(1);
        for (TextView t : new TextView[]{name, days, clock}) {
            t.setGravity(Gravity.CENTER);
            Ui.add(root, t, 12);
        }
        Ui.add(root, Ui.button(this, "Поделиться", false, v -> share()), 24);
        int pad = Ui.dp(this, 16);
        root.setPadding(pad, pad, pad, pad);
        Ui.screen(this, root);

        int id = getIntent().getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0);
        if (event.daily) event.theme = Theme.ofTheDay(System.currentTimeMillis(), id);
        android.util.DisplayMetrics screen = getResources().getDisplayMetrics();
        root.setBackground(new BitmapDrawable(getResources(), Theme.art(this, event, id,
                screen.widthPixels / 2, screen.heightPixels / 2, 0, -1, 0.5f)));
        int color = Theme.textColor(event);
        for (TextView t : new TextView[]{name, days, clock}) {
            t.setTextColor(color);
            t.setShadowLayer(8, 0, 2, Theme.isLight(color) ? 0xaa000000 : 0xaaffffff);
        }
    }

    private void share() {
        long now = System.currentTimeMillis();
        long rest = Math.abs(end - now);
        String time = rest / Countdown.DAY + " дн " + rest / 3_600_000 % 24 + " ч " + rest / 60_000 % 60 + " мин";
        String text = end > now ? "До «" + event.name + "» осталось " + time : "С «" + event.name + "» прошло " + time;
        startActivity(Intent.createChooser(
                new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null));
    }

    @Override
    protected void onResume() {
        super.onResume();
        clock.post(frame);
    }

    @Override
    protected void onPause() {
        clock.removeCallbacks(frame);
        super.onPause();
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putLong("end", end);
    }
}
