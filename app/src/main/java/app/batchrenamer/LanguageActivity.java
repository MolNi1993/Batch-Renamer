package app.batchrenamer;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Insets;
import android.os.Bundle;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.Toolbar;

/**
 * Sprachwahl beim allerersten Start (nur GitHub-Version, siehe BuildConfig.LANG_PICKER_ON_FIRST_START).
 * Vorausgewählt ist die Standardsprache; die Ansicht wechselt sofort in die angetippte Sprache.
 */
public class LanguageActivity extends Activity {

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(LocaleHelper.wrap(base));
    }

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        if (saved == null && !DebugLog.continueSessionOnce) {
            DebugLog.startSession(this, "first start – language selection");
            DebugLog.continueSessionOnce = true;
        }
        getWindow().setDecorFitsSystemWindows(false);
        setContentView(R.layout.activity_language);

        Toolbar tb = findViewById(R.id.toolbar);
        tb.setTitle(R.string.app_name);

        View appbar = findViewById(R.id.appbar);
        ScrollView scroll = findViewById(R.id.scroll);
        findViewById(R.id.root).setOnApplyWindowInsetsListener((v, insets) -> {
            Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            appbar.setPadding(bars.left, bars.top, bars.right, 0);
            scroll.setPadding(bars.left, 0, bars.right, bars.bottom);
            return WindowInsets.CONSUMED;
        });

        RadioGroup rg = findViewById(R.id.rgLang);
        String cur = LocaleHelper.get(this);
        for (int i = 0; i < LocaleHelper.CODES.length; i++) {
            RadioButton rb = new RadioButton(this);
            rb.setId(View.generateViewId());
            rb.setTag(LocaleHelper.CODES[i]);
            rb.setText(LocaleHelper.NATIVE[i]);
            rb.setTextSize(17);
            rb.setTextColor(getColor(R.color.text));
            rb.setMinHeight((int) (50 * getResources().getDisplayMetrics().density));
            rg.addView(rb);
            if (LocaleHelper.CODES[i].equals(cur)) rb.setChecked(true);
        }
        rg.setOnCheckedChangeListener((g, id) -> {
            RadioButton rb = g.findViewById(id);
            if (rb == null || !rb.isChecked()) return;
            String code = (String) rb.getTag();
            if (code.equals(LocaleHelper.get(this))) return;
            LocaleHelper.set(this, code);
            recreate();
        });

        Button go = findViewById(R.id.btnContinue);
        go.setOnClickListener(v -> {
            LocaleHelper.markChosen(this);
            DebugLog.i("First start: UI language chosen: " + LocaleHelper.get(this));
            startActivity(new Intent(this, MainActivity.class));
            finish();
        });
    }
}
