package dev.air.count;

import android.app.Activity;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;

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
        Ui.add(list, Ui.text(this, ids.length == 0 ? "Пока ни одного таймера" : "Нажми на таймер, чтобы изменить",
                15, Ui.MUTED), 4);

        for (int id : ids) {
            Widget.update(this, id);
            FrameLayout holder = new FrameLayout(this);
            View preview = Widget.views(this, Event.load(this, id), id, Ui.previewWidth(this), 160)
                    .apply(getApplicationContext(), holder);
            holder.addView(preview, new FrameLayout.LayoutParams(-1, Ui.dp(this, 160)));
            holder.setOnClickListener(v -> startActivity(new Intent(this, Settings.class)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)));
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

    private void pin(AppWidgetManager manager) {
        // The launcher adds the new widget id to this intent, so it has to be mutable.
        int flags = PendingIntent.FLAG_UPDATE_CURRENT
                | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
        PendingIntent configure = PendingIntent.getActivity(this, 0, new Intent(this, Settings.class), flags);
        manager.requestPinAppWidget(new ComponentName(this, Widget.class), null, configure);
    }
}
