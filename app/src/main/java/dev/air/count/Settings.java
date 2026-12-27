package dev.air.count;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.appwidget.AppWidgetManager;
import android.content.Intent;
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
import android.text.TextWatcher;
import android.text.format.DateFormat;
import android.view.Gravity;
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
import java.util.Calendar;
import java.util.function.IntConsumer;

public class Settings extends Activity {
    private static final int PICK_PHOTO = 1;

    private int id;
    private Event event;
    private long savedDate;
    private boolean isNew;
    private FrameLayout preview;
    private Button dateButton, timeButton;
    private LinearLayout themes, textColors;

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
        Event stored = Event.load(this, id);
        savedDate = stored.date;
        if (state == null) {
            pendingFile().delete();
            event = stored;
        } else {
            event = Event.fromBundle(state);
        }
        build();
        render();
    }

    private void build() {
        LinearLayout root = Ui.column(this);
        int pad = Ui.dp(this, 16);

        preview = new FrameLayout(this);
        LinearLayout.LayoutParams previewParams = new LinearLayout.LayoutParams(-1, Ui.dp(this, 170));
        previewParams.setMargins(pad, pad, pad, Ui.dp(this, 8));
        root.addView(preview, previewParams);

        ScrollView scroll = new ScrollView(this);
        LinearLayout content = Ui.column(this);
        content.setPadding(pad, 0, pad, pad);
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout what = Ui.card(this, content, "Событие");
        EditText name = field(event.name, "Название события");
        name.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { }
            public void afterTextChanged(Editable s) {
                event.name = s.toString();
                render();
            }
        });
        Ui.add(what, name, 8);

        LinearLayout when = row();
        dateButton = Ui.button(this, "", false, v -> pickDate());
        timeButton = Ui.button(this, "", false, v -> pickTime());
        weighted(when, dateButton, 3);
        weighted(when, timeButton, 2);
        Ui.add(what, when, 8);

        LinearLayout quick = row();
        weighted(quick, Ui.button(this, "Новый год", false, v -> newYear()), 1);
        weighted(quick, Ui.button(this, "+7 дней", false, v -> inDays(7)), 1);
        weighted(quick, Ui.button(this, "+100 дней", false, v -> inDays(100)), 1);
        Ui.add(what, quick, 8);
        toggle(what, "Повторять каждый год", event.yearly, on -> event.yearly = on);

        LinearLayout look = Ui.card(this, content, "Фон");
        themes = row();
        Ui.add(look, scrolling(themes), 10);
        Ui.add(look, Ui.text(this, "Цвет текста", 14, Ui.MUTED), 14);
        textColors = row();
        Ui.add(look, scrolling(textColors), 6);
        fillThemes();
        fillTextColors();

        LinearLayout show = Ui.card(this, content, "Что показывать");
        toggle(show, "Месяцы (иначе всё в днях)", event.months, on -> event.months = on);
        toggle(show, "Полоску прогресса", event.progress, on -> event.progress = on);
        toggle(show, "Дату события", event.showDate, on -> event.showDate = on);
        Ui.add(show, Ui.text(this, "Дата и полоска видны, только если виджет достаточно большой.", 13, Ui.MUTED), 8);

        Button save = Ui.button(this, "Сохранить", true, v -> save());
        LinearLayout.LayoutParams saveParams = new LinearLayout.LayoutParams(-1, -2);
        saveParams.setMargins(pad, Ui.dp(this, 8), pad, Ui.dp(this, 12));
        root.addView(save, saveParams);
        Ui.screen(this, root);
    }

    private void render() {
        long now = System.currentTimeMillis();
        long shown = event.yearly ? event.target(now) : event.date;
        dateButton.setText(DateFormat.format("d MMMM yyyy", shown));
        timeButton.setText(DateFormat.format("HH:mm:ss", shown));
        preview.removeAllViews();
        preview.addView(Widget.views(this, event, id, Ui.previewWidth(this), 170).apply(getApplicationContext(), preview));
    }

    // Date and time

    private Calendar chosen() {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(event.yearly ? event.target(System.currentTimeMillis()) : event.date);
        return c;
    }

    private void pickDate() {
        Calendar c = chosen();
        new DatePickerDialog(this, (view, year, month, day) -> {
            c.set(year, month, day);
            event.date = c.getTimeInMillis();
            render();
        }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show();
    }

    private void pickTime() {
        Calendar c = chosen();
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

    private void newYear() {
        Calendar c = Calendar.getInstance();
        int year = c.get(Calendar.YEAR) + 1;
        c.clear();
        c.set(year, Calendar.JANUARY, 1);
        event.date = c.getTimeInMillis();
        render();
    }

    private void inDays(int days) {
        Calendar c = Calendar.getInstance();
        c.add(Calendar.DAY_OF_MONTH, days);
        c.set(Calendar.MILLISECOND, 0);
        event.date = c.getTimeInMillis();
        render();
    }

    // Look

    private void fillThemes() {
        themes.removeAllViews();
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
            chooseTheme(Theme.CUSTOM);
        }));
        Event photo = new Event();
        photo.theme = Theme.PHOTO;
        photo.pendingPhoto = event.pendingPhoto;
        tile("Фото", photo, this::choosePhoto);
    }

    private void tile(String label, Event sample, Runnable click) {
        Bitmap art = Theme.art(this, sample, id, Ui.dp(this, 96), Ui.dp(this, 64), Ui.dp(this, 14), -1);
        TextView t = Ui.text(this, label, 13, Theme.textColor(sample));
        t.setGravity(Gravity.CENTER);
        t.setBackground(new BitmapDrawable(getResources(), art));
        if (sample.theme == event.theme) t.setText("✓ " + label);
        t.setOnClickListener(v -> click.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(this, 96), Ui.dp(this, 64));
        lp.rightMargin = Ui.dp(this, 8);
        themes.addView(t, lp);
    }

    private void chooseTheme(int theme) {
        event.theme = theme;
        fillThemes();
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
        if (!event.yearly && dateChanged && event.date <= System.currentTimeMillis()) {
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

    private void toggle(LinearLayout parent, String label, boolean on, Toggle change) {
        Switch s = new Switch(this);
        s.setText(label);
        s.setTextColor(Ui.TEXT);
        s.setTextSize(15);
        s.setChecked(on);
        s.setMinHeight(Ui.dp(this, 44));
        s.setOnCheckedChangeListener((view, checked) -> {
            change.set(checked);
            render();
        });
        Ui.add(parent, s, 8);
    }
}
