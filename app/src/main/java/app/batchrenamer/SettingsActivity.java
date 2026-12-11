package app.batchrenamer;

import android.app.Activity;
import android.content.Context;
import android.graphics.Insets;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.format.DateFormat;
import android.view.View;
import android.view.WindowInsets;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toolbar;

import java.util.Date;

/** Einstellungen: Sprache der Oberfläche (Liste eingeklappt) und Zeitraum des Debug-Protokolls. */
public class SettingsActivity extends Activity {
    private static final String STATE_LANG_OPEN = "langOpen";

    private TextView hdrLang, tvLogStatus;
    private RadioGroup rgLang;
    private CheckBox cbManual, cbPermanent;
    private EditText etMinutes;
    private boolean langOpen;
    private boolean binding;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Runnable statusTicker = new Runnable() {
        @Override
        public void run() {
            updateLogStatus();
            ui.postDelayed(this, 5000);
        }
    };

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(LocaleHelper.wrap(base));
    }

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        DebugLog.init(this);
        getWindow().setDecorFitsSystemWindows(false);
        setContentView(R.layout.activity_settings);
        langOpen = saved != null && saved.getBoolean(STATE_LANG_OPEN, false);

        Toolbar tb = findViewById(R.id.toolbar);
        tb.setTitle(R.string.settings_title);
        tb.setNavigationIcon(R.drawable.ic_back);
        tb.setNavigationContentDescription(R.string.back);
        tb.setNavigationOnClickListener(v -> finish());

        View appbar = findViewById(R.id.appbar);
        ScrollView scroll = findViewById(R.id.scroll);
        findViewById(R.id.root).setOnApplyWindowInsetsListener((v, insets) -> {
            Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            Insets ime = insets.getInsets(WindowInsets.Type.ime());
            appbar.setPadding(bars.left, bars.top, bars.right, 0);
            scroll.setPadding(bars.left, 0, bars.right, Math.max(bars.bottom, ime.bottom));
            return WindowInsets.CONSUMED;
        });

        // ---------- Sprache (standardmäßig eingeklappt)
        hdrLang = findViewById(R.id.hdrLang);
        rgLang = findViewById(R.id.rgLang);
        String cur = LocaleHelper.get(this);
        for (int i = 0; i < LocaleHelper.CODES.length; i++) {
            RadioButton rb = new RadioButton(this);
            rb.setId(View.generateViewId());
            rb.setTag(LocaleHelper.CODES[i]);
            rb.setText(LocaleHelper.NATIVE[i]);
            rb.setTextSize(16);
            rb.setTextColor(getColor(R.color.text));
            rb.setMinHeight((int) (46 * getResources().getDisplayMetrics().density));
            rgLang.addView(rb);
            if (LocaleHelper.CODES[i].equals(cur)) rb.setChecked(true);
        }
        rgLang.setOnCheckedChangeListener((g, id) -> {
            RadioButton rb = g.findViewById(id);
            if (rb == null || !rb.isChecked()) return;
            String code = (String) rb.getTag();
            if (code.equals(LocaleHelper.get(this))) return;
            LocaleHelper.set(this, code);
            DebugLog.i("Language changed in settings: " + code);
            langOpen = false;
            recreate(); // Einstellungen sofort in der neuen Sprache; die Hauptansicht folgt beim Zurückkehren
        });
        hdrLang.setOnClickListener(v -> {
            langOpen = !langOpen;
            updateLangHeader();
        });
        updateLangHeader();

        // ---------- Debug-Protokoll
        tvLogStatus = findViewById(R.id.tvLogStatus);
        cbManual = findViewById(R.id.cbLogManual);
        cbPermanent = findViewById(R.id.cbLogPermanent);
        etMinutes = findViewById(R.id.etLogMinutes);
        binding = true;
        cbManual.setChecked(DebugLog.isManual());
        cbPermanent.setChecked(DebugLog.isPermanent());
        etMinutes.setText(String.valueOf(DebugLog.windowMinutes()));
        etMinutes.setEnabled(!DebugLog.isPermanent());
        binding = false;

        cbManual.setOnCheckedChangeListener((b, on) -> {
            if (binding) return;
            DebugLog.setManual(on);
            updateLogStatus();
        });
        cbPermanent.setOnCheckedChangeListener((b, on) -> {
            if (binding) return;
            DebugLog.setPermanent(on);
            etMinutes.setEnabled(!on);
            updateLogStatus();
        });
        etMinutes.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {
                if (binding) return;
                try {
                    int m = Integer.parseInt(s.toString().trim());
                    if (m >= 1) {
                        DebugLog.setWindowMinutes(m);
                        updateLogStatus();
                    }
                } catch (NumberFormatException ignored) {
                }
            }
        });
        updateLogStatus();
    }

    @Override
    protected void onResume() {
        super.onResume();
        ui.post(statusTicker);
    }

    @Override
    protected void onPause() {
        ui.removeCallbacks(statusTicker);
        // Leeres oder ungültiges Feld → gespeicherten Wert wieder anzeigen
        if (etMinutes != null) {
            String v = etMinutes.getText().toString().trim();
            if (!v.equals(String.valueOf(DebugLog.windowMinutes()))) {
                binding = true;
                etMinutes.setText(String.valueOf(DebugLog.windowMinutes()));
                binding = false;
            }
        }
        super.onPause();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putBoolean(STATE_LANG_OPEN, langOpen);
    }

    private void updateLangHeader() {
        hdrLang.setText((langOpen ? "▾  " : "▸  ") + getString(R.string.set_lang_current,
                LocaleHelper.nativeName(LocaleHelper.get(this))));
        rgLang.setVisibility(langOpen ? View.VISIBLE : View.GONE);
    }

    private void updateLogStatus() {
        int r = DebugLog.reason();
        String text;
        if (r == DebugLog.OFF) {
            text = getString(R.string.set_log_status_off);
        } else {
            String detail;
            if (r == DebugLog.MANUAL) {
                detail = getString(R.string.reason_manual);
            } else if (r == DebugLog.PERMANENT) {
                detail = getString(R.string.reason_permanent);
            } else {
                Date until = new Date(DebugLog.activeUntil());
                String when = DateFormat.getMediumDateFormat(this).format(until) + " "
                        + DateFormat.getTimeFormat(this).format(until);
                detail = getString(r == DebugLog.FIRST_INSTALL ? R.string.reason_first : R.string.reason_window, when);
            }
            text = getString(R.string.set_log_status_on, detail);
        }
        tvLogStatus.setText(text);
        tvLogStatus.setTextColor(getColor(r == DebugLog.OFF ? R.color.text2 : R.color.ok));
    }
}
