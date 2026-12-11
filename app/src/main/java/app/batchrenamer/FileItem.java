package app.batchrenamer;

/** Eine ausgewählte Datei (reines Java, ohne Android-Abhängigkeiten). */
public final class FileItem {
    /** Document-URI als String. */
    public String uri;
    /** Aktueller Dateiname inkl. Endung. */
    public String name;
    /** Letzte Änderung (ms seit 1970) oder 0, wenn unbekannt. */
    public long modified;
    /** Unterstützt der Speicheranbieter das Umbenennen? */
    public boolean canRename = true;
    /** Schlüssel für den Elternordner (für Namenskonflikte). */
    public String parentKey = "?";
    /** Ordnerpfad zur Anzeige (z. B. "Fotos/2026"), null bei Einzelauswahl. */
    public String folder;

    public FileItem() {}

    public FileItem(String uri, String name, long modified, boolean canRename, String parentKey) {
        this.uri = uri;
        this.name = name;
        this.modified = modified;
        this.canRename = canRename;
        this.parentKey = parentKey;
    }
}
