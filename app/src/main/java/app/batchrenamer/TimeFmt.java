package app.batchrenamer;

import java.util.Locale;

/** Zeitdauer als m:ss bzw. h:mm:ss. */
final class TimeFmt {
    private TimeFmt() {}

    static String dur(long ms) {
        long s = Math.max(0, (ms + 500) / 1000);
        long h = s / 3600, m = (s % 3600) / 60, sec = s % 60;
        return h > 0 ? String.format(Locale.ROOT, "%d:%02d:%02d", h, m, sec)
                : String.format(Locale.ROOT, "%d:%02d", m, sec);
    }
}
