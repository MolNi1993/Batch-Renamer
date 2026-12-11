package app.batchrenamer;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.os.Build;
import android.util.Log;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.Locale;

/**
 * Debug-Protokoll: Pro Nutzung (App-Start) wird eine neue .txt-Datei angelegt.
 * Ablage: interner App-Speicher /files/logs – Zugriff über das Menü (anzeigen, speichern, teilen).
 *
 * Zeitsteuerung:
 *  – nach der Erstinstallation 24 Stunden lang aktiv,
 *  – danach nur im eingestellten Zeitraum nach jedem App-Start (Standard 1 Minute, bis „dauerhaft“),
 *  – jederzeit manuell einschaltbar (bleibt an, bis es ausgeschaltet wird).
 * Abstürze werden immer protokolliert.
 * Die Einträge selbst sind auf Englisch (einheitlich für alle Sprachen der Oberfläche).
 */
public final class DebugLog {
    private static final String TAG = "BatchRenamer";
    private static final int MAX_FILES = 50;
    static final long FIRST_INSTALL_MS = 24L * 60 * 60 * 1000;

    static final String KEY_MANUAL = "log_manual";
    static final String KEY_WINDOW_MIN = "log_window_min";
    static final String KEY_PERMANENT = "log_permanent";
    static final int DEFAULT_WINDOW_MIN = 1;

    /** Gründe, warum gerade protokolliert wird. */
    static final int OFF = 0, MANUAL = 1, PERMANENT = 2, FIRST_INSTALL = 3, WINDOW = 4;

    private static Context appCtx;
    private static File dir;
    private static File current;
    private static BufferedWriter out;
    private static long sessionStart;
    private static long firstInstall = -1;
    private static boolean wasActive = true;
    /** LanguageActivity hat die Sitzung schon begonnen → MainActivity setzt sie einmalig fort. */
    static boolean continueSessionOnce;
    private static final SimpleDateFormat TS = new SimpleDateFormat("HH:mm:ss.SSS", Locale.ROOT);
    private static final SimpleDateFormat DT = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT);

    private DebugLog() {}

    public static synchronized void init(Context c) {
        if (appCtx == null) appCtx = c.getApplicationContext();
        if (dir == null) {
            dir = new File(appCtx.getFilesDir(), "logs");
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
        }
    }

    // ------------------------------------------------------------------ Einstellungen

    private static SharedPreferences prefs() {
        return LocaleHelper.prefs(appCtx);
    }

    static boolean isManual() { return appCtx != null && prefs().getBoolean(KEY_MANUAL, false); }

    static boolean isPermanent() { return appCtx != null && prefs().getBoolean(KEY_PERMANENT, false); }

    static int windowMinutes() {
        return appCtx == null ? DEFAULT_WINDOW_MIN
                : Math.max(1, prefs().getInt(KEY_WINDOW_MIN, DEFAULT_WINDOW_MIN));
    }

    static synchronized void setManual(boolean on) {
        prefs().edit().putBoolean(KEY_MANUAL, on).apply();
        note("Logging " + (on ? "switched ON manually" : "manual switch turned OFF") + " – " + policy());
    }

    static synchronized void setPermanent(boolean on) {
        prefs().edit().putBoolean(KEY_PERMANENT, on).apply();
        note("Setting changed: permanent logging = " + on + " – " + policy());
    }

    static synchronized void setWindowMinutes(int min) {
        int m = Math.max(1, min);
        if (m == windowMinutes()) return;
        prefs().edit().putInt(KEY_WINDOW_MIN, m).apply();
        note("Setting changed: logging window after app start = " + m + " min – " + policy());
    }

    private static long firstInstallTime() {
        if (firstInstall < 0 && appCtx != null) {
            try {
                firstInstall = appCtx.getPackageManager().getPackageInfo(appCtx.getPackageName(), 0).firstInstallTime;
            } catch (Exception e) {
                firstInstall = 0;
            }
        }
        return Math.max(0, firstInstall);
    }

    /** Warum ist das Protokoll jetzt aktiv? OFF = gar nicht. */
    static synchronized int reason() {
        if (appCtx == null) return OFF;
        long now = System.currentTimeMillis();
        if (isManual()) return MANUAL;
        if (isPermanent()) return PERMANENT;
        if (now < firstInstallTime() + FIRST_INSTALL_MS) return FIRST_INSTALL;
        if (sessionStart > 0 && now < sessionStart + windowMinutes() * 60_000L) return WINDOW;
        return OFF;
    }

    /** Bis wann bleibt das Protokoll aktiv (Uhrzeit in ms)? Long.MAX_VALUE = unbegrenzt, 0 = nicht aktiv. */
    static synchronized long activeUntil() {
        switch (reason()) {
            case MANUAL:
            case PERMANENT:
                return Long.MAX_VALUE;
            case FIRST_INSTALL:
            case WINDOW:
                long a = firstInstallTime() + FIRST_INSTALL_MS;
                long b = sessionStart > 0 ? sessionStart + windowMinutes() * 60_000L : 0;
                return Math.max(a, b);
            default:
                return 0;
        }
    }

    static boolean isActive() { return reason() != OFF; }

    private static String policy() {
        long until = activeUntil();
        String state = until == 0 ? "inactive" : until == Long.MAX_VALUE ? "active (unlimited)"
                : "active until " + DT.format(new Date(until));
        return "policy: first install " + DT.format(new Date(firstInstallTime())) + " (+24 h), window after start "
                + (isPermanent() ? "permanent" : windowMinutes() + " min") + ", manual=" + isManual()
                + " → " + state;
    }

    // ------------------------------------------------------------------ Sitzung

    /** Beginnt eine neue Protokolldatei (bei jeder Nutzung). */
    public static synchronized void startSession(Context c, String reason) {
        init(c);
        closeInternal();
        sessionStart = System.currentTimeMillis();
        wasActive = true;
        String stamp = new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.ROOT).format(new Date());
        File f = new File(dir, "Log_" + stamp + ".txt");
        int n = 2;
        while (f.exists()) f = new File(dir, "Log_" + stamp + "_" + (n++) + ".txt");
        current = f;
        try {
            out = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(f, true), StandardCharsets.UTF_8));
        } catch (IOException e) {
            out = null;
            Log.e(TAG, "Log file could not be created", e);
        }
        writeRaw("==================================================================\n");
        writeRaw(" " + appCtx.getString(R.string.app_name) + " – debug log\n");
        writeRaw(" Session started: " + DT.format(new Date()) + "  (" + reason + ")\n");
        try {
            PackageInfo pi = appCtx.getPackageManager().getPackageInfo(appCtx.getPackageName(), 0);
            writeRaw(" App version: " + pi.versionName + " (" + pi.getLongVersionCode() + "), "
                    + BuildConfig.APPLICATION_ID + "\n");
        } catch (Exception ignored) {
        }
        writeRaw(" Device: " + Build.MANUFACTURER + " " + Build.MODEL + " (" + Build.DEVICE + ")\n");
        writeRaw(" Android: " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")\n");
        writeRaw(" UI language: " + LocaleHelper.get(appCtx) + "\n");
        writeRaw(" Logging " + policy() + "\n");
        writeRaw("==================================================================\n");
        prune();
    }

    public static void i(String msg) { write("INFO ", msg, null, false); }

    public static void w(String msg) { write("WARN ", msg, null, false); }

    public static void e(String msg, Throwable t) { write("ERROR", msg, t, false); }

    /** Absturz: wird immer geschrieben, auch außerhalb des Zeitfensters. */
    public static void crash(String msg, Throwable t) { write("CRASH", msg, t, true); }

    /** Hinweis zur Protokollierung selbst – wird immer geschrieben. */
    private static void note(String msg) { write("NOTE ", msg, null, true); }

    private static synchronized void write(String level, String msg, Throwable t, boolean force) {
        if (appCtx == null) return;
        boolean active = isActive();
        if (!force && !active) {
            if (wasActive) {
                wasActive = false;
                writeLine("NOTE ", "Logging paused – time window ended (" + policy() + ")", null);
            }
            return;
        }
        if (active && !wasActive) {
            wasActive = true;
            writeLine("NOTE ", "Logging resumed – " + policy(), null);
        }
        writeLine(level, msg, t);
    }

    private static void writeLine(String level, String msg, Throwable t) {
        if (out == null) startSession(appCtx, "automatic");
        StringBuilder sb = new StringBuilder();
        sb.append(TS.format(new Date())).append(" [").append(level).append("] ").append(msg).append('\n');
        if (t != null) {
            StringWriter sw = new StringWriter();
            t.printStackTrace(new PrintWriter(sw));
            sb.append(sw);
        }
        writeRaw(sb.toString());
        if (t != null) Log.w(TAG, msg, t);
        else Log.d(TAG, msg);
    }

    private static void writeRaw(String s) {
        if (out == null) return;
        try {
            out.write(s);
            out.flush();
        } catch (IOException e) {
            Log.e(TAG, "Log write error", e);
        }
    }

    public static synchronized File current() {
        if (current == null && appCtx != null) startSession(appCtx, "automatic");
        return current;
    }

    /** Alle Protokolle, neueste zuerst. */
    public static synchronized File[] all() {
        if (dir == null) return new File[0];
        File[] files = dir.listFiles((d, name) -> name.endsWith(".txt"));
        if (files == null) return new File[0];
        Arrays.sort(files, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        return files;
    }

    public static synchronized void close() {
        closeInternal();
    }

    private static void closeInternal() {
        if (out != null) {
            try {
                out.close();
            } catch (IOException ignored) {
            }
            out = null;
        }
    }

    private static void prune() {
        File[] files = all();
        for (int k = MAX_FILES; k < files.length; k++) {
            //noinspection ResultOfMethodCallIgnored
            files[k].delete();
        }
    }
}
