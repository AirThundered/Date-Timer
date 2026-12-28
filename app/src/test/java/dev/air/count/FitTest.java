package dev.air.count;

public class FitTest {
    static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
    }

    public static void main(String[] args) {
        String[] full = {"31 декабря 2027, 23:59", "исполнится 21 год", "124 выходных", "пройдено 45%"};
        String[] brief = {"31 дек, 23:59", "21 год", "124 вых.", "45%"};
        for (int width = 90; width <= 420; width += 7) {
            for (int height = 60; height <= 400; height += 5) {
                for (float wanted : new float[]{0.7f, 1f, 1.6f}) {
                    Fit f = Fit.of(full, brief, wanted, width, height, true, 31);
                    String at = width + "x" + height + " @" + wanted;
                    check(f.scale <= wanted && f.scale >= 0.5f, "scale " + at);
                    if (f.lines > 0) {
                        check(Fit.height(true, 31, f.lines) * f.scale <= height + 0.5f, "too tall " + at);
                        for (String line : f.text.split("\n")) {
                            check(line.length() <= Fit.characters(width, f.scale), "too wide " + at + ": " + line);
                        }
                    }
                }
            }
        }
        Fit big = Fit.of(full, brief, 1f, 320, 220, true, 31);
        check(big.text.contains("31 декабря") && big.text.contains("21 год") && big.text.contains("45%"), big.text);
        Fit small = Fit.of(full, brief, 1f, 160, 130, true, 31);
        check(small.lines > 0, "small widget shows something");
        // The reported case: birthday with months, days and clock in a half-width, one-row widget.
        String[] words = {"месяцев", "дней"}, shortWords = {"мес", "дн"};
        int[] numbers = {5, 9};
        check(Fit.row(numbers, words, shortWords, 8, 0.84f, 169, 80).clockBelow, "clock moves down");
        check(!Fit.row(numbers, words, shortWords, 8, 1f, 320, 80).clockBelow, "wide stays in a row");
        for (int width = 100; width <= 400; width += 3) {
            for (int height = 48; height < 100; height += 4) {
                Fit.Row r = Fit.row(numbers, words, shortWords, 8, 1f, width, height);
                String[] used = r.shortWords ? shortWords : words;
                float tiles = Fit.tilesText(numbers, used) * r.scale + Fit.tilesFixed(numbers);
                float clock = r.clock ? Fit.clockText(8) * r.scale : 0;
                float need = r.clockBelow ? Math.max(tiles, clock) : tiles + clock;
                if (r.scale > 0.5f) check(need <= width + 0.5f, "row too wide " + width + "x" + height);
            }
        }
        System.out.println("Fit tests passed");
    }
}
