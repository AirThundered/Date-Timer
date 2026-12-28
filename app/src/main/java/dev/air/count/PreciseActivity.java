package dev.air.count;

import android.app.Activity;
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
            long rest = Math.max(0, end - System.currentTimeMillis());
            long total = rest / Countdown.DAY;
            days.setText(rest == 0
                    ? (event.finishText.isEmpty() ? "Дождались! 🎉" : event.finishText)
                    : total + " " + Countdown.plural((int) (total % 100), "день", "дня", "дней"));
            clock.setText(String.format(Locale.US, "%02d:%02d:%02d.%03d",
                    rest / 3_600_000 % 24, rest / 60_000 % 60, rest / 1000 % 60, rest % 1000));
            if (rest > 0) clock.postOnAnimation(this);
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
        int pad = Ui.dp(this, 16);
        root.setPadding(pad, pad, pad, pad);
        Ui.screen(this, root);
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
