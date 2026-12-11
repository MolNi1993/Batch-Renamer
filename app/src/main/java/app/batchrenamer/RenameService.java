package app.batchrenamer;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.database.Cursor;
import android.graphics.drawable.Icon;
import android.net.Uri;
import android.os.IBinder;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.DocumentsContract;

import java.util.ArrayList;
import java.util.List;

/**
 * Vordergrund-Dienst: benennt die Dateien um – auch wenn die App im Hintergrund ist
 * oder der Bildschirm aus ist. Zeigt Fortschritt, vergangene Zeit und Restzeit in einer Benachrichtigung.
 * Android begrenzt Dienste vom Typ dataSync auf 6 Stunden pro Tag (onTimeout bricht dann sauber ab).
 */
public class RenameService extends Service {
    private static final String CH_PROGRESS = "progress";
    private static final String CH_DONE = "result";
    private static final int NID_PROGRESS = 1;
    private static final int NID_DONE = 2;

    private Thread worker;
    private PowerManager.WakeLock wakeLock;
    private NotificationManager nm;
    private long lastUpdate;

    static String actionCancel(Context c) { return c.getPackageName() + ".CANCEL"; }

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(LocaleHelper.wrap(base));
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        nm = getSystemService(NotificationManager.class);
        createChannels();

        if (intent != null && actionCancel(this).equals(intent.getAction())) {
            JobState.cancelRequested = true;
            DebugLog.i("Cancel requested from the notification");
            if (worker == null) stopSelf();
            return START_NOT_STICKY;
        }
        if (worker != null) return START_NOT_STICKY;

        JobState.status = getString(R.string.st_starting);
        try {
            startForeground(NID_PROGRESS, buildProgress(), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
        } catch (Exception e) {
            DebugLog.e("Foreground service could not be started (continuing anyway)", e);
        }

        PowerManager pm = getSystemService(PowerManager.class);
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "BatchRenamer:rename");
        wakeLock.acquire(6 * 60 * 60 * 1000L);

        worker = new Thread(this::runJob, "rename");
        worker.start();
        return START_NOT_STICKY;
    }

    @Override
    public void onTimeout(int startId, int fgsType) {
        // Android 15+: Zeitlimit für dataSync erreicht (6 h) → sauber abbrechen
        DebugLog.w("System time limit for background work (6 h) reached – cancelling");
        JobState.cancelRequested = true;
    }

    @Override
    public void onDestroy() {
        if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        super.onDestroy();
    }

    // ------------------------------------------------------------------ Arbeit

    private void runJob() {
        final long t0 = SystemClock.elapsedRealtime();
        final ContentResolver cr = getContentResolver();
        final List<JobState.Task> tasks = JobState.tasks;
        final boolean two = JobState.twoPhase;
        boolean cancelled = false;

        DebugLog.i("=== Renaming started: " + tasks.size() + " file(s), "
                + (two ? "two-step (via temporary names, because names overlap)" : "direct") + " ===");
        try {
            if (!two) {
                for (JobState.Task t : tasks) {
                    if (JobState.cancelRequested) {
                        cancelled = true;
                        break;
                    }
                    setStatus(getString(R.string.st_renaming, t.oldName));
                    Uri u = rename(cr, t.item.uri, t.newName, t.oldName);
                    finishTask(t, u, cr);
                    JobState.done++;
                    publish(false);
                }
            } else {
                // Schritt 1: Zwischennamen
                String job = Long.toString(System.currentTimeMillis() % 100000);
                List<JobState.Task> moved = new ArrayList<>();
                int i = 0;
                for (JobState.Task t : tasks) {
                    if (JobState.cancelRequested) {
                        cancelled = true;
                        break;
                    }
                    String tmp = "~rename_" + job + "_" + (i++) + RenameRules.splitExt(t.oldName)[1];
                    setStatus(getString(R.string.st_step1, t.oldName));
                    Uri u = rename(cr, t.item.uri, tmp, t.oldName);
                    if (u != null) {
                        t.tmpUri = u.toString();
                        moved.add(t);
                        DebugLog.i("  temporary name: \"" + t.oldName + "\" -> \"" + tmp + "\"");
                    } else {
                        JobState.failCount++;
                        JobState.done++; // Schritt 2 entfällt für diese Datei
                    }
                    JobState.done++;
                    publish(false);
                }

                if (cancelled) {
                    // Zurück zu den Originalnamen
                    DebugLog.w("Cancelled in step 1 – restoring original names");
                    for (JobState.Task t : moved) {
                        Uri u = rename(cr, t.tmpUri, t.oldName, "(temporary name of) " + t.oldName);
                        if (u != null) {
                            t.item.uri = u.toString();
                            DebugLog.i("  restored: \"" + t.oldName + "\"");
                        } else {
                            t.item.uri = t.tmpUri;
                            String q = queryName(cr, Uri.parse(t.tmpUri));
                            if (q != null) t.item.name = q;
                            DebugLog.w("  could not be restored – file keeps its temporary name, "
                                    + "original was \"" + t.oldName + "\"");
                        }
                    }
                } else {
                    // Schritt 2: Endnamen (wird immer zu Ende geführt, damit keine Zwischennamen übrig bleiben)
                    if (JobState.cancelRequested) DebugLog.w("Cancelling is not possible in step 2 – finishing");
                    for (JobState.Task t : moved) {
                        setStatus(getString(R.string.st_step2, t.newName));
                        Uri u = rename(cr, t.tmpUri, t.newName, t.oldName);
                        if (u == null) {
                            t.item.uri = t.tmpUri;
                            String q = queryName(cr, Uri.parse(t.tmpUri));
                            if (q != null) t.item.name = q;
                            DebugLog.w("  file keeps the temporary name \"" + t.item.name
                                    + "\" (original: \"" + t.oldName + "\")");
                        }
                        finishTask(t, u, cr);
                        JobState.done++;
                        publish(false);
                    }
                }
            }
        } catch (Throwable th) {
            DebugLog.e("Unexpected error while renaming", th);
        }

        long ms = SystemClock.elapsedRealtime() - t0;
        String dur = TimeFmt.dur(ms);
        String summary;
        if (cancelled) {
            int open = Math.max(0, tasks.size() - JobState.okCount - JobState.failCount);
            summary = getString(R.string.sum_cancelled, JobState.okCount, JobState.failCount, dur, open);
        } else {
            summary = getString(R.string.sum_done, JobState.okCount, JobState.failCount, dur);
        }
        DebugLog.i("=== " + (cancelled ? "Cancelled" : "Finished") + ": " + JobState.okCount + " renamed, "
                + JobState.failCount + " errors, duration " + dur + " (" + ms + " ms) ===");

        JobState.summary = summary;
        JobState.status = summary;
        JobState.durationMs = ms;
        JobState.done = JobState.total;
        JobState.running = false;
        JobState.resultShown = false;
        JobState.notifyListeners();

        stopForeground(STOP_FOREGROUND_REMOVE);
        showDone(summary, JobState.failCount > 0);
        if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        stopSelf();
    }

    /** Benennt ein Dokument um. Rückgabe: neue URI oder null bei Fehler (wird protokolliert). */
    private Uri rename(ContentResolver cr, String fromUri, String target, String labelForLog) {
        Uri src = Uri.parse(fromUri);
        try {
            Uri u = DocumentsContract.renameDocument(cr, src, target);
            return u != null ? u : src;
        } catch (Exception e) {
            String reason = e.getClass().getSimpleName() + ": " + e.getMessage();
            DebugLog.e("FAILED \"" + labelForLog + "\" -> \"" + target + "\": " + reason, e);
            return null;
        }
    }

    private void finishTask(JobState.Task t, Uri u, ContentResolver cr) {
        if (u == null) {
            JobState.failCount++;
            return;
        }
        String actual = queryName(cr, u);
        t.item.uri = u.toString();
        t.item.name = actual != null ? actual : t.newName;
        JobState.okCount++;
        if (actual != null && !actual.equals(t.newName)) {
            DebugLog.w("OK, but a different name was assigned: \"" + t.oldName + "\" -> \"" + actual
                    + "\" (requested \"" + t.newName + "\" – name was probably taken)");
        } else {
            DebugLog.i("OK  \"" + t.oldName + "\" -> \"" + t.item.name + "\"");
        }
    }

    private static String queryName(ContentResolver cr, Uri u) {
        try (Cursor c = cr.query(u, new String[]{DocumentsContract.Document.COLUMN_DISPLAY_NAME},
                null, null, null)) {
            if (c != null && c.moveToFirst()) return c.getString(0);
        } catch (Exception ignored) {
        }
        return null;
    }

    private void setStatus(String s) { JobState.status = s; }

    private void publish(boolean force) {
        long now = SystemClock.elapsedRealtime();
        if (!force && now - lastUpdate < 250 && JobState.done < JobState.total) return;
        lastUpdate = now;
        JobState.notifyListeners();
        try {
            nm.notify(NID_PROGRESS, buildProgress());
        } catch (Exception ignored) {
        }
    }

    /** „Vergangen: 0:12 · Restzeit: ca. 0:30“ – auch von der Oberfläche genutzt. */
    static String timeLine(Context c) {
        String el = TimeFmt.dur(JobState.elapsedMs());
        long rem = JobState.remainingMs();
        return rem < 0 ? c.getString(R.string.time_calc, el)
                : c.getString(R.string.time_running, el, TimeFmt.dur(rem));
    }

    // ------------------------------------------------------------------ Benachrichtigungen

    private void createChannels() {
        NotificationChannel p = new NotificationChannel(CH_PROGRESS, getString(R.string.progress_title),
                NotificationManager.IMPORTANCE_LOW);
        p.setDescription(getString(R.string.ch_progress_desc));
        p.setShowBadge(false);
        NotificationChannel d = new NotificationChannel(CH_DONE, getString(R.string.ch_done),
                NotificationManager.IMPORTANCE_DEFAULT);
        d.setDescription(getString(R.string.ch_done_desc));
        nm.createNotificationChannel(p);
        nm.createNotificationChannel(d);
        // Kanäle aus Version 1.x (deutsche IDs) entfernen
        nm.deleteNotificationChannel("fortschritt");
        nm.deleteNotificationChannel("fertig");
    }

    private PendingIntent openAppIntent() {
        Intent i = new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(this, 0, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private Notification buildProgress() {
        Intent cancel = new Intent(this, RenameService.class).setAction(actionCancel(this));
        PendingIntent cancelPi = PendingIntent.getService(this, 1, cancel,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        int total = Math.max(1, JobState.total);
        int done = Math.min(JobState.done, total);
        int pct = (int) (done * 100L / total);
        String time = timeLine(this);
        Notification.Builder b = new Notification.Builder(this, CH_PROGRESS);
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        }
        return b
                .setSmallIcon(R.drawable.ic_stat_rename)
                .setContentTitle(getString(R.string.notif_title, pct))
                .setContentText(time)
                .setStyle(new Notification.BigTextStyle().bigText(time + "\n" + JobState.status))
                .setProgress(total, done, false)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setCategory(Notification.CATEGORY_PROGRESS)
                .setContentIntent(openAppIntent())
                .addAction(new Notification.Action.Builder(
                        Icon.createWithResource(this, R.drawable.ic_stat_rename),
                        getString(R.string.btn_abort), cancelPi).build())
                .build();
    }

    private void showDone(String summary, boolean hadErrors) {
        try {
            Notification n = new Notification.Builder(this, CH_DONE)
                    .setSmallIcon(R.drawable.ic_stat_rename)
                    .setContentTitle(getString(hadErrors ? R.string.notif_done_err : R.string.notif_done))
                    .setContentText(summary)
                    .setStyle(new Notification.BigTextStyle().bigText(summary
                            + (hadErrors ? "\n" + getString(R.string.notif_err_hint) : "")))
                    .setAutoCancel(true)
                    .setContentIntent(openAppIntent())
                    .build();
            nm.notify(NID_DONE, n);
        } catch (Exception ignored) {
        }
    }
}
