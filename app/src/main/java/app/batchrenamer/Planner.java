package app.batchrenamer;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Erstellt aus Auswahl + Regeln einen geprüften Umbenennungsplan (reines Java). */
public final class Planner {
    public static final int OK = 0, SKIP = 1, ERROR = 2;
    public static final int SORT_NAME = 0, SORT_DATE_ASC = 1, SORT_DATE_DESC = 2;

    public static final class Entry {
        public final FileItem item;
        public String newName;
        public int status;
        public String msg;

        Entry(FileItem item) { this.item = item; }
    }

    public static final class Plan {
        public final List<Entry> entries = new ArrayList<>();
        public int ok, skip, error, filteredOut;
        /** Zielnamen überschneiden sich mit aktuellen Namen → Umweg über Zwischennamen nötig. */
        public boolean twoPhase;
    }

    private static String lc(String s) { return s.toLowerCase(Locale.ROOT); }

    public static Set<String> parseFilter(String filter) {
        Set<String> out = new HashSet<>();
        if (filter == null) return out;
        for (String part : filter.split("[,;\\s]+")) {
            String p = part.trim();
            while (p.startsWith("*")) p = p.substring(1);
            while (p.startsWith(".")) p = p.substring(1);
            if (!p.isEmpty()) out.add(lc(p));
        }
        return out;
    }

    static String extLower(String name) {
        String ext = RenameRules.splitExt(name)[1];
        return ext.isEmpty() ? "" : lc(ext.substring(1));
    }

    /** Natürliche Sortierung: "Bild2" vor "Bild10". */
    public static int naturalCompare(String a, String b) {
        int i = 0, j = 0;
        while (i < a.length() && j < b.length()) {
            char ca = a.charAt(i), cb = b.charAt(j);
            if (Character.isDigit(ca) && Character.isDigit(cb)) {
                int si = i, sj = j;
                while (i < a.length() && Character.isDigit(a.charAt(i))) i++;
                while (j < b.length() && Character.isDigit(b.charAt(j))) j++;
                String na = stripZeros(a.substring(si, i));
                String nb = stripZeros(b.substring(sj, j));
                if (na.length() != nb.length()) return na.length() - nb.length();
                int c = na.compareTo(nb);
                if (c != 0) return c;
            } else {
                int c = Character.compare(Character.toLowerCase(ca), Character.toLowerCase(cb));
                if (c != 0) return c;
                i++;
                j++;
            }
        }
        int rest = (a.length() - i) - (b.length() - j);
        return rest != 0 ? rest : a.compareTo(b);
    }

    private static String stripZeros(String s) {
        int k = 0;
        while (k < s.length() - 1 && s.charAt(k) == '0') k++;
        return s.substring(k);
    }

    /**
     * @param siblings je Elternordner die (kleingeschriebenen) Namen ALLER Einträge im Ordner,
     *                 oder null, wenn unbekannt (Einzelauswahl).
     */
    public static Plan build(List<FileItem> items, RenameRules rules, String filter, int sort,
                             Map<String, Set<String>> siblings) {
        Plan plan = new Plan();
        Set<String> exts = parseFilter(filter);
        List<FileItem> list = new ArrayList<>();
        for (FileItem f : items) {
            if (exts.isEmpty() || exts.contains(extLower(f.name))) list.add(f);
            else plan.filteredOut++;
        }

        Comparator<FileItem> byName = (x, y) -> {
            int c = naturalCompare(x.folder == null ? "" : x.folder, y.folder == null ? "" : y.folder);
            return c != 0 ? c : naturalCompare(x.name, y.name);
        };
        if (sort == SORT_DATE_ASC) {
            Collections.sort(list, (x, y) -> {
                int c = Long.compare(x.modified, y.modified);
                return c != 0 ? c : byName.compare(x, y);
            });
        } else if (sort == SORT_DATE_DESC) {
            Collections.sort(list, (x, y) -> {
                int c = Long.compare(y.modified, x.modified);
                return c != 0 ? c : byName.compare(x, y);
            });
        } else {
            Collections.sort(list, byName);
        }

        int index = 0;
        Map<String, Integer> perFolderIndex = new HashMap<>();
        for (FileItem f : list) {
            Entry e = new Entry(f);
            int idx;
            if (rules.perFolder) {
                Integer k = perFolderIndex.get(f.parentKey);
                idx = k == null ? 0 : k;
                perFolderIndex.put(f.parentKey, idx + 1);
            } else {
                idx = index++;
            }
            e.newName = rules.apply(f.name, idx);
            if (!f.canRename) {
                e.status = ERROR;
                e.msg = "no_rename";
            } else if (e.newName.equals(f.name)) {
                e.status = SKIP;
                e.msg = "unchanged";
            } else {
                String v = RenameRules.validate(e.newName);
                if (v == null && e.newName.startsWith(".") && !f.name.startsWith(".")) {
                    v = "empty_ext";
                }
                if (v != null) {
                    e.status = ERROR;
                    e.msg = v;
                } else {
                    e.status = OK;
                }
            }
            plan.entries.add(e);
        }

        // Konflikte prüfen, bis sich nichts mehr ändert (ein Fehler kann weitere auslösen)
        boolean changed = true;
        while (changed) {
            changed = false;
            Map<String, Set<String>> moving = new HashMap<>();
            for (Entry e : plan.entries) {
                if (e.status == OK) setFor(moving, e.item.parentKey).add(lc(e.item.name));
            }
            Map<String, Set<String>> staying = new HashMap<>();
            if (siblings != null) {
                for (Map.Entry<String, Set<String>> s : siblings.entrySet()) {
                    Set<String> mv = moving.get(s.getKey());
                    for (String n : s.getValue()) {
                        if (mv == null || !mv.contains(n)) setFor(staying, s.getKey()).add(n);
                    }
                }
            }
            for (Entry e : plan.entries) {
                if (e.status != OK) setFor(staying, e.item.parentKey).add(lc(e.item.name));
            }
            Map<String, Integer> count = new HashMap<>();
            for (Entry e : plan.entries) {
                if (e.status != OK) continue;
                String k = e.item.parentKey + "\u0000" + lc(e.newName);
                Integer c = count.get(k);
                count.put(k, c == null ? 1 : c + 1);
            }
            for (Entry e : plan.entries) {
                if (e.status != OK) continue;
                String k = e.item.parentKey + "\u0000" + lc(e.newName);
                Set<String> st = staying.get(e.item.parentKey);
                if (count.get(k) > 1) {
                    e.status = ERROR;
                    e.msg = "dup";
                    changed = true;
                } else if (st != null && st.contains(lc(e.newName))) {
                    e.status = ERROR;
                    e.msg = "exists";
                    changed = true;
                }
            }
        }

        Map<String, Set<String>> moving = new HashMap<>();
        for (Entry e : plan.entries) {
            if (e.status == OK) setFor(moving, e.item.parentKey).add(lc(e.item.name));
        }
        for (Entry e : plan.entries) {
            switch (e.status) {
                case OK:
                    plan.ok++;
                    Set<String> mv = moving.get(e.item.parentKey);
                    if (mv != null && mv.contains(lc(e.newName))) plan.twoPhase = true;
                    break;
                case SKIP:
                    plan.skip++;
                    break;
                default:
                    plan.error++;
            }
        }
        return plan;
    }

    private static Set<String> setFor(Map<String, Set<String>> m, String key) {
        Set<String> s = m.get(key);
        if (s == null) {
            s = new HashSet<>();
            m.put(key, s);
        }
        return s;
    }
}
