package app.batchrenamer;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import java.util.List;
import java.util.concurrent.CopyOnWriteArraySet;

/** Gemeinsamer Zustand zwischen Oberfläche und Hintergrund-Dienst. */
final class JobState {
    interface Listener {
        void onJobUpdate();
    }

    static final class Task {
        final FileItem item;
        final String oldName;
        final String newName;
        String tmpUri;

        Task(FileItem item, String newName) {
            this.item = item;
            this.oldName = item.name;
            this.newName = newName;
        }
    }

    static volatile boolean running;
    static volatile boolean cancelRequested;
    static volatile int total;
    static volatile int done;
    static volatile int okCount;
    static volatile int failCount;
    /** Aktueller Status (bereits in der Sprache der Oberfläche); leer = „Bereit.“ */
    static volatile String status = "";
    /** Startzeitpunkt (SystemClock.elapsedRealtime) und Dauer des letzten Laufs. */
    static volatile long startedAt;
    static volatile long durationMs;
    /** Ergebnis des letzten Laufs; null = noch keiner. */
    static volatile String summary;
    /** Wurde das Ergebnis schon in der Oberfläche angezeigt? */
    static volatile boolean resultShown = true;

    static List<Task> tasks;
    static boolean twoPhase;

    private static final CopyOnWriteArraySet<Listener> LISTENERS = new CopyOnWriteArraySet<>();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private JobState() {}

    static void prepare(List<Task> t, boolean twoPhaseNeeded) {
        tasks = t;
        twoPhase = twoPhaseNeeded;
        total = twoPhaseNeeded ? t.size() * 2 : t.size();
        done = 0;
        okCount = 0;
        failCount = 0;
        cancelRequested = false;
        summary = null;
        resultShown = false;
        status = "";
        startedAt = SystemClock.elapsedRealtime();
        durationMs = 0;
        running = true;
    }

    static void clearResult() {
        if (running) return;
        summary = null;
        resultShown = true;
        done = 0;
        total = 0;
        durationMs = 0;
        status = "";
    }

    /** Bisher vergangene Zeit des laufenden Vorgangs in ms. */
    static long elapsedMs() {
        return running ? SystemClock.elapsedRealtime() - startedAt : durationMs;
    }

    /** Geschätzte Restzeit in ms, oder -1, solange noch keine Schätzung möglich ist. */
    static long remainingMs() {
        int t = total, d = done;
        long el = elapsedMs();
        if (!running || d <= 0 || t <= 0 || el < 300) return -1;
        return el * Math.max(0, t - d) / d;
    }

    static void addListener(Listener l) { LISTENERS.add(l); }

    static void removeListener(Listener l) { LISTENERS.remove(l); }

    static void notifyListeners() {
        MAIN.post(() -> {
            for (Listener l : LISTENERS) l.onJobUpdate();
        });
    }
}
