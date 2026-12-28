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

    private static boolean fits(List<String> lines, int maxCharacters) {
        for (String line : lines) {
            if (line.length() > maxCharacters) return false;
        }
        return true;
    }
}
