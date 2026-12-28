package dev.air.count;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Chooses text size and line breaks so that everything stays inside the widget. Plain Java. */
final class Fit {
    static final float MIN_SCALE = 0.6f;
    static final int MAX_LINES = 3;

    final float scale;
    final String text;
    final int lines;

    private Fit(float scale, List<String> lines) {
        this.scale = scale;
        this.lines = lines.size();
        this.text = String.join("\n", lines);
    }

    /** Height in dp, at scale 1, of everything inside the widget's padding. */
    static float height(boolean numbers, float clock, int lines) {
        return 19 + (numbers ? 61 : 0) + clock + (lines > 0 ? 2 + 14 * lines : 0);
    }

    static int characters(int widthDp, float scale) {
        return Math.max(1, (int) (widthDp / (11 * scale * 0.56f)));
    }

    /** Joins items with dots, starting a new line when the next one would not fit. */
    static List<String> pack(String[] items, int maxCharacters) {
        List<String> lines = new ArrayList<>();
        for (String item : items) {
            int last = lines.size() - 1;
            if (last >= 0 && lines.get(last).length() + 3 + item.length() <= maxCharacters) {
                lines.set(last, lines.get(last) + " · " + item);
            } else {
                lines.add(item);
            }
        }
        return lines;
    }

    /**
     * @param items    info under the clock, most important first
     * @param brief    shorter wording of the same items
     * @param wanted   the text scale to use if there is room
     * @param heightDp room for text
     */
    static Fit of(String[] items, String[] brief, float wanted, int widthDp, int heightDp,
                  boolean numbers, float clock) {
        for (int count = items.length; count >= 0; count--) {
            // Biggest text wins; at equal size the full wording and then fewer lines are preferred.
            Fit best = null;
            for (String[] wording : new String[][]{items, brief}) {
                for (int n = 0; n <= MAX_LINES; n++) {
                    float scale = Math.min(wanted, heightDp / height(numbers, clock, n));
                    if (scale < MIN_SCALE) break;
                    List<String> lines = pack(Arrays.copyOf(wording, count), characters(widthDp, scale));
                    if (lines.size() <= n && fits(lines, characters(widthDp, scale))
                            && (best == null || scale > best.scale + 0.001f)) {
                        best = new Fit(scale, lines);
                    }
                }
            }
            if (best != null) return best;
        }
        return new Fit(Math.min(wanted, Math.max(0.5f, heightDp / height(numbers, clock, 0))), new ArrayList<>());
    }

    /** Where the clock goes in a one-row widget, and how big the row may be. */
    static final class Row {
        final float scale;
        final boolean clockBelow, shortWords, clock;

        private Row(float scale, boolean clockBelow, boolean shortWords, boolean clock) {
            this.scale = scale;
            this.clockBelow = clockBelow;
            this.shortWords = shortWords;
            this.clock = clock;
        }
    }

    /** Estimated dp width of the number tiles at scale 1, without their fixed padding. */
    static float tilesText(int[] numbers, String[] words) {
        float width = 0;
        for (int i = 0; i < numbers.length; i++) {
            if (numbers[i] > 0) width += String.valueOf(numbers[i]).length() * 11f + words[i].length() * 6f;
        }
        return width;
    }

    /** Padding, margins and the gap between number and word, which do not scale. */
    static float tilesFixed(int[] numbers) {
        float width = 0;
        for (int n : numbers) if (n > 0) width += 21;
        return width;
    }

    static float clockText(int characters) {
        return characters * 10.5f;
    }

    /**
     * @param wanted    preferred text scale
     * @param available dp of width for the row
     * @param clockLength number of characters in the running clock
     */
    static Row row(int[] numbers, String[] words, String[] shortWords, int clockLength,
                   float wanted, int available, int heightDp) {
        float fixed = tilesFixed(numbers), clock = clockText(clockLength);
        float tiles = tilesText(numbers, words);
        // Everything side by side.
        if (tiles * wanted + fixed + clock * wanted + 8 <= available) return new Row(wanted, false, false, true);
        // Clock on its own line, when the widget is tall enough for one more.
        if (tiles > 0) {
            float scale = Math.min(wanted, Math.min((available - fixed) / tiles, (available - 8) / clock));
            if (scale >= MIN_SCALE && heightDp >= 70 * scale) return new Row(scale, true, false, true);
        }
        // Shorter words, then smaller text, and only as a last resort no clock.
        float brief = tilesText(numbers, shortWords);
        float scale = Math.min(wanted, (available - fixed - 8) / (brief + clock));
        if (scale >= MIN_SCALE || tiles == 0) return new Row(Math.max(0.5f, scale), false, true, true);
        return new Row(Math.max(0.5f, Math.min(wanted, (available - fixed) / brief)), false, true, false);
    }

    private static boolean fits(List<String> lines, int maxCharacters) {
        for (String line : lines) {
            if (line.length() > maxCharacters) return false;
        }
        return true;
    }
}
