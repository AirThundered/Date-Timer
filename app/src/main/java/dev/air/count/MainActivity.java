package dev.air.count;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Lists the timers that are on the home screen. */
public class MainActivity extends Activity {
    @Override
    protected void onResume() {
        super.onResume();
        int pad = Ui.dp(this, 16);
        LinearLayout root = Ui.column(this);
        ScrollView scroll = new ScrollView(this);
        LinearLayout list = Ui.column(this);
        list.setPadding(pad, pad, pad, pad);
        scroll.addView(list);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        long now = System.currentTimeMillis();
        List<Integer> sorted = new ArrayList<>();
        for (int id : Widget.ids(this)) sorted.add(id);
        // Nearest events first, passed ones at the end.
        sorted.sort(Comparator.comparingLong(id -> {
            long left = Event.load(this, id).target(now) - now;
            return left > 0 ? left : Long.MAX_VALUE;
        }));

        Ui.add(list, Ui.title(this, "Мои таймеры", 30), 8);
        Ui.add(list, Ui.text(this, summary(sorted, now), 15, Ui.MUTED), 4);

        if (sorted.isEmpty()) empty(list);
        for (int i = 0; i < sorted.size(); i++) {
            if (i == 0) section(list, "Ближайший");
            if (i == 1) section(list, "Остальные");
            card(list, sorted.get(i), i == 0 ? 200 : 132);
        }

        AppWidgetManager manager = AppWidgetManager.getInstance(this);
        if (manager.isRequestPinAppWidgetSupported()) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Ui.dp(this, 56));
            lp.setMargins(pad, Ui.dp(this, 8), pad, Ui.dp(this, 12));
            root.addView(Ui.button(this, "+ Новый таймер", true, v -> pin(manager)), lp);
        } else {
            Ui.add(list, Ui.text(this, "Добавить: зажми пустое место рабочего стола → Виджеты → Date Timer.",
                    14, Ui.MUTED), 16);
        }
        Ui.screen(this, root);
    }

    private String summary(List<Integer> sorted, long now) {
        if (sorted.isEmpty()) return "Здесь появятся твои отсчёты";
        Event first = Event.load(this, sorted.get(0));
        long left = first.target(now) - now;
        if (first.arrived(now)) return "Сегодня: " + first.name + " 🎉";
        if (left <= 0) return "Всё уже наступило";
        int days = (int) (left / Countdown.DAY);
        return first.name + (days > 0
                ? " через " + days + " " + Countdown.plural(days, "день", "дня", "дней")
                : " меньше чем через сутки");
    }

    private void section(LinearLayout list, String title) {
        TextView t = Ui.title(this, title.toUpperCase(), 13);
        t.setTextColor(Ui.ACCENT);
        t.setLetterSpacing(0.08f);
        Ui.add(list, t, 22);
    }

    private void card(LinearLayout list, int id, int height) {
        Widget.update(this, id);
        FrameLayout holder = new FrameLayout(this);
        View preview = Widget.views(this, Event.load(this, id), id, Ui.previewWidth(this), height)
                .apply(getApplicationContext(), holder);
        holder.addView(preview, new FrameLayout.LayoutParams(-1, Ui.dp(this, height)));
        holder.setOnClickListener(v -> startActivity(new Intent(this, Settings.class)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)));
        holder.setOnLongClickListener(v -> {
            menu(id);
            return true;
        });
        // A visible way into the menu, for those who do not think of holding the card.
        TextView more = Ui.text(this, "⋯", 20, 0xffffffff);
        more.setGravity(Gravity.CENTER);
        more.setBackground(Ui.rounded(this, 0x66000000, 18));
        more.setContentDescription("Действия");
        more.setOnClickListener(v -> menu(id));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(Ui.dp(this, 36), Ui.dp(this, 36),
                Gravity.TOP | Gravity.END);
        lp.setMargins(0, Ui.dp(this, 8), Ui.dp(this, 8), 0);
        holder.addView(more, lp);
        Ui.add(list, holder, 10);
    }

    private void empty(LinearLayout list) {
        LinearLayout box = Ui.card(this, list, null);
        TextView icon = Ui.text(this, "⏳", 56, Ui.TEXT);
        icon.setGravity(Gravity.CENTER);
        Ui.add(box, icon, 16);
        TextView title = Ui.title(this, "Чего ждём?", 22);
        title.setGravity(Gravity.CENTER);
        Ui.add(box, title, 8);
        TextView hint = Ui.text(this, "Каникулы, день рождения, Новый год. Нажми «Новый таймер» внизу.",
                15, Ui.MUTED);
        hint.setGravity(Gravity.CENTER);
        Ui.add(box, hint, 8);
    }

    private void menu(int id) {
        Event e = Event.load(this, id);
        AppWidgetManager manager = AppWidgetManager.getInstance(this);
        String[] items = {"Изменить", "Точный отсчёт", "Поделиться", "Дублировать"};
        new AlertDialog.Builder(this).setTitle(e.name).setItems(items, (dialog, which) -> {
            if (which == 0) {
                startActivity(new Intent(this, Settings.class).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id));
            } else if (which == 1) {
                startActivity(new Intent(this, PreciseActivity.class).putExtras(e.toBundle())
                        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id));
            } else if (which == 2) {
                Ui.share(this, e, e.target(System.currentTimeMillis()));
            } else if (manager.isRequestPinAppWidgetSupported()) {
                Intent copy = new Intent(this, Settings.class).putExtra("copyFrom", id)
                        .setData(Uri.parse("timer://copy/" + id));
                int flags = PendingIntent.FLAG_UPDATE_CURRENT
                        | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
                manager.requestPinAppWidget(new ComponentName(this, Widget.class), null,
                        PendingIntent.getActivity(this, id, copy, flags));
            } else {
                Toast.makeText(this, "Лаунчер не даёт добавить виджет из приложения", Toast.LENGTH_LONG).show();
            }
        }).show();
    }

    private void pin(AppWidgetManager manager) {
        // The launcher adds the new widget id to this intent, so it has to be mutable.
        int flags = PendingIntent.FLAG_UPDATE_CURRENT
                | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
        PendingIntent configure = PendingIntent.getActivity(this, 0, new Intent(this, Settings.class), flags);
        manager.requestPinAppWidget(new ComponentName(this, Widget.class), null, configure);
    }
}
