package app.batchrenamer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Auswahl, die einen Bildschirm-Neuaufbau (z. B. Drehen) überlebt. Mehrere Auswahlen werden gesammelt. */
final class AppState {
    static final List<FileItem> items = new ArrayList<>();
    /** Namen aller Einträge je Elternordner (bekannt für per „Ordner“ hinzugefügte Ordner). */
    static final Map<String, Set<String>> siblings = new HashMap<>();
    /** Beschreibung der einzelnen Auswahlen, z. B. „Ordner „DCIM“: 8“. */
    static final List<String> sources = new ArrayList<>();
    static boolean loading;
    /** Beginn des Einlesens (SystemClock.elapsedRealtime) – für die Zeitanzeige. */
    static long loadingStartedAt;
    /** Ausklappzustand der Vorschau-Bereiche. */
    static boolean previewChangedOpen = true;
    static boolean previewSameOpen = false;
    static int loadGeneration;
    static final ExecutorService BG = Executors.newSingleThreadExecutor();

    private AppState() {}

    static void clear() {
        items.clear();
        siblings.clear();
        sources.clear();
        loading = false;
        loadGeneration++;
    }
}
