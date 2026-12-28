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
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Lists the timers that are on the home screen. */
public class MainActivity extends Activity {
    @Override
    protected void onResume() {
        super.onResume();
        ScrollView scroll = new ScrollView(this);
        LinearLayout list = Ui.column(this);
        int pad = Ui.dp(this, 16);
        list.setPadding(pad, pad, pad, pad);
        scroll.addView(list);

        Ui.add(list, Ui.title(this, "Date Timer", 30), 8);
        int[] ids = Widget.ids(this);
        Ui.add(list, Ui.text(this, ids.length == 0 ? "Пока ни одного таймера" : "Нажми, чтобы изменить. Зажми для меню.",
                15, Ui.MUTED), 4);

        // Nearest events first, passed ones at the end.
        long now = System.currentTimeMillis();
        List<Integer> sorted = new ArrayList<>();
        for (int id : ids) sorted.add(id);
        sorted.sort(Comparator.comparingLong(id -> {
            long left = Event.load(this, id).target(now) - now;
            return left > 0 ? left : Long.MAX_VALUE;
        }));
        for (int id : sorted) {
            Widget.update(this, id);
            FrameLayout holder = new FrameLayout(this);
            View preview = Widget.views(this, Event.load(this, id), id, Ui.previewWidth(this), 160)
                    .apply(getApplicationContext(), holder);
            holder.addView(preview, new FrameLayout.LayoutParams(-1, Ui.dp(this, 160)));
            holder.setOnClickListener(v -> startActivity(new Intent(this, Settings.class)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)));
            holder.setOnLongClickListener(v -> {
                menu(id);
                return true;
            });
            Ui.add(list, holder, 14);
        }

        AppWidgetManager manager = AppWidgetManager.getInstance(this);
        if (manager.isRequestPinAppWidgetSupported()) {
            Ui.add(list, Ui.button(this, "+ Добавить виджет", true, v -> pin(manager)), 20);
        }
        Ui.add(list, Ui.text(this, "Или вручную: зажми пустое место рабочего стола → Виджеты → Date Timer.",
                13, Ui.MUTED), 12);
        Ui.screen(this, scroll);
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
