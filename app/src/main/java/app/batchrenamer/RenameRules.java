package app.batchrenamer;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Regeln, nach denen neue Dateinamen gebildet werden (reines Java). */
public final class RenameRules {
    public static final int MODE_NUMBER = 0;
    public static final int MODE_REPLACE = 1;
    public static final int MODE_AFFIX = 2;

    public int mode = MODE_NUMBER;
    // Nummerieren
    public String baseName = "";
    public long start = 1;
    public int digits = 3;
    /** Nummerierung in jedem Ordner neu beginnen. */
    public boolean perFolder = false;
    // Suchen & Ersetzen
    public String search = "";
    public String replace = "";
    public boolean ignoreCase = false;
    // Präfix / Suffix
    public String prefix = "";
    public String suffix = "";

    /** Teilt "foto.jpg" in {"foto", ".jpg"}. Versteckte Dateien wie ".nomedia" haben keine Endung. */
    public static String[] splitExt(String name) {
        int dot = name.lastIndexOf('.');
        if (dot <= 0 || dot == name.length() - 1) return new String[]{name, ""};
        return new String[]{name.substring(0, dot), name.substring(dot)};
    }

    /** Liefert den neuen Namen für die Datei an Position {@code index} (0-basiert). */
    public String apply(String oldName, int index) {
        String[] p = splitExt(oldName);
        String base = p[0];
        String ext = p[1];
        switch (mode) {
            case MODE_NUMBER: {
                long n = start + index;
                return baseName + pad(n, digits) + ext;
            }
            case MODE_REPLACE: {
                if (search.isEmpty()) return oldName;
                String nb;
                if (ignoreCase) {
                    Pattern pt = Pattern.compile(Pattern.quote(search),
                            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
                    nb = pt.matcher(base).replaceAll(Matcher.quoteReplacement(replace));
                } else {
                    nb = base.replace(search, replace);
                }
                return nb + ext;
            }
            case MODE_AFFIX:
                return prefix + base + suffix + ext;
            default:
                return oldName;
        }
    }

    static String pad(long n, int digits) {
        String s = Long.toString(Math.abs(n));
        StringBuilder sb = new StringBuilder();
        for (int i = s.length(); i < digits; i++) sb.append('0');
        sb.append(s);
        return (n < 0 ? "-" : "") + sb;
    }

    /** Prüft einen Dateinamen. Rückgabe: null = in Ordnung, sonst Fehlercode (wird in der Oberfläche übersetzt). */
    public static String validate(String name) {
        if (name == null || name.trim().isEmpty()) return "empty";
        String[] p = splitExt(name);
        if (p[0].trim().isEmpty() && !p[1].isEmpty()) return "only_ext";
        if (name.equals(".") || name.equals("..")) return "invalid";
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (c < 32) return "ctrl";
            if ("/\\:*?\"<>|".indexOf(c) >= 0) return "char:" + c;
        }
        if (name.endsWith(" ") || name.endsWith(".")) return "trailing";
        if (name.getBytes(StandardCharsets.UTF_8).length > 255) return "too_long";
        return null;
    }

    /** Kurzbeschreibung für das Protokoll. */
    public String describe() {
        switch (mode) {
            case MODE_NUMBER:
                return String.format(Locale.ROOT, "Numbering: name=\"%s\", start=%d, digits=%d, restart per folder=%s", baseName, start, digits, perFolder);
            case MODE_REPLACE:
                return String.format(Locale.ROOT, "Search & replace: \"%s\" -> \"%s\", ignore case=%s",
                        search, replace, ignoreCase);
            case MODE_AFFIX:
                return String.format(Locale.ROOT, "Prefix/suffix: prefix=\"%s\", suffix=\"%s\"", prefix, suffix);
            default:
                return "Unknown mode";
        }
    }
}
