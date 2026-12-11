package app.batchrenamer;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.UriPermission;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import android.text.Editable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextWatcher;
import android.text.format.DateFormat;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.WindowInsets;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.Toolbar;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class MainActivity extends Activity implements JobState.Listener {
    private static final int REQ_FILES = 1;
    private static final int REQ_FOLDER = 2;
    private static final int REQ_EXPORT = 3;
    private static final int REQ_NOTIF = 4;
    private static final int REQ_FOLDER_DEEP = 5;
    private static final int PREVIEW_MAX_LINES = 300;
    private static final int URI_FLAGS =
            Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION;

    private Button btnPickFiles, btnPickFolder, btnPickFolderDeep, btnStart, btnCancel, btnReset, btnExit,
            btnClearList, btnResetRules;
    private TextView tvSelection, tvPreviewSummary, tvStatus, tvPercent, tvTime,
            hdrChanged, hdrSame, tvPreviewChanged, tvPreviewSame;
    private EditText etFilter, etBase, etStart, etDigits, etSearch, etReplace, etPrefix, etSuffix;
    private CheckBox cbIgnoreCase, cbPerFolder;
    private RadioGroup rgMode;
    private Spinner spSort;
    private ProgressBar progress;
    private View groupNumber, groupReplace, groupAffix;

    private Planner.Plan lastPlan;
    private boolean suppressWatch;
    private String pendingExportName;
    /** Sprache, mit der diese Oberfläche aufgebaut wurde (Wechsel → neu aufbauen). */
    private String appliedLang;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Runnable previewRunnable = this::updatePreview;
    /** Aktualisiert jede Sekunde die Zeitanzeige, solange etwas läuft. */
    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            if (JobState.running || AppState.loading) {
                updateTimeText();
                ui.postDelayed(this, 1000);
            }
        }
    };

    // ================================================================== Lebenszyklus

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(LocaleHelper.wrap(base));
    }

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        DebugLog.init(this);
        // GitHub-Version: beim allerersten Start zuerst die Sprache wählen lassen
        if (BuildConfig.LANG_PICKER_ON_FIRST_START && !LocaleHelper.chosen(this)) {
            startActivity(new Intent(this, LanguageActivity.class));
            finish();
            return;
        }
        appliedLang = LocaleHelper.get(this);
        if (DebugLog.continueSessionOnce) {
            DebugLog.continueSessionOnce = false;
            DebugLog.i("Main screen opened after the language selection (language: " + appliedLang + ")");
        } else if (saved == null && !JobState.running) {
            DebugLog.startSession(this, "app started");
        } else {
            DebugLog.i("UI rebuilt (e.g. rotation, language change or returning to the app)");
        }
        getWindow().setDecorFitsSystemWindows(false);
        setContentView(R.layout.activity_main);
        if (saved != null) pendingExportName = saved.getString("pendingExport");

        Toolbar tb = findViewById(R.id.toolbar);
        setActionBar(tb);
        tb.setTitle(R.string.app_name);

        View appbar = findViewById(R.id.appbar);
        ScrollView scroll = findViewById(R.id.scroll);
        findViewById(R.id.root).setOnApplyWindowInsetsListener((v, insets) -> {
            Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            Insets ime = insets.getInsets(WindowInsets.Type.ime());
            appbar.setPadding(bars.left, bars.top, bars.right, 0);
            scroll.setPadding(bars.left, 0, bars.right, Math.max(bars.bottom, ime.bottom));
            return WindowInsets.CONSUMED;
        });

        bindViews();
        setupListeners();
        updateModeGroups();
        updateSelectionText();
        refreshJobUi();
        updatePreview();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (appliedLang != null && !appliedLang.equals(LocaleHelper.get(this))) {
            recreate();
            return;
        }
        JobState.addListener(this);
        refreshJobUi();
        startTicker();
        checkFinishedJob();
    }

    @Override
    protected void onPause() {
        JobState.removeListener(this);
        ui.removeCallbacks(ticker);
        super.onPause();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString("pendingExport", pendingExportName);
    }

    private void bindViews() {
        btnPickFiles = findViewById(R.id.btnPickFiles);
        btnPickFolder = findViewById(R.id.btnPickFolder);
        btnPickFolderDeep = findViewById(R.id.btnPickFolderDeep);
        btnStart = findViewById(R.id.btnStart);
        btnCancel = findViewById(R.id.btnCancel);
        btnReset = findViewById(R.id.btnReset);
        btnExit = findViewById(R.id.btnExit);
        tvSelection = findViewById(R.id.tvSelection);
        tvPreviewSummary = findViewById(R.id.tvPreviewSummary);
        hdrChanged = findViewById(R.id.hdrChanged);
        hdrSame = findViewById(R.id.hdrSame);
        tvPreviewChanged = findViewById(R.id.tvPreviewChanged);
        tvPreviewSame = findViewById(R.id.tvPreviewSame);
        btnClearList = findViewById(R.id.btnClearList);
        btnResetRules = findViewById(R.id.btnResetRules);
        tvStatus = findViewById(R.id.tvStatus);
        tvPercent = findViewById(R.id.tvPercent);
        tvTime = findViewById(R.id.tvTime);
        etFilter = findViewById(R.id.etFilter);
        etBase = findViewById(R.id.etBase);
        etStart = findViewById(R.id.etStart);
        etDigits = findViewById(R.id.etDigits);
        etSearch = findViewById(R.id.etSearch);
        etReplace = findViewById(R.id.etReplace);
        etPrefix = findViewById(R.id.etPrefix);
        etSuffix = findViewById(R.id.etSuffix);
        cbIgnoreCase = findViewById(R.id.cbIgnoreCase);
        cbPerFolder = findViewById(R.id.cbPerFolder);
        rgMode = findViewById(R.id.rgMode);
        spSort = findViewById(R.id.spSort);
        progress = findViewById(R.id.progress);
        groupNumber = findViewById(R.id.groupNumber);
        groupReplace = findViewById(R.id.groupReplace);
        groupAffix = findViewById(R.id.groupAffix);

        ArrayAdapter<CharSequence> sortAdapter = ArrayAdapter.createFromResource(this,
                R.array.sort_options, android.R.layout.simple_spinner_item);
        sortAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spSort.setAdapter(sortAdapter);
    }

    private void setupListeners() {
        TextWatcher watcher = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) { schedulePreview(); }
        };
        for (EditText et : new EditText[]{etFilter, etBase, etStart, etDigits, etSearch, etReplace, etPrefix, etSuffix}) {
            et.addTextChangedListener(watcher);
        }
        cbIgnoreCase.setOnCheckedChangeListener((b, c) -> schedulePreview());
        cbPerFolder.setOnCheckedChangeListener((b, c) -> schedulePreview());
        rgMode.setOnCheckedChangeListener((g, id) -> {
            updateModeGroups();
            schedulePreview();
        });
        spSort.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) { schedulePreview(); }
            @Override public void onNothingSelected(AdapterView<?> p) {}
        });

        btnPickFiles.setOnClickListener(v -> pickFiles());
        btnPickFolder.setOnClickListener(v -> pickFolder(false));
        btnPickFolderDeep.setOnClickListener(v -> pickFolder(true));
        btnStart.setOnClickListener(v -> confirmStart());
        btnCancel.setOnClickListener(v -> confirmCancel());
        btnReset.setOnClickListener(v -> resetAll());
        btnClearList.setOnClickListener(v -> clearList());
        btnResetRules.setOnClickListener(v -> resetRules());
        hdrChanged.setOnClickListener(v -> {
            AppState.previewChangedOpen = !AppState.previewChangedOpen;
            updatePreview();
        });
        hdrSame.setOnClickListener(v -> {
            AppState.previewSameOpen = !AppState.previewSameOpen;
            updatePreview();
        });
        btnExit.setOnClickListener(v -> exitApp());
    }

    // ================================================================== Auswahl

    private void pickFiles() {
        DebugLog.i("Button: pick files");
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("*/*")
                .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                .addFlags(URI_FLAGS | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        launch(i, REQ_FILES);
    }

    private void pickFolder(boolean recursive) {
        DebugLog.i(recursive ? "Button: pick folder incl. subfolders" : "Button: pick folder");
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
                .addFlags(URI_FLAGS | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        launch(i, recursive ? REQ_FOLDER_DEEP : REQ_FOLDER);
    }

    private void launch(Intent i, int req) {
        try {
            startActivityForResult(i, req);
        } catch (ActivityNotFoundException e) {
            DebugLog.e("No picker app found", e);
            toast(getString(R.string.err_no_picker));
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_EXPORT) {
            if (res == RESULT_OK && data != null && data.getData() != null) writeExport(data.getData());
            else DebugLog.i("Saving the log was cancelled");
            pendingExportName = null;
            return;
        }
        if (res != RESULT_OK || data == null) {
            DebugLog.i("Selection cancelled");
            return;
        }
        if (JobState.running) {
            toast(getString(R.string.wait_running));
            return;
        }
        if (req == REQ_FILES) {
            List<Uri> uris = new ArrayList<>();
            ClipData clip = data.getClipData();
            if (clip != null) {
                for (int k = 0; k < clip.getItemCount(); k++) {
                    Uri u = clip.getItemAt(k).getUri();
                    if (u != null) uris.add(u);
                }
            } else if (data.getData() != null) {
                uris.add(data.getData());
            }
            DebugLog.i("Files picked: " + uris.size());
            int persisted = 0;
            for (Uri u : uris) if (persist(u)) persisted++;
            if (persisted < uris.size()) {
                DebugLog.w("Persistent permission only for " + persisted + " of " + uris.size()
                        + " files – do not swipe the app away from recents while it is running.");
            }
            loadFiles(uris);
        } else if ((req == REQ_FOLDER || req == REQ_FOLDER_DEEP) && data.getData() != null) {
            Uri tree = data.getData();
            DebugLog.i("Folder picked" + (req == REQ_FOLDER_DEEP ? " (incl. subfolders): " : ": ") + tree);
            persist(tree);
            loadFolder(tree, req == REQ_FOLDER_DEEP);
        }
    }

    private boolean persist(Uri u) {
        try {
            getContentResolver().takePersistableUriPermission(u, URI_FLAGS);
            return true;
        } catch (Exception e) {
            try {
                getContentResolver().takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (Exception ignored) {
            }
            return false;
        }
    }

    private void releaseAllPersisted() {
        int n = 0;
        for (UriPermission p : getContentResolver().getPersistedUriPermissions()) {
            try {
                int flags = (p.isReadPermission() ? Intent.FLAG_GRANT_READ_URI_PERMISSION : 0)
                        | (p.isWritePermission() ? Intent.FLAG_GRANT_WRITE_URI_PERMISSION : 0);
                getContentResolver().releasePersistableUriPermission(p.getUri(), flags);
                n++;
            } catch (Exception ignored) {
            }
        }
        if (n > 0) DebugLog.i("Released old access permissions: " + n);
    }

    private void beginLoading(String statusText) {
        AppState.loading = true;
        AppState.loadingStartedAt = SystemClock.elapsedRealtime();
        refreshJobUi();
        tvStatus.setText(statusText);
        startTicker();
    }

    private void loadFiles(List<Uri> uris) {
        final int gen = ++AppState.loadGeneration;
        beginLoading(getString(R.string.loading_files));
        final ContentResolver cr = getContentResolver();
        AppState.BG.execute(() -> {
            List<FileItem> list = new ArrayList<>();
            int notRenamable = 0;
            for (Uri u : uris) {
                FileItem f = queryDocument(cr, u);
                if (f != null) {
                    if (!f.canRename) notRenamable++;
                    list.add(f);
                }
            }
            final int nr = notRenamable;
            ui.post(() -> {
                if (gen != AppState.loadGeneration) return;
                AppState.loading = false;
                int added = addItems(list);
                int dup = list.size() - added;
                if (added > 0) AppState.sources.add(getString(R.string.src_single, added));
                DebugLog.i("Added: " + added + " file(s)" + (dup > 0 ? ", " + dup + " were already selected" : "")
                        + (nr > 0 ? ", " + nr + " in a location without rename support" : "")
                        + " – total selection: " + AppState.items.size());
                for (FileItem f : list) DebugLog.i("  • " + f.name + (f.canRename ? "" : "  [not renamable]"));
                JobState.clearResult();
                addedToast(added, dup);
                afterLoad();
            });
        });
    }

    private FileItem queryDocument(ContentResolver cr, Uri u) {
        String name = null;
        long modified = 0;
        int flags = -1;
        try (Cursor c = cr.query(u, new String[]{Document.COLUMN_DISPLAY_NAME, Document.COLUMN_LAST_MODIFIED,
                Document.COLUMN_FLAGS}, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                name = c.getString(0);
                if (!c.isNull(1)) modified = c.getLong(1);
                if (!c.isNull(2)) flags = c.getInt(2);
            }
        } catch (Exception e) {
            DebugLog.e("File info not readable: " + u, e);
        }
        if (name == null) name = u.getLastPathSegment() != null ? u.getLastPathSegment() : "?";
        boolean isDoc = DocumentsContract.isDocumentUri(this, u);
        boolean canRename = isDoc && (flags == -1 || (flags & Document.FLAG_SUPPORTS_RENAME) != 0);
        String parent = isDoc ? parentKeyOf(u.getAuthority(), DocumentsContract.getDocumentId(u), "?") : "?";
        return new FileItem(u.toString(), name, modified, canRename, parent);
    }

    /** Schlüssel für den Elternordner – gleich, egal ob per „Dateien“ oder „Ordner“ gewählt. */
    private static String parentKeyOf(String authority, String docId, String fallback) {
        int slash = docId.lastIndexOf('/');
        return authority + ":" + (slash >= 0 ? docId.substring(0, slash) : fallback);
    }

    /** Eindeutiger Schlüssel einer Datei (gleich für Datei- und Ordner-URIs desselben Dokuments). */
    private String identityOf(String uriString) {
        Uri u = Uri.parse(uriString);
        try {
            if (DocumentsContract.isDocumentUri(this, u)) {
                return u.getAuthority() + "|" + DocumentsContract.getDocumentId(u);
            }
        } catch (Exception ignored) {
        }
        return uriString;
    }

    /** Fügt Dateien zur bestehenden Auswahl hinzu (ohne Doppelte). Rückgabe: Anzahl neu hinzugefügter. */
    private int addItems(List<FileItem> list) {
        Set<String> known = new HashSet<>();
        for (FileItem f : AppState.items) known.add(identityOf(f.uri));
        int added = 0;
        for (FileItem f : list) {
            if (known.add(identityOf(f.uri))) {
                AppState.items.add(f);
                added++;
            }
        }
        return added;
    }

    private void addedToast(int added, int dup) {
        toast(dup > 0 ? getString(R.string.added_toast_dup, added, dup, AppState.items.size())
                : getString(R.string.added_toast, added, AppState.items.size()));
    }

    private void loadFolder(Uri tree, boolean recursive) {
        final int gen = ++AppState.loadGeneration;
        beginLoading(getString(recursive ? R.string.scanning_deep : R.string.reading_folder));
        final ContentResolver cr = getContentResolver();
        final String auth = tree.getAuthority();
        final String defaultName = getString(R.string.folder_default);
        AppState.BG.execute(() -> {
            List<FileItem> list = new ArrayList<>();
            Map<String, Set<String>> sibs = new HashMap<>();
            String rootName = defaultName;
            int folders = 0;
            int skippedDirs = 0;
            String error = null;
            try {
                String treeId = DocumentsContract.getTreeDocumentId(tree);
                Uri treeDoc = DocumentsContract.buildDocumentUriUsingTree(tree, treeId);
                try (Cursor c = cr.query(treeDoc, new String[]{Document.COLUMN_DISPLAY_NAME}, null, null, null)) {
                    if (c != null && c.moveToFirst() && c.getString(0) != null) rootName = c.getString(0);
                }
                // Breitensuche: {Dokument-ID, Anzeigepfad, Tiefe}
                ArrayDeque<Object[]> queue = new ArrayDeque<>();
                Set<String> visited = new HashSet<>();
                queue.add(new Object[]{treeId, rootName, 0});
                visited.add(treeId);
                while (!queue.isEmpty()) {
                    if (gen != AppState.loadGeneration) return; // zurückgesetzt
                    Object[] cur = queue.poll();
                    String folderId = (String) cur[0];
                    String path = (String) cur[1];
                    int depth = (Integer) cur[2];
                    folders++;
                    String key = auth + ":" + folderId;
                    Set<String> names = new HashSet<>();
                    sibs.put(key, names);
                    Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, folderId);
                    try (Cursor c = cr.query(children, new String[]{Document.COLUMN_DOCUMENT_ID,
                            Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE, Document.COLUMN_LAST_MODIFIED,
                            Document.COLUMN_FLAGS}, null, null, null)) {
                        while (c != null && c.moveToNext()) {
                            String id = c.getString(0);
                            String name = c.getString(1);
                            if (id == null || name == null) continue;
                            names.add(name.toLowerCase(Locale.ROOT));
                            if (Document.MIME_TYPE_DIR.equals(c.getString(2))) {
                                if (recursive && depth < 40 && visited.add(id)) {
                                    queue.add(new Object[]{id, path + "/" + name, depth + 1});
                                } else {
                                    skippedDirs++;
                                }
                                continue;
                            }
                            long mod = c.isNull(3) ? 0 : c.getLong(3);
                            int flags = c.isNull(4) ? -1 : c.getInt(4);
                            boolean canRename = flags == -1 || (flags & Document.FLAG_SUPPORTS_RENAME) != 0;
                            Uri doc = DocumentsContract.buildDocumentUriUsingTree(tree, id);
                            FileItem f = new FileItem(doc.toString(), name, mod, canRename, key);
                            f.folder = path;
                            list.add(f);
                        }
                    } catch (Exception e) {
                        DebugLog.e("Folder not readable: \"" + path + "\"", e);
                    }
                    if (recursive && folders % 10 == 0) {
                        final String msg = getString(R.string.scanning_progress, folders, list.size());
                        ui.post(() -> {
                            if (gen == AppState.loadGeneration) tvStatus.setText(msg);
                        });
                    }
                }
            } catch (Exception e) {
                error = e.getClass().getSimpleName() + ": " + e.getMessage();
                DebugLog.e("Folder could not be read", e);
            }
            final String fName = rootName;
            final String fErr = error;
            final int fFolders = folders;
            final int fSkipped = skippedDirs;
            ui.post(() -> {
                if (gen != AppState.loadGeneration) return;
                AppState.loading = false;
                if (fErr != null) {
                    toast(getString(R.string.folder_read_fail));
                    refreshJobUi();
                    return;
                }
                for (Map.Entry<String, Set<String>> en : sibs.entrySet()) {
                    Set<String> sib = AppState.siblings.get(en.getKey());
                    if (sib == null) AppState.siblings.put(en.getKey(), en.getValue());
                    else sib.addAll(en.getValue());
                }
                int added = addItems(list);
                int dup = list.size() - added;
                AppState.sources.add(recursive
                        ? getString(R.string.src_folder_deep, fName, fFolders - 1, added)
                        : getString(R.string.src_folder, fName, added));
                DebugLog.i((recursive ? "Folder incl. subfolders added: \"" : "Folder added: \"")
                        + fName + "\" – " + added + " file(s) from " + fFolders + " folder(s)"
                        + (dup > 0 ? ", " + dup + " were already selected" : "")
                        + (!recursive && fSkipped > 0 ? ", " + fSkipped + " subfolders ignored" : "")
                        + " – total selection: " + AppState.items.size());
                for (FileItem f : list) DebugLog.i("  • " + f.folder + "/" + f.name);
                JobState.clearResult();
                if (!recursive && list.isEmpty() && fSkipped > 0) {
                    Toast.makeText(this, getString(R.string.only_subfolders, fName, fSkipped),
                            Toast.LENGTH_LONG).show();
                } else {
                    addedToast(added, dup);
                }
                afterLoad();
            });
        });
    }

    private void afterLoad() {
        updateSelectionText();
        updatePreview();
        refreshJobUi();
    }

    private void updateSelectionText() {
        if (AppState.items.isEmpty()) {
            tvSelection.setText(AppState.sources.isEmpty() ? getString(R.string.sel_none)
                    : getString(R.string.sel_none_found));
            return;
        }
        StringBuilder sb = new StringBuilder(getString(R.string.sel_count, AppState.items.size()));
        for (String s : AppState.sources) sb.append("\n   • ").append(s);
        sb.append('\n').append(getString(R.string.sel_more_hint));
        tvSelection.setText(sb);
    }

    // ================================================================== Regeln & Vorschau

    private void updateModeGroups() {
        int id = rgMode.getCheckedRadioButtonId();
        groupNumber.setVisibility(id == R.id.rbNumber ? View.VISIBLE : View.GONE);
        groupReplace.setVisibility(id == R.id.rbReplace ? View.VISIBLE : View.GONE);
        groupAffix.setVisibility(id == R.id.rbAffix ? View.VISIBLE : View.GONE);
    }

    private RenameRules readRules() {
        RenameRules r = new RenameRules();
        int id = rgMode.getCheckedRadioButtonId();
        r.mode = id == R.id.rbReplace ? RenameRules.MODE_REPLACE
                : id == R.id.rbAffix ? RenameRules.MODE_AFFIX : RenameRules.MODE_NUMBER;
        r.baseName = etBase.getText().toString();
        r.start = parseLong(etStart.getText().toString(), 1);
        r.digits = (int) Math.max(0, Math.min(9, parseLong(etDigits.getText().toString(), 3)));
        r.search = etSearch.getText().toString();
        r.replace = etReplace.getText().toString();
        r.ignoreCase = cbIgnoreCase.isChecked();
        r.perFolder = cbPerFolder.isChecked();
        r.prefix = etPrefix.getText().toString();
        r.suffix = etSuffix.getText().toString();
        return r;
    }

    private static long parseLong(String s, long def) {
        try {
            return Long.parseLong(s.trim());
        } catch (Exception e) {
            return def;
        }
    }

    /** Übersetzt einen Fehlercode aus Planner/RenameRules in die Sprache der Oberfläche. */
    private String reasonText(String code) {
        if (code == null) return "";
        if (code.startsWith("char:")) return getString(R.string.r_char, code.substring(5));
        switch (code) {
            case "no_rename": return getString(R.string.r_no_rename);
            case "unchanged": return getString(R.string.r_unchanged);
            case "empty_ext": return getString(R.string.r_empty_ext);
            case "dup": return getString(R.string.r_dup);
            case "exists": return getString(R.string.r_exists);
            case "empty": return getString(R.string.r_empty);
            case "only_ext": return getString(R.string.r_only_ext);
            case "invalid": return getString(R.string.r_invalid);
            case "ctrl": return getString(R.string.r_ctrl);
            case "trailing": return getString(R.string.r_trailing);
            case "too_long": return getString(R.string.r_too_long);
            default: return code;
        }
    }

    private void schedulePreview() {
        if (suppressWatch) return;
        ui.removeCallbacks(previewRunnable);
        ui.postDelayed(previewRunnable, 150);
    }

    private void updatePreview() {
        if (JobState.running) {
            // Oberfläche wurde während eines Laufs neu aufgebaut (z. B. Drehen): Kopfzeilen trotzdem füllen
            if (lastPlan == null) {
                int n = JobState.tasks != null ? JobState.tasks.size() : 0;
                tvPreviewSummary.setText(R.string.btn_running);
                setSection(hdrChanged, tvPreviewChanged, getString(R.string.sec_changed), n, null, false);
                setSection(hdrSame, tvPreviewSame, getString(R.string.sec_same), 0, null, false);
            }
            return;
        }
        if (AppState.items.isEmpty()) {
            lastPlan = null;
            tvPreviewSummary.setText(R.string.preview_none);
            setSection(hdrChanged, tvPreviewChanged, getString(R.string.sec_changed), 0, null, AppState.previewChangedOpen);
            setSection(hdrSame, tvPreviewSame, getString(R.string.sec_same), 0, null, AppState.previewSameOpen);
            updateButtons();
            return;
        }
        RenameRules rules = readRules();
        lastPlan = Planner.build(AppState.items, rules, etFilter.getText().toString(),
                spSort.getSelectedItemPosition(), AppState.siblings);

        StringBuilder sum = new StringBuilder(getString(R.string.sum_main, lastPlan.ok, lastPlan.skip));
        if (lastPlan.error > 0) sum.append(getString(R.string.sum_problem, lastPlan.error));
        if (lastPlan.filteredOut > 0) sum.append(getString(R.string.sum_filtered, lastPlan.filteredOut));
        if (rules.mode == RenameRules.MODE_REPLACE && rules.search.isEmpty()) {
            sum.append('\n').append(getString(R.string.sum_need_search));
        }
        if (lastPlan.entries.isEmpty()) sum.append('\n').append(getString(R.string.sum_no_match));
        tvPreviewSummary.setText(sum);

        int colOk = getColor(R.color.primary);
        int colSkip = getColor(R.color.text2);
        int colErr = getColor(R.color.danger);
        // Bereich 1: Dateien, die durch die aktuellen Eingaben geändert würden (Probleme zuerst)
        SpannableStringBuilder changed = new SpannableStringBuilder();
        int nChanged = 0;
        if (AppState.previewChangedOpen) {
            for (Planner.Entry e : lastPlan.entries) {
                if (e.status != Planner.ERROR || nChanged >= PREVIEW_MAX_LINES) continue;
                appendEntry(changed, e, "  ✗ " + e.newName + "  (" + getString(R.string.entry_skipped,
                        reasonText(e.msg)) + ")", colErr, false);
                nChanged++;
            }
            for (Planner.Entry e : lastPlan.entries) {
                if (e.status != Planner.OK || nChanged >= PREVIEW_MAX_LINES) continue;
                appendEntry(changed, e, "  → " + e.newName, colOk, true);
                nChanged++;
            }
            int all = lastPlan.ok + lastPlan.error;
            if (all > nChanged) changed.append('\n').append(getString(R.string.more_lines, all - nChanged));
        }
        // Bereich 2: gleichbleibende Dateien
        SpannableStringBuilder same = new SpannableStringBuilder();
        int nSame = 0;
        if (AppState.previewSameOpen) {
            for (Planner.Entry e : lastPlan.entries) {
                if (e.status != Planner.SKIP || nSame >= PREVIEW_MAX_LINES) continue;
                appendEntry(same, e, null, colSkip, false);
                nSame++;
            }
            if (lastPlan.skip > nSame) same.append('\n').append(getString(R.string.more_lines, lastPlan.skip - nSame));
        }
        String extra = lastPlan.error > 0 ? getString(R.string.sum_problem, lastPlan.error) : "";
        setSection(hdrChanged, tvPreviewChanged, getString(R.string.sec_changed), lastPlan.ok, extra,
                AppState.previewChangedOpen);
        tvPreviewChanged.setText(changed);
        setSection(hdrSame, tvPreviewSame, getString(R.string.sec_same), lastPlan.skip, null, AppState.previewSameOpen);
        tvPreviewSame.setText(same);
        updateButtons();
    }

    private void appendEntry(SpannableStringBuilder sb, Planner.Entry e, String line, int color, boolean bold) {
        if (sb.length() > 0) sb.append('\n');
        int s0 = sb.length();
        if (e.item.folder != null) sb.append(e.item.folder).append('/');
        sb.append(e.item.name);
        if (line == null) {
            sb.setSpan(new ForegroundColorSpan(color), s0, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            sb.append('\n');
            return;
        }
        sb.append('\n');
        int start = sb.length();
        sb.append(line);
        sb.setSpan(new ForegroundColorSpan(color), start, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        if (bold) sb.setSpan(new StyleSpan(Typeface.BOLD), start, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        sb.append('\n');
    }

    /** Setzt Kopfzeile (▾/▸ + Anzahl) und Sichtbarkeit eines ausklappbaren Vorschau-Bereichs. */
    private void setSection(TextView header, TextView body, String title, int count, String extra, boolean open) {
        header.setText((open ? "▾  " : "▸  ") + title + " (" + count + ")" + (extra != null ? extra : ""));
        boolean hasContent = lastPlan != null && (body == tvPreviewSame ? lastPlan.skip > 0
                : lastPlan.ok + lastPlan.error > 0);
        body.setVisibility(open && hasContent ? View.VISIBLE : View.GONE);
    }

    // ================================================================== Start / Abbruch

    private void confirmStart() {
        updatePreview();
        Planner.Plan plan = lastPlan;
        if (plan == null || plan.ok == 0) {
            toast(getString(R.string.nothing_to_rename));
            return;
        }
        StringBuilder msg = new StringBuilder(getString(R.string.confirm_msg, plan.ok));
        if (plan.error > 0) msg.append("\n\n").append(getString(R.string.confirm_problems, plan.error));
        msg.append("\n\n").append(getString(R.string.confirm_bg));
        new AlertDialog.Builder(this)
                .setTitle(R.string.confirm_title)
                .setMessage(msg)
                .setPositiveButton(R.string.btn_go, (d, w) -> startJob(plan))
                .setNegativeButton(R.string.btn_abort, null)
                .show();
    }

    private void startJob(Planner.Plan plan) {
        if (JobState.running) return;
        RenameRules rules = readRules();
        DebugLog.i("----- New job -----");
        DebugLog.i("Selection: " + AppState.items.size() + " file(s) from " + AppState.sources);
        DebugLog.i("Rule: " + rules.describe());
        DebugLog.i("Filter: \"" + etFilter.getText() + "\", sort option: " + spSort.getSelectedItemPosition());
        DebugLog.i("Plan: " + plan.ok + " to rename, " + plan.skip + " unchanged, " + plan.error
                + " problems, " + plan.filteredOut + " filtered out");
        List<JobState.Task> tasks = new ArrayList<>();
        for (Planner.Entry e : plan.entries) {
            if (e.status == Planner.OK) tasks.add(new JobState.Task(e.item, e.newName));
            else if (e.status == Planner.ERROR) {
                DebugLog.w("Skipped: \"" + e.item.name + "\" -> \"" + e.newName + "\": " + e.msg);
            }
        }

        if (android.os.Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF);
        }

        JobState.prepare(tasks, plan.twoPhase);
        JobState.status = getString(R.string.st_starting);
        try {
            startForegroundService(new Intent(this, RenameService.class));
        } catch (Exception e) {
            DebugLog.e("Background service could not be started", e);
            JobState.running = false;
            JobState.status = getString(R.string.start_failed_status);
            toast(getString(R.string.start_failed_toast));
        }
        refreshJobUi();
        startTicker();
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] results) {
        super.onRequestPermissionsResult(req, perms, results);
        if (req == REQ_NOTIF) {
            boolean ok = results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED;
            DebugLog.i("Notification permission: " + (ok ? "granted" : "denied (progress only visible in the app)"));
        }
    }

    private void confirmCancel() {
        if (!JobState.running) return;
        new AlertDialog.Builder(this)
                .setTitle(R.string.cancel_title)
                .setMessage(R.string.cancel_msg)
                .setPositiveButton(R.string.cancel_yes, (d, w) -> {
                    JobState.cancelRequested = true;
                    DebugLog.i("Button: cancel job");
                    JobState.status = getString(R.string.cancelling);
                    refreshJobUi();
                })
                .setNegativeButton(R.string.cancel_no, null)
                .show();
    }

    @Override
    public void onJobUpdate() {
        refreshJobUi();
        checkFinishedJob();
    }

    private void checkFinishedJob() {
        if (JobState.running || JobState.resultShown || JobState.summary == null) return;
        JobState.resultShown = true;
        if (JobState.tasks != null) {
            for (JobState.Task t : JobState.tasks) {
                Set<String> sib = AppState.siblings.get(t.item.parentKey);
                if (sib != null && !t.oldName.equals(t.item.name)) {
                    sib.remove(t.oldName.toLowerCase(Locale.ROOT));
                    sib.add(t.item.name.toLowerCase(Locale.ROOT));
                }
            }
        }
        updateSelectionText();
        updatePreview();
        new AlertDialog.Builder(this)
                .setTitle(JobState.failCount > 0 ? R.string.done_title_err : R.string.done_title)
                .setMessage(JobState.summary + (JobState.failCount > 0
                        ? "\n\n" + getString(R.string.done_err_hint) : ""))
                .setPositiveButton(R.string.ok, null)
                .setNeutralButton(R.string.show_log, (d, w) -> showLog(DebugLog.current()))
                .show();
    }

    private void startTicker() {
        ui.removeCallbacks(ticker);
        if (JobState.running || AppState.loading) ui.postDelayed(ticker, 1000);
    }

    /** Zeitzeile unter der Fortschrittsleiste: vergangene Zeit und Restzeit. */
    private void updateTimeText() {
        if (tvTime == null) return;
        if (JobState.running) {
            tvTime.setText(RenameService.timeLine(this));
            tvTime.setVisibility(View.VISIBLE);
        } else if (AppState.loading) {
            tvTime.setText(getString(R.string.time_elapsed,
                    TimeFmt.dur(SystemClock.elapsedRealtime() - AppState.loadingStartedAt)));
            tvTime.setVisibility(View.VISIBLE);
        } else if (JobState.summary != null && JobState.durationMs > 0) {
            tvTime.setText(getString(R.string.time_total, TimeFmt.dur(JobState.durationMs)));
            tvTime.setVisibility(View.VISIBLE);
        } else {
            tvTime.setVisibility(View.GONE);
        }
    }

    private void refreshJobUi() {
        boolean running = JobState.running;
        if (running) {
            int total = Math.max(1, JobState.total);
            int done = Math.min(JobState.done, total);
            progress.setIndeterminate(false);
            progress.setMax(total);
            progress.setProgress(done);
            int pct = (int) (done * 100L / total);
            tvPercent.setText(pct + " %");
            int files = JobState.tasks != null ? JobState.tasks.size() : 0;
            int filesDone = JobState.twoPhase ? done / 2 : done;
            tvStatus.setText(getString(R.string.progress_files, filesDone, files) + " · " + JobState.status
                    + (JobState.cancelRequested ? "\n" + getString(R.string.cancel_requested) : ""));
        } else if (AppState.loading) {
            progress.setIndeterminate(true);
            tvPercent.setText("");
        } else {
            progress.setIndeterminate(false);
            if (JobState.summary != null) {
                progress.setMax(100);
                progress.setProgress(100);
                tvPercent.setText("100 %");
                tvStatus.setText(JobState.summary);
            } else {
                progress.setMax(100);
                progress.setProgress(0);
                tvPercent.setText("0 %");
                tvStatus.setText(JobState.status.isEmpty() ? getString(R.string.status_ready) : JobState.status);
            }
        }
        updateTimeText();
        updateButtons();
    }

    private void updateButtons() {
        boolean running = JobState.running;
        boolean busy = running || AppState.loading;
        btnPickFiles.setEnabled(!busy);
        btnPickFolder.setEnabled(!busy);
        btnPickFolderDeep.setEnabled(!busy);
        btnReset.setEnabled(!running);
        btnClearList.setEnabled(!busy);
        btnResetRules.setEnabled(!running);
        btnStart.setEnabled(!busy && lastPlan != null && lastPlan.ok > 0);
        btnStart.setText(running ? getString(R.string.btn_running) : lastPlan != null && lastPlan.ok > 0
                ? getString(R.string.btn_start_n, lastPlan.ok) : getString(R.string.btn_start));
        btnCancel.setVisibility(running ? View.VISIBLE : View.GONE);
        for (View v : new View[]{etFilter, etBase, etStart, etDigits, etSearch, etReplace, etPrefix, etSuffix,
                cbIgnoreCase, cbPerFolder, spSort, rgMode.getChildAt(0), rgMode.getChildAt(1), rgMode.getChildAt(2)}) {
            v.setEnabled(!running);
        }
    }

    // ================================================================== Zurücksetzen / Beenden

    /** „Alles zurücksetzen“: Feld 1 (Auswahl, Filter, Reihenfolge) und Feld 2. */
    private void resetAll() {
        if (JobState.running) {
            toast(getString(R.string.not_while_running));
            return;
        }
        suppressWatch = true;
        etFilter.setText("");
        spSort.setSelection(0);
        applyDefaultRules();
        suppressWatch = false;
        clearSelectionInternal();
        afterReset();
        DebugLog.i("Button: reset all – all inputs and the selection were cleared");
        toast(getString(R.string.toast_reset_all));
    }

    /** „Liste leeren“: nur die Liste der ausgewählten Dateien. */
    private void clearList() {
        if (JobState.running || AppState.loading) {
            toast(getString(R.string.not_now));
            return;
        }
        if (AppState.items.isEmpty() && AppState.sources.isEmpty()) {
            toast(getString(R.string.list_already_empty));
            return;
        }
        int n = AppState.items.size();
        clearSelectionInternal();
        afterReset();
        DebugLog.i("Button: clear list – " + n + " file(s) removed from the selection (section 2 unchanged)");
        toast(getString(R.string.list_cleared, n));
    }

    /** „Feld zurücksetzen“: nur die Eingaben in Feld 2 auf Standard. */
    private void resetRules() {
        if (JobState.running) {
            toast(getString(R.string.not_while_running));
            return;
        }
        suppressWatch = true;
        applyDefaultRules();
        suppressWatch = false;
        updateModeGroups();
        updatePreview();
        DebugLog.i("Button: section 2 reset (selection kept)");
        toast(getString(R.string.rules_reset));
    }

    private void applyDefaultRules() {
        etBase.setText("");
        etStart.setText("1");
        etDigits.setText("3");
        etSearch.setText("");
        etReplace.setText("");
        etPrefix.setText("");
        etSuffix.setText("");
        cbIgnoreCase.setChecked(false);
        cbPerFolder.setChecked(false);
        rgMode.check(R.id.rbNumber);
    }

    private void clearSelectionInternal() {
        releaseAllPersisted();
        AppState.clear();
        JobState.clearResult();
    }

    private void afterReset() {
        updateModeGroups();
        updateSelectionText();
        updatePreview();
        refreshJobUi();
    }

    private void exitApp() {
        if (JobState.running) {
            new AlertDialog.Builder(this)
                    .setTitle(R.string.exit_title)
                    .setMessage(R.string.exit_msg)
                    .setPositiveButton(R.string.exit_bg, (d, w) -> {
                        DebugLog.i("Button: exit – job keeps running in the background");
                        moveTaskToBack(true);
                    })
                    .setNegativeButton(R.string.exit_cancel, (d, w) -> {
                        DebugLog.i("Button: exit – job is cancelled, app closes");
                        JobState.cancelRequested = true;
                        finishAndRemoveTask();
                    })
                    .setNeutralButton(R.string.back, null)
                    .show();
            return;
        }
        DebugLog.i("Button: exit app – session ends");
        DebugLog.close();
        finishAndRemoveTask();
        ui.postDelayed(() -> android.os.Process.killProcess(android.os.Process.myPid()), 400);
    }

    // ================================================================== Menü & Protokoll

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.main, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.menu_settings) {
            startActivity(new Intent(this, SettingsActivity.class));
        } else if (id == R.id.menu_log_view) {
            showLog(DebugLog.current());
        } else if (id == R.id.menu_log_save) {
            exportLog(DebugLog.current());
        } else if (id == R.id.menu_log_share) {
            shareLog(DebugLog.current());
        } else if (id == R.id.menu_log_all) {
            showAllLogs();
        } else if (id == R.id.menu_about) {
            showAbout();
        } else {
            return super.onOptionsItemSelected(item);
        }
        return true;
    }

    private void showLog(File f) {
        if (f == null || !f.exists()) {
            toast(getString(R.string.no_log));
            return;
        }
        TextView tv = new TextView(this);
        tv.setTypeface(Typeface.MONOSPACE);
        tv.setTextSize(11.5f);
        tv.setTextIsSelectable(true);
        tv.setTextColor(getColor(R.color.text));
        tv.setTextDirection(View.TEXT_DIRECTION_LTR);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        tv.setPadding(pad, pad / 2, pad, pad);
        tv.setText(readLogText(f));
        ScrollView sv = new ScrollView(this);
        sv.addView(tv);
        AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle(f.getName())
                .setView(sv)
                .setPositiveButton(R.string.close, null)
                .setNeutralButton(R.string.share, (d, w) -> shareLog(f))
                .setNegativeButton(R.string.save, (d, w) -> exportLog(f))
                .create();
        dlg.show();
        sv.post(() -> sv.fullScroll(View.FOCUS_DOWN));
    }

    private String readLogText(File f) {
        final int max = 300_000;
        try (RandomAccessFile raf = new RandomAccessFile(f, "r")) {
            long len = raf.length();
            long from = Math.max(0, len - max);
            raf.seek(from);
            byte[] buf = new byte[(int) (len - from)];
            raf.readFully(buf);
            String s = new String(buf, StandardCharsets.UTF_8);
            return from > 0 ? getString(R.string.log_truncated) + "\n" + s : s;
        } catch (Exception e) {
            return getString(R.string.log_read_fail, String.valueOf(e.getMessage()));
        }
    }

    private void exportLog(File f) {
        if (f == null || !f.exists()) {
            toast(getString(R.string.no_log));
            return;
        }
        pendingExportName = f.getName();
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_TITLE, f.getName());
        launch(i, REQ_EXPORT);
    }

    private void writeExport(Uri target) {
        if (pendingExportName == null) return;
        File f = new File(new File(getFilesDir(), "logs"), pendingExportName);
        try (InputStream in = new FileInputStream(f);
             OutputStream out = getContentResolver().openOutputStream(target, "wt")) {
            if (out == null) throw new IllegalStateException("Target not writable");
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            DebugLog.i("Log saved: " + f.getName() + " -> " + target);
            toast(getString(R.string.log_saved));
        } catch (Exception e) {
            DebugLog.e("Log could not be saved", e);
            toast(getString(R.string.save_failed));
        }
    }

    private void shareLog(File f) {
        if (f == null || !f.exists()) {
            toast(getString(R.string.no_log));
            return;
        }
        Uri u = LogProvider.uriFor(this, f);
        Intent send = new Intent(Intent.ACTION_SEND)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_STREAM, u)
                .putExtra(Intent.EXTRA_SUBJECT, "Debug log " + f.getName())
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        send.setClipData(ClipData.newRawUri(f.getName(), u));
        DebugLog.i("Sharing log: " + f.getName());
        try {
            startActivity(Intent.createChooser(send, getString(R.string.share_title)));
        } catch (ActivityNotFoundException e) {
            toast(getString(R.string.no_share_app));
        }
    }

    private void showAllLogs() {
        File[] files = DebugLog.all();
        if (files.length == 0) {
            toast(getString(R.string.no_logs));
            return;
        }
        String[] labels = new String[files.length];
        java.text.DateFormat df = DateFormat.getMediumDateFormat(this);
        java.text.DateFormat tf = DateFormat.getTimeFormat(this);
        File cur = DebugLog.current();
        for (int k = 0; k < files.length; k++) {
            Date d = new Date(files[k].lastModified());
            labels[k] = df.format(d) + " " + tf.format(d) + "  ·  "
                    + Math.max(1, files[k].length() / 1024) + " KB"
                    + (files[k].equals(cur) ? "  " + getString(R.string.log_current) : "");
        }
        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.logs_title, files.length))
                .setItems(labels, (d, which) -> showLog(files[which]))
                .setNegativeButton(R.string.close, null)
                .show();
    }

    private void showAbout() {
        String version = "?";
        try {
            PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), 0);
            version = pi.versionName;
        } catch (Exception ignored) {
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.app_name)
                .setMessage(getString(R.string.version_fmt, version) + "\n\n"
                        + getString(R.string.about_text) + "\n\n" + getString(R.string.about_log))
                .setPositiveButton(R.string.ok, null)
                .show();
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }
}
