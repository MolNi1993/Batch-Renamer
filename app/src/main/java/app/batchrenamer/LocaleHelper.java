package app.batchrenamer;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;

import java.util.Locale;

/**
 * Sprache der Oberfläche (unabhängig von der Systemsprache).
 * Standard: BuildConfig.DEFAULT_LANG (private Version: Deutsch, GitHub-Version: Englisch).
 */
final class LocaleHelper {
    /** Reihenfolge = Anzeige-Reihenfolge in der Auswahl. */
    static final String[] CODES = {"de", "en", "zh", "hi", "es", "fr", "ar", "bn", "pt", "ru", "ur"};
    /** Namen in der jeweiligen Sprache selbst – so findet jeder seine Sprache. */
    static final String[] NATIVE = {"Deutsch", "English", "中文（普通话）", "हिन्दी", "Español", "Français",
            "العربية", "বাংলা", "Português", "Русский", "اردو"};

    private static final String KEY_LANG = "lang";
    private static final String KEY_CHOSEN = "lang_chosen";

    private LocaleHelper() {}

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("settings", Context.MODE_PRIVATE);
    }

    static String get(Context c) {
        String l = prefs(c).getString(KEY_LANG, BuildConfig.DEFAULT_LANG);
        return indexOf(l) >= 0 ? l : BuildConfig.DEFAULT_LANG;
    }

    static void set(Context c, String code) {
        if (indexOf(code) < 0) return;
        prefs(c).edit().putString(KEY_LANG, code).apply();
    }

    /** Wurde die Sprache beim ersten Start bereits gewählt? (nur GitHub-Version relevant) */
    static boolean chosen(Context c) {
        return prefs(c).getBoolean(KEY_CHOSEN, false);
    }

    static void markChosen(Context c) {
        prefs(c).edit().putBoolean(KEY_CHOSEN, true).apply();
    }

    static int indexOf(String code) {
        for (int i = 0; i < CODES.length; i++) if (CODES[i].equals(code)) return i;
        return -1;
    }

    static String nativeName(String code) {
        int i = indexOf(code);
        return i >= 0 ? NATIVE[i] : code;
    }

    static Locale locale(String code) {
        return Locale.forLanguageTag("zh".equals(code) ? "zh-CN" : code);
    }

    /** Liefert einen Context mit der gewählten Sprache (für attachBaseContext). */
    static Context wrap(Context base) {
        Locale l = locale(get(base));
        Configuration cfg = new Configuration(base.getResources().getConfiguration());
        cfg.setLocale(l);
        cfg.setLayoutDirection(l);
        return base.createConfigurationContext(cfg);
    }
}
