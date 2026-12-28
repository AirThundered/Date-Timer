package dev.air.count;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.appwidget.AppWidgetManager;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ImageDecoder;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.NumberPicker;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.function.IntConsumer;

public class Settings extends Activity {
    private static final int PICK_PHOTO = 1;

    private int id;
    private Event event;
    private long savedDate;
    private boolean isNew;
    private FrameLayout preview;
    private TextView dateValue, timeValue, repeatValue;
    private View anniversaryBlock;
    private int shape;
    private LinearLayout themes, textColors, photoControls;
    private EditText nameField;
    private String original;
    private int tab;
    private final List<TextView> themeTiles = new ArrayList<>();
    private final List<Integer> tileThemes = new ArrayList<>();
    /** Preview shape in dp; 0 means the widget's real size. */
    private int previewWidth, previewHeight;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setResult(RESULT_CANCELED);
        id = getIntent().getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID);
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish();
            return;
        }
        setResult(RESULT_CANCELED, result());
        isNew = Event.prefs(this, id).getAll().isEmpty();
        int copyFrom = getIntent().getIntExtra("copyFrom", 0);
        if (isNew && copyFrom != 0 && !Event.prefs(this, copyFrom).getAll().isEmpty()) {
            duplicate(copyFrom);
            isNew = false;
        }
        Event stored = Event.load(this, id);
        savedDate = stored.date;
        if (state == null) {
            pendingFile().delete();
            event = stored;
        } else {
            event = Event.fromBundle(state);
        }
        tab = state == null ? 0 : state.getInt("tab");
        shape = state == null ? 0 : state.getInt("shape");
        applyShape(shape);
        original = state == null ? event.signature() : state.getString("original");
        build();
        render();
    }

    /** Saved right away, so that leaving the screen keeps the copy. */
    private void duplicate(int source) {
        Event copy = Event.load(this, source);
        if (copy.theme == Theme.PHOTO) {
            try {
                Files.copy(Event.photo(this, source).toPath(), Event.photo(this, id).toPath(),
                        StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException e) {
                Toast.makeText(this, "Не получилось скопировать фото", Toast.LENGTH_SHORT).show();
            }
        }
        copy.save(this, id);
        Widget.update(this, id);
        setResult(RESULT_OK, result());
    }

    private void build() {
        LinearLayout root = Ui.column(this);
        int pad = Ui.dp(this, 16);

        // Top bar: close, title, done.
        LinearLayout bar = row();
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(Ui.dp(this, 8), Ui.dp(this, 8), pad, 0);
        TextView close = Ui.text(this, "✕", 22, Ui.TEXT);
        close.setGravity(Gravity.CENTER);
        close.setContentDescription("Закрыть");
        close.setOnClickListener(v -> onBackPressed());
        bar.addView(close, new LinearLayout.LayoutParams(Ui.dp(this, 48), Ui.dp(this, 48)));
        TextView heading = Ui.title(this, isNew ? "Новый таймер" : "Настройка", 20);
        bar.addView(heading, new LinearLayout.LayoutParams(0, -2, 1));
        bar.addView(Ui.button(this, "Готово", true, v -> save()), new LinearLayout.LayoutParams(-2, -2));
        root.addView(bar);

        preview = new FrameLayout(this);
        preview.setBackground(Ui.rounded(this, 0xff060a16, 24));
        LinearLayout.LayoutParams previewParams = new LinearLayout.LayoutParams(-1, Ui.dp(this, 172));
        previewParams.setMargins(pad, Ui.dp(this, 8), pad, Ui.dp(this, 8));
        root.addView(preview, previewParams);

        LinearLayout shapes = choice(new String[]{"Мой", "Полоска", "Широкий", "Квадрат", "Высокий"}, shape, i -> {
            shape = i;
            applyShape(i);
            render();
        });
        LinearLayout.LayoutParams shapeParams = new LinearLayout.LayoutParams(-1, -2);
        shapeParams.setMargins(pad, 0, pad, 0);
        root.addView(shapes, shapeParams);

        ScrollView scroll = new ScrollView(this);
        LinearLayout content = Ui.column(this);
        content.setPadding(pad, 0, pad, pad);
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout[] pages = {Ui.column(this), Ui.column(this), Ui.column(this), Ui.column(this)};
        for (int j = 0; j < pages.length; j++) {
            pages[j].setVisibility(j == tab ? View.VISIBLE : View.GONE);
            Ui.add(content, pages[j], 0);
        }
        eventPage(pages[0]);
        backgroundPage(pages[1]);
        stylePage(pages[2]);
        morePage(pages[3]);
        root.addView(navigation(pages, scroll));
        Ui.screen(this, root);
    }

    /** Bottom tabs, within reach of the thumb. */
    private LinearLayout navigation(LinearLayout[] pages, ScrollView scroll) {
        String[] labels = {"🗓\nСобытие", "🖼\nФон", "✨\nСтиль", "🔔\nЕщё"};
        LinearLayout nav = row();
        nav.setBackgroundColor(Ui.CARD);
        nav.setPadding(Ui.dp(this, 8), Ui.dp(this, 6), Ui.dp(this, 8), Ui.dp(this, 6));
        TextView[] items = new TextView[labels.length];
        for (int i = 0; i < labels.length; i++) {
            final int index = i;
            TextView t = Ui.text(this, labels[i], 12, Ui.TEXT);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 6));
            t.setOnClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                tab = index;
                for (int j = 0; j < pages.length; j++) {
                    pages[j].setVisibility(j == index ? View.VISIBLE : View.GONE);
                    mark(items[j], j == index);
                }
                scroll.scrollTo(0, 0);
            });
            items[i] = t;
            mark(t, i == tab);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
            lp.setMargins(Ui.dp(this, 3), 0, Ui.dp(this, 3), 0);
            nav.addView(t, lp);
        }
        return nav;
    }

    private void mark(TextView item, boolean on) {
        item.setBackground(Ui.rounded(this, on ? 0x338ab4ff : 0, 16));
        item.setTextColor(on ? Ui.ACCENT : Ui.MUTED);
    }

    private void applyShape(int index) {
        int[][] sizes = {{0, 0}, {320, 70}, {320, 150}, {180, 180}, {120, 180}};
        previewWidth = sizes[index][0];
        previewHeight = sizes[index][1];
    }

    // Pages

    private static final String[] ICONS = {"🎄", "🎂", "☀️", "🏖️", "🎓", "🎒", "💰", "🎉", "❤️", "✈️", "🎮", "⚽",
            "🎸", "🚗", "🏠", "💼", "📚", "🔥", "⭐", "🎩"};

    private void eventPage(LinearLayout page) {
        LinearLayout what = Ui.card(this, page, null);
        LinearLayout line = row();
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.addView(Ui.button(this, "😀", false, v -> pickIcon()),
                new LinearLayout.LayoutParams(Ui.dp(this, 56), Ui.dp(this, 52)));
        nameField = field(event.name, "Название события");
        nameField.addTextChangedListener(watch(text -> {
            event.name = text;
            render();
        }));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
        lp.leftMargin = Ui.dp(this, 8);
        line.addView(nameField, lp);
        Ui.add(what, line, 0);

        LinearLayout when = Ui.card(this, page, "Когда");
        dateValue = setting(when, "📅", "Дата", v -> pickDate());
        timeValue = setting(when, "⏰", "Время", v -> pickTime());
        repeatValue = setting(when, "🔁", "Повтор", v -> pickRepeat());
        LinearLayout years = Ui.column(this);
        toggle(years, "Считать годы (сколько исполнится)", event.anniversary, on -> event.anniversary = on);
        Ui.add(years, Ui.text(this, "Выбери в дате год, с которого всё началось.", 13, Ui.MUTED), 0);
        anniversaryBlock = years;
        Ui.add(when, years, 4);

        LinearLayout quick = Ui.card(this, page, "Через сколько");
        LinearLayout chips = row();
        chip(chips, "Своё…", v -> pickOffset());
        chip(chips, "+1 час", v -> fromNow(0, 0, 1, 0));
        chip(chips, "+1 день", v -> inDays(1));
        chip(chips, "+7 дней", v -> inDays(7));
        chip(chips, "+30 дней", v -> inDays(30));
        chip(chips, "+100 дней", v -> inDays(100));
        chip(chips, "+1 год", v -> fromNow(12, 0, 0, 0));
        Ui.add(quick, scrolling(chips), 10);

        LinearLayout ready = Ui.card(this, page, "Готовые события");
        grid(ready, new String[]{"🎄 Новый год", "☀️ Лето", "🎒 1 сентября", "🎂 День рождения",
                "🎉 Пятница…", "💰 Зарплата"}, this::template);
    }

    private void backgroundPage(LinearLayout page) {
        LinearLayout tools = Ui.card(this, page, null);
        LinearLayout buttons = row();
        weighted(buttons, Ui.button(this, "🎲 Случайный", false, v -> randomTheme()), 1);
        weighted(buttons, Ui.button(this, "📋 С другого", false, v -> copyStyle()), 1);
        Ui.add(tools, buttons, 0);
        toggle(tools, "Новый фон каждый день", event.daily, on -> event.daily = on);

        photoControls = Ui.card(this, page, "Кадрирование фото");
        slider(photoControls, "По горизонтали", 0, 100, event.focusX, value -> event.focusX = value);
        slider(photoControls, "По вертикали", 0, 100, event.focusY, value -> event.focusY = value);
        photoControls.setVisibility(event.theme == Theme.PHOTO ? View.VISIBLE : View.GONE);

        LinearLayout look = Ui.card(this, page, "Все фоны");
        themes = Ui.column(this);
        Ui.add(look, themes, 10);
        fillThemes();
    }

    private void stylePage(LinearLayout page) {
        LinearLayout show = Ui.card(this, page, "Формат");
        int[] formats = {Event.MONTHS, Event.WEEKS, Event.DAYS, Event.HOURS};
        int selected = 0;
        for (int i = 0; i < formats.length; i++) if (formats[i] == event.units) selected = i;
        Ui.add(show, choice(new String[]{"Месяцы", "Недели", "Дни", "Часы"}, selected, i -> {
            event.units = formats[i];
            render();
        }), 10);
        toggle(show, "Дата события", event.showDate, on -> event.showDate = on);
        toggle(show, "Полоска прогресса", event.progress, on -> event.progress = on);
        toggle(show, "Процент пройденного", event.percent, on -> event.percent = on);
        toggle(show, "Плитки под цифрами", event.tiles, on -> event.tiles = on);
        Ui.add(show, Ui.text(this, "Дополнительно", 14, Ui.MUTED), 10);
        Ui.add(show, choice(new String[]{"Ничего", "Сколько снов", "Выходные"}, event.info, i -> {
            event.info = i;
            render();
        }), 6);

        LinearLayout text = Ui.card(this, page, "Текст");
        slider(text, "Размер", 70, 140, event.textScale, value -> event.textScale = value);
        Ui.add(text, Ui.text(this, "Цвет", 14, Ui.MUTED), 12);
        textColors = row();
        Ui.add(text, scrolling(textColors), 6);
        fillTextColors();
        Ui.add(text, Ui.text(this, "Положение на широком виджете", 14, Ui.MUTED), 14);
        Ui.add(text, choice(new String[]{"Авто", "Слева", "Центр", "Справа"}, event.align, i -> {
            event.align = i;
            render();
        }), 6);
        slider(text, "Затемнение фона", 0, 80, event.dim, value -> event.dim = value);
        Ui.add(text, Ui.button(this, "Сбросить стиль", false, v -> resetStyle()), 12);
    }

    private void morePage(LinearLayout page) {
        LinearLayout alerts = Ui.card(this, page, "Напоминания");
        alert(alerts, "Когда наступит", event.notify, on -> event.notify = on);
        alert(alerts, "За час", event.remindHour, on -> event.remindHour = on);
        alert(alerts, "За сутки", event.remind, on -> event.remind = on);
        alert(alerts, "За неделю", event.remindWeek, on -> event.remindWeek = on);
        alert(alerts, "Отсчёт всегда в шторке", event.pinned, on -> event.pinned = on);

        LinearLayout after = Ui.card(this, page, "Когда время вышло");
        toggle(after, "Считать, сколько прошло", event.countUp, on -> event.countUp = on);
        Ui.add(after, Ui.text(this, "Только без повтора. Дату можно выбрать и в прошлом.", 13, Ui.MUTED), 0);
        EditText finish = field(event.finishText, "Надпись (Дождались! 🎉)");
        finish.addTextChangedListener(watch(value -> event.finishText = value.trim()));
        Ui.add(after, finish, 10);

        LinearLayout tap = Ui.card(this, page, "Нажатие на виджет открывает");
        Ui.add(tap, choice(new String[]{"Настройки", "Точный отсчёт"}, event.tapPrecise ? 1 : 0,
                i -> event.tapPrecise = i == 1), 10);

        LinearLayout actions = Ui.card(this, page, null);
        Ui.add(actions, Ui.button(this, "⏱ Точный отсчёт с миллисекундами", false, v -> startActivity(
                new Intent(this, PreciseActivity.class).putExtras(event.toBundle())
                        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))), 0);
        Ui.add(actions, Ui.button(this, "📤 Поделиться", false,
                v -> Ui.share(this, event, event.target(System.currentTimeMillis()))), 8);
    }

    // Building blocks

    /** A tappable line: icon, name of the setting, its value. Returns the value view. */
    private TextView setting(LinearLayout parent, String icon, String label, View.OnClickListener click) {
        LinearLayout line = row();
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.setBackground(Ui.rounded(this, Ui.FIELD, 16));
        line.setPadding(Ui.dp(this, 14), Ui.dp(this, 10), Ui.dp(this, 14), Ui.dp(this, 10));
        line.setMinimumHeight(Ui.dp(this, 60));
        line.addView(Ui.text(this, icon, 22, Ui.TEXT), new LinearLayout.LayoutParams(Ui.dp(this, 40), -2));
        LinearLayout texts = Ui.column(this);
        Ui.add(texts, Ui.text(this, label, 12, Ui.MUTED), 0);
        TextView value = Ui.text(this, "", 17, Ui.TEXT);
        Ui.add(texts, value, 0);
        line.addView(texts, new LinearLayout.LayoutParams(0, -2, 1));
        line.addView(Ui.text(this, "›", 24, Ui.MUTED));
        line.setOnClickListener(click);
        Ui.add(parent, line, 8);
        return value;
    }

    /** Two equal tiles per row. */
    private void grid(LinearLayout parent, String[] labels, IntConsumer click) {
        LinearLayout current = null;
        for (int i = 0; i < labels.length; i++) {
            final int index = i;
            if (i % 2 == 0) {
                current = row();
                Ui.add(parent, current, 8);
            }
            weighted(current, Ui.button(this, labels[i], false, v -> click.accept(index)), 1);
        }
    }

    private void alert(LinearLayout parent, String label, boolean on, Toggle change) {
        toggle(parent, label, on, checked -> {
            change.set(checked);
            if (checked) askToNotify();
        });
    }

    private TextWatcher watch(java.util.function.Consumer<String> change) {
        return new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { }
            public void afterTextChanged(Editable s) {
                change.accept(s.toString());
            }
        };
    }

    private void pickIcon() {
        LinearLayout box = Ui.column(this);
        int pad = Ui.dp(this, 16);
        box.setPadding(pad, pad, pad, pad);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("Значок").setView(box).create();
        LinearLayout current = null;
        for (int i = 0; i < ICONS.length; i++) {
            final String icon = ICONS[i];
            if (i % 5 == 0) {
                current = row();
                Ui.add(box, current, 4);
            }
            TextView t = Ui.text(this, icon, 26, Ui.TEXT);
            t.setGravity(Gravity.CENTER);
            t.setOnClickListener(v -> {
                nameField.setText(icon + " " + withoutIcon(event.name));
                dialog.dismiss();
            });
            current.addView(t, new LinearLayout.LayoutParams(0, Ui.dp(this, 52), 1));
        }
        dialog.show();
    }

    private static String withoutIcon(String name) {
        for (String icon : ICONS) {
            if (name.startsWith(icon)) return name.substring(icon.length()).trim();
        }
        return name;
    }

    private static final String[] REPEATS = {"Не повторять", "Каждую неделю", "Каждый месяц", "Каждый год"};

    private int repeatIndex() {
        if (!event.yearly) return 0;
        return event.period == Countdown.WEEK ? 1 : event.period == Countdown.MONTH ? 2 : 3;
    }

    private void pickRepeat() {
        new AlertDialog.Builder(this)
                .setTitle("Повтор")
                .setSingleChoiceItems(REPEATS, repeatIndex(), (dialog, which) -> {
                    event.yearly = which != 0;
                    if (which != 0) {
                        event.period = which == 1 ? Countdown.WEEK : which == 2 ? Countdown.MONTH : Countdown.YEAR;
                    }
                    dialog.dismiss();
                    render();
                })
                .show();
    }

    private void template(int which) {
        Calendar now = Calendar.getInstance();
        if (which == 0) applyTemplate("🎄 Новый год", date(now.get(Calendar.YEAR), Calendar.JANUARY, 1, 0), Countdown.YEAR);
        if (which == 1) applyTemplate("☀️ Лето", date(now.get(Calendar.YEAR), Calendar.JUNE, 1, 0), Countdown.YEAR);
        if (which == 2) applyTemplate("🎒 1 сентября", date(now.get(Calendar.YEAR), Calendar.SEPTEMBER, 1, 0), Countdown.YEAR);
        if (which == 3 || which == 5) {
            new DatePickerDialog(this, (view, year, month, day) -> {
                if (which == 3) {
                    event.anniversary = true;
                    applyTemplate("🎂 День рождения", date(year, month, day, 0), Countdown.YEAR);
                    build();
                    render();
                } else {
                    applyTemplate("💰 Зарплата", date(year, month, day, 0), Countdown.MONTH);
                }
            }, now.get(Calendar.YEAR), now.get(Calendar.MONTH), now.get(Calendar.DAY_OF_MONTH)).show();
        }
        if (which == 4) {
            new android.app.TimePickerDialog(this, (view, hour, minute) -> {
                Calendar friday = date(now.get(Calendar.YEAR), now.get(Calendar.MONTH), now.get(Calendar.DAY_OF_MONTH), hour);
                friday.set(Calendar.MINUTE, minute);
                while (friday.get(Calendar.DAY_OF_WEEK) != Calendar.FRIDAY) friday.add(Calendar.DAY_OF_MONTH, 1);
                applyTemplate("🎉 Пятница", friday, Countdown.WEEK);
            }, 18, 0, true).show();
        }
    }

    private static Calendar date(int year, int month, int day, int hour) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(year, month, day, hour, 0, 0);
        return c;
    }

    private void applyTemplate(String title, Calendar when, int period) {
        event.date = when.getTimeInMillis();
        event.yearly = true;
        event.period = period;
        nameField.setText(title);
        render();
    }

    private void resetStyle() {
        event.textColor = 0;
        event.textScale = 100;
        event.dim = 0;
        event.align = Event.AUTO;
        event.tiles = true;
        build();
        render();
    }

    private void render() {
        long now = System.currentTimeMillis();
        long shown = event.yearly ? event.target(now) : event.date;
        dateValue.setText(DateFormat.format("d MMMM yyyy, EEEE", shown));
        timeValue.setText(DateFormat.format("HH:mm:ss", shown));
        repeatValue.setText(REPEATS[repeatIndex()]);
        anniversaryBlock.setVisibility(repeatIndex() == 3 ? View.VISIBLE : View.GONE);
        int[] real = Widget.size(this, id);
        int width = Math.min(Ui.previewWidth(this), previewWidth > 0 ? previewWidth : real[0]);
        int height = Math.min(172, previewHeight > 0 ? previewHeight : real[1]);
        preview.removeAllViews();
        preview.addView(Widget.views(this, event, id, width, height).apply(getApplicationContext(), preview),
                new FrameLayout.LayoutParams(Ui.dp(this, width), Ui.dp(this, height), Gravity.CENTER));
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (event.signature().equals(original)) {
            super.onBackPressed();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Сохранить изменения?")
                .setPositiveButton("Сохранить", (d, which) -> save())
                .setNegativeButton("Не сохранять", (d, which) -> finish())
                .setNeutralButton("Отмена", null)
                .show();
    }

    private void askToNotify() {
        if (!Alerts.allowed(this)) {
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
    }

    @Override
    public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
        if (results.length > 0 && results[0] != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "Без разрешения уведомления не придут. Включить можно в настройках телефона.",
                    Toast.LENGTH_LONG).show();
        }
    }

    private void copyStyle() {
        List<Integer> others = new ArrayList<>();
        List<String> names = new ArrayList<>();
        for (int other : Widget.ids(this)) {
            if (other == id || Event.prefs(this, other).getAll().isEmpty()) continue;
            others.add(other);
            names.add(Event.load(this, other).name);
        }
        if (others.isEmpty()) {
            Toast.makeText(this, "Других таймеров пока нет", Toast.LENGTH_SHORT).show();
            return;
        }
        new AlertDialog.Builder(this).setItems(names.toArray(new String[0]), (d, which) -> {
            Event from = Event.load(this, others.get(which));
            if (from.theme == Theme.PHOTO) {
                try {
                    Files.copy(Event.photo(this, others.get(which)).toPath(), pendingFile().toPath(),
                            StandardCopyOption.REPLACE_EXISTING);
                    event.pendingPhoto = pendingFile();
                } catch (IOException e) {
                    Toast.makeText(this, "Не получилось скопировать фото", Toast.LENGTH_SHORT).show();
                    return;
                }
            }
            event.theme = from.theme;
            event.background = from.background;
            event.textColor = from.textColor;
            event.textScale = from.textScale;
            event.dim = from.dim;
            event.align = from.align;
            event.focusX = from.focusX;
            event.focusY = from.focusY;
            event.daily = from.daily;
            build();
            render();
        }).show();
    }

    private void chip(LinearLayout row, String label, View.OnClickListener click) {
        Button b = Ui.button(this, label, false, click);
        b.setTextSize(14);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.rightMargin = Ui.dp(this, 8);
        row.addView(b, lp);
    }

    // Date and time

    private Calendar chosen() {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(event.yearly ? event.target(System.currentTimeMillis()) : event.date);
        return c;
    }

    private Calendar stored() {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(event.date);
        return c;
    }

    private void pickDate() {
        Calendar c = stored();
        new DatePickerDialog(this, (view, year, month, day) -> {
            c.set(year, month, day);
            event.date = c.getTimeInMillis();
            render();
        }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show();
    }

    private void pickTime() {
        Calendar c = stored();
        LinearLayout pickers = row();
        pickers.setGravity(Gravity.CENTER);
        NumberPicker hours = picker(pickers, 23, c.get(Calendar.HOUR_OF_DAY));
        NumberPicker minutes = picker(pickers, 59, c.get(Calendar.MINUTE));
        NumberPicker seconds = picker(pickers, 59, c.get(Calendar.SECOND));
        new AlertDialog.Builder(this)
                .setTitle("Часы : минуты : секунды")
                .setView(pickers)
                .setPositiveButton("ОК", (dialog, which) -> {
                    pickers.clearFocus(); // commits a value typed with the keyboard
                    c.set(Calendar.HOUR_OF_DAY, hours.getValue());
                    c.set(Calendar.MINUTE, minutes.getValue());
                    c.set(Calendar.SECOND, seconds.getValue());
                    c.set(Calendar.MILLISECOND, 0);
                    event.date = c.getTimeInMillis();
                    render();
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private NumberPicker picker(LinearLayout parent, int max, int value) {
        NumberPicker p = new NumberPicker(this);
        p.setMaxValue(max);
        p.setValue(value);
        p.setFormatter(n -> n < 10 ? "0" + n : String.valueOf(n));
        parent.addView(p);
        return p;
    }

    private void inDays(int days) {
        fromNow(0, days, 0, 0);
    }

    private void fromNow(int months, int days, int hours, int minutes) {
        shift(Calendar.getInstance(), months, days, hours, minutes);
    }

    /** A relative date is a one-off, so repeating is switched off. */
    private void shift(Calendar c, int months, int days, int hours, int minutes) {
        c.add(Calendar.MONTH, months);
        c.add(Calendar.DAY_OF_MONTH, days);
        c.add(Calendar.HOUR_OF_DAY, hours);
        c.add(Calendar.MINUTE, minutes);
        c.set(Calendar.MILLISECOND, 0);
        event.date = c.getTimeInMillis();
        event.yearly = false;
        render();
    }

    private void pickOffset() {
        LinearLayout box = Ui.column(this);
        int pad = Ui.dp(this, 20);
        box.setPadding(pad, pad / 2, pad, 0);
        String[] labels = {"Месяцы", "Дни", "Часы", "Минуты"};
        EditText[] inputs = new EditText[labels.length];
        for (int i = 0; i < labels.length; i++) {
            inputs[i] = field("", labels[i]);
            inputs[i].setInputType(InputType.TYPE_CLASS_NUMBER);
            Ui.add(box, inputs[i], 8);
        }
        new AlertDialog.Builder(this)
                .setTitle("Сколько прибавить")
                .setView(box)
                .setPositiveButton("От сейчас", (d, which) ->
                        shift(Calendar.getInstance(), amount(inputs[0]), amount(inputs[1]), amount(inputs[2]), amount(inputs[3])))
                .setNeutralButton("К дате", (d, which) ->
                        shift(chosen(), amount(inputs[0]), amount(inputs[1]), amount(inputs[2]), amount(inputs[3])))
                .setNegativeButton("Отмена", null)
                .show();
    }

    private int amount(EditText input) {
        String s = input.getText().toString();
        if (s.isEmpty()) return 0;
        // Capped so that a huge number cannot overflow the calendar.
        return s.length() > 5 ? 99_999 : Integer.parseInt(s);
    }

    // Look

    private void fillThemes() {
        themes.removeAllViews();
        themeTiles.clear();
        tileThemes.clear();
        for (int i = 0; i < Theme.NAMES.length; i++) {
            final int index = i;
            Event sample = new Event();
            sample.theme = i;
            tile(Theme.NAMES[i], sample, () -> chooseTheme(index));
        }
        Event custom = new Event();
        custom.theme = Theme.CUSTOM;
        custom.background = event.background;
        tile("Свой цвет", custom, () -> pickColor(event.background, color -> {
            event.background = color;
            fillThemes();
            chooseTheme(Theme.CUSTOM);
        }));
        Event photo = new Event();
        photo.theme = Theme.PHOTO;
        photo.pendingPhoto = event.pendingPhoto;
        tile("Фото", photo, this::choosePhoto);
        markTheme();
    }

    /** Three tiles per row. */
    private void tile(String label, Event sample, Runnable click) {
        int width = (Ui.previewWidth(this) - 48) / 3;
        Bitmap art = Theme.art(this, sample, id, Ui.dp(this, width), Ui.dp(this, 80), Ui.dp(this, 14), -1, 0.5f);
        TextView t = Ui.text(this, label, 12, Theme.textColor(sample));
        t.setGravity(Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM);
        t.setPadding(4, 0, 4, Ui.dp(this, 6));
        t.setShadowLayer(4, 0, 1, Theme.isLight(Theme.textColor(sample)) ? 0xcc000000 : 0xccffffff);
        t.setBackground(new BitmapDrawable(getResources(), art));
        t.setTag(label);
        t.setOnClickListener(v -> click.run());
        if (themeTiles.size() % 3 == 0) Ui.add(themes, row(), themeTiles.isEmpty() ? 0 : 8);
        LinearLayout current = (LinearLayout) themes.getChildAt(themes.getChildCount() - 1);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(this, width), Ui.dp(this, 80));
        lp.rightMargin = Ui.dp(this, 8);
        current.addView(t, lp);
        themeTiles.add(t);
        tileThemes.add(sample.theme);
    }

    private void markTheme() {
        for (int i = 0; i < themeTiles.size(); i++) {
            TextView t = themeTiles.get(i);
            t.setText(tileThemes.get(i) == event.theme ? "✓ " + t.getTag() : (String) t.getTag());
        }
    }

    private void randomTheme() {
        int[] pool = {0, 1, 2, 3, 4, 5, 6, 7, 8, 10, 12, 13, 14, 15, 16, 17, 18};
        int next = event.theme;
        while (next == event.theme) next = pool[(int) (Math.random() * pool.length)];
        chooseTheme(next);
    }

    private void chooseTheme(int theme) {
        event.theme = theme;
        markTheme();
        photoControls.setVisibility(theme == Theme.PHOTO ? View.VISIBLE : View.GONE);
        render();
    }

    private void fillTextColors() {
        textColors.removeAllViews();
        int[] colors = {0, 0xffffffff, 0xff111111, 0xffffd36a, 0xff80ffbf, 0xff8ad8ff, 0xffff9ec4, 0xffc9a8ff};
        for (int color : colors) {
            swatch(color, color == 0 ? "A" : "", color == event.textColor, () -> setTextColor(color));
        }
        swatch(0, "+", false, () -> pickColor(event.textColor == 0 ? Color.WHITE : event.textColor,
                this::setTextColor));
    }

    private void swatch(int color, String label, boolean selected, Runnable click) {
        TextView t = Ui.text(this, selected && color != 0 ? "✓" : label, 18,
                color != 0 && Theme.isLight(color) ? Color.BLACK : Ui.TEXT);
        t.setGravity(Gravity.CENTER);
        GradientDrawable circle = Ui.rounded(this, color == 0 ? Ui.FIELD : color, 22);
        circle.setStroke(Ui.dp(this, selected ? 3 : 1), selected ? Ui.ACCENT : Ui.MUTED);
        t.setBackground(circle);
        t.setContentDescription(color == 0 ? (label.equals("A") ? "Цвет темы" : "Другой цвет")
                : "Цвет " + Integer.toHexString(color));
        t.setOnClickListener(v -> click.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(this, 44), Ui.dp(this, 44));
        lp.rightMargin = Ui.dp(this, 8);
        textColors.addView(t, lp);
    }

    private void setTextColor(int color) {
        event.textColor = color;
        fillTextColors();
        render();
    }

    /** Hue, saturation and brightness sliders, so nobody has to type HEX codes. */
    private void pickColor(int start, IntConsumer done) {
        float[] hsv = new float[3];
        Color.colorToHSV(start, hsv);
        LinearLayout box = Ui.column(this);
        int pad = Ui.dp(this, 20);
        box.setPadding(pad, pad, pad, 0);
        TextView sample = new TextView(this);
        sample.setHeight(Ui.dp(this, 56));
        sample.setBackground(Ui.rounded(this, Color.HSVToColor(hsv), 14));
        Ui.add(box, sample, 0);
        String[] labels = {"Оттенок", "Насыщенность", "Яркость"};
        int[] max = {359, 100, 100};
        for (int i = 0; i < 3; i++) {
            final int channel = i;
            Ui.add(box, Ui.text(this, labels[i], 13, Ui.MUTED), 12);
            SeekBar bar = new SeekBar(this);
            bar.setMax(max[i]);
            bar.setProgress(Math.round(i == 0 ? hsv[0] : hsv[i] * 100));
            bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                public void onProgressChanged(SeekBar s, int value, boolean fromUser) {
                    hsv[channel] = channel == 0 ? value : value / 100f;
                    sample.setBackground(Ui.rounded(Settings.this, Color.HSVToColor(hsv), 14));
                }
                public void onStartTrackingTouch(SeekBar s) { }
                public void onStopTrackingTouch(SeekBar s) { }
            });
            Ui.add(box, bar, 4);
        }
        new AlertDialog.Builder(this)
                .setView(box)
                .setPositiveButton("ОК", (dialog, which) -> done.accept(Color.HSVToColor(hsv)))
                .setNegativeButton("Отмена", null)
                .show();
    }

    // Photo

    private File pendingFile() {
        return new File(getFilesDir(), "photo_" + id + "_new.jpg");
    }

    private void choosePhoto() {
        Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("image/*");
        startActivityForResult(pick, PICK_PHOTO);
    }

    @Override
    protected void onActivityResult(int request, int code, Intent data) {
        if (request != PICK_PHOTO || code != RESULT_OK || data == null || data.getData() == null) return;
        try (FileOutputStream out = new FileOutputStream(pendingFile())) {
            Bitmap photo = decode(data.getData());
            if (photo == null) throw new IOException("not an image");
            photo.compress(Bitmap.CompressFormat.JPEG, 90, out);
            event.pendingPhoto = pendingFile();
            fillThemes();
            chooseTheme(Theme.PHOTO);
        } catch (IOException | RuntimeException e) {
            Toast.makeText(this, "Не получилось открыть это фото", Toast.LENGTH_SHORT).show();
        }
    }

    /** Loads a picture scaled down to widget size. */
    private Bitmap decode(Uri uri) throws IOException {
        final int limit = 1000;
        if (Build.VERSION.SDK_INT >= 28) {
            // ImageDecoder also applies the camera's rotation flag.
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(getContentResolver(), uri),
                    (decoder, info, source) -> {
                        decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                        int longest = Math.max(info.getSize().getWidth(), info.getSize().getHeight());
                        if (longest > limit) decoder.setTargetSampleSize((longest + limit - 1) / limit);
                    });
        }
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            BitmapFactory.decodeStream(in, null, options);
        }
        options.inSampleSize = Math.max(1, Math.max(options.outWidth, options.outHeight) / limit);
        options.inJustDecodeBounds = false;
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            return BitmapFactory.decodeStream(in, null, options);
        }
    }

    // Saving

    private Intent result() {
        return new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id);
    }

    private void save() {
        boolean dateChanged = isNew || event.date != savedDate;
        if (!event.yearly && !event.countUp && dateChanged && event.date <= System.currentTimeMillis()) {
            Toast.makeText(this, "Выбери дату в будущем", Toast.LENGTH_SHORT).show();
            return;
        }
        if (dateChanged) event.created = System.currentTimeMillis();
        event.name = event.name.trim().isEmpty() ? "Событие" : event.name.trim();
        if (event.theme != Theme.PHOTO) {
            pendingFile().delete();
            Event.photo(this, id).delete();
        } else if (event.pendingPhoto != null && !event.pendingPhoto.renameTo(Event.photo(this, id))) {
            Toast.makeText(this, "Не получилось сохранить фото", Toast.LENGTH_SHORT).show();
            return;
        }
        event.pendingPhoto = null;
        event.save(this, id);
        Widget.update(this, id);
        setResult(RESULT_OK, result());
        finish();
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putAll(event.toBundle());
        state.putString("original", original);
        state.putInt("tab", tab);
        state.putInt("shape", shape);
    }

    @Override
    protected void onDestroy() {
        if (isFinishing()) pendingFile().delete();
        super.onDestroy();
    }

    // Widgets of this screen

    private EditText field(String value, String hint) {
        EditText e = new EditText(this);
        e.setSingleLine();
        e.setText(value);
        e.setHint(hint);
        e.setTextColor(Ui.TEXT);
        e.setHintTextColor(Ui.MUTED);
        e.setBackground(Ui.rounded(this, Ui.FIELD, 14));
        int pad = Ui.dp(this, 14);
        e.setPadding(pad, pad, pad, pad);
        return e;
    }

    private LinearLayout row() {
        return new LinearLayout(this);
    }

    private void weighted(LinearLayout row, Button b, int weight) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, weight);
        if (row.getChildCount() > 0) lp.leftMargin = Ui.dp(this, 8);
        b.setPadding(Ui.dp(this, 6), Ui.dp(this, 8), Ui.dp(this, 6), Ui.dp(this, 8));
        b.setTextSize(14);
        row.addView(b, lp);
    }

    private HorizontalScrollView scrolling(LinearLayout row) {
        HorizontalScrollView h = new HorizontalScrollView(this);
        h.setHorizontalScrollBarEnabled(false);
        h.addView(row);
        return h;
    }

    private interface Toggle {
        void set(boolean on);
    }

    /** A segmented control: one of several options is selected. */
    private LinearLayout choice(String[] labels, int selected, IntConsumer change) {
        LinearLayout r = row();
        r.setBackground(Ui.rounded(this, Ui.FIELD, 16));
        int pad = Ui.dp(this, 3);
        r.setPadding(pad, pad, pad, pad);
        List<Button> buttons = new ArrayList<>();
        for (int i = 0; i < labels.length; i++) {
            final int index = i;
            Button b = Ui.button(this, labels[i], false, v -> {
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                for (int j = 0; j < buttons.size(); j++) select(buttons.get(j), j == index);
                change.accept(index);
            });
            r.addView(b, new LinearLayout.LayoutParams(0, -2, 1));
            b.setTextSize(13);
            b.setMinWidth(0);
            b.setMinimumWidth(0);
            b.setPadding(2, Ui.dp(this, 6), 2, Ui.dp(this, 6));
            b.setMinHeight(Ui.dp(this, 40));
            b.setMinimumHeight(Ui.dp(this, 40));
            select(b, i == selected);
            buttons.add(b);
        }
        return r;
    }

    private void select(Button b, boolean on) {
        b.setBackground(Ui.rounded(this, on ? Ui.ACCENT : 0, 13));
        b.setTextColor(on ? Color.BLACK : Ui.TEXT);
    }

    private void slider(LinearLayout parent, String label, int min, int max, int value, IntConsumer change) {
        Ui.add(parent, Ui.text(this, label, 14, Ui.MUTED), 12);
        TextView caption = (TextView) parent.getChildAt(parent.getChildCount() - 1);
        caption.setText(label + " · " + value + "%");
        SeekBar bar = new SeekBar(this);
        bar.setThumbTintList(ColorStateList.valueOf(Ui.ACCENT));
        bar.setProgressTintList(ColorStateList.valueOf(Ui.ACCENT));
        bar.setMax(max - min);
        bar.setProgress(value - min);
        bar.setContentDescription(label);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                if (fromUser) change.accept(min + progress);
                caption.setText(label + " · " + (min + progress) + "%");
                if (fromUser) render();
            }
            public void onStartTrackingTouch(SeekBar s) { }
            public void onStopTrackingTouch(SeekBar s) { }
        });
        Ui.add(parent, bar, 4);
    }

    private Switch toggle(LinearLayout parent, String label, boolean on, Toggle change) {
        Switch s = new Switch(this);
        s.setText(label);
        s.setTextColor(Ui.TEXT);
        s.setTextSize(15);
        s.setChecked(on);
        int[][] states = {{android.R.attr.state_checked}, {}};
        s.setThumbTintList(new ColorStateList(states, new int[]{Ui.ACCENT, 0xffc7cede}));
        s.setTrackTintList(new ColorStateList(states, new int[]{Ui.ACCENT, 0xff6a7596}));
        s.setMinHeight(Ui.dp(this, 44));
        s.setOnCheckedChangeListener((view, checked) -> {
            change.set(checked);
            render();
        });
        Ui.add(parent, s, 8);
        return s;
    }
}
