package dev.aperture;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import dev.aperture.runtime.AMiniBackend;
import dev.aperture.runtime.ApertureRuntime;
import dev.aperture.storage.AppStore;
import dev.aperture.storage.AppStore.App;
import dev.aperture.ui.AndroidHost;
import dev.aperture.ui.BackApi33;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** The app library, source editor and runtime screen for Aperture Host. */
public class MainActivity extends Activity {
    private static final int HOME = 0, EDITOR = 1, RUNNING = 2, PICK_DOCUMENT = 40;
    private static final String ENTRY = "main.mini";
    private static final String TEMPLATE =
            "set window to gui_window(\"New app\", 360, 480)\n"
            + "gui_widget(window, {\"id\": 1, \"kind\": \"label\", \"text\": \"Hello from A Mini\"})\n"
            + "gui_widget(window, {\"id\": 2, \"kind\": \"button\", \"text\": \"Close\"})\n"
            + "set running to true\n"
            + "while running\n"
            + "    set event to gui_next_event(window)\n"
            + "    if event[\"type\"] is equal to \"close\"\n"
            + "        set running to false\n"
            + "    else\n"
            + "        if event[\"type\"] is equal to \"widget\" and event[\"id\"] is equal to 2\n"
            + "            set running to false\n"
            + "        end\n"
            + "    end\n"
            + "end\n"
            + "gui_close(window)\n";

    private AppStore store;
    private int screen = HOME;
    private App selected;
    private String currentFile;
    private String baseline;
    private EditText editor;
    private ApertureRuntime runtime;
    private Thread worker;
    private boolean returnToEditor;
    private boolean destroyed;
    private Object backCallback;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService imports = Executors.newSingleThreadExecutor();
    private final Runnable draftWriter = new Runnable() {
        public void run() { persistDraft(); }
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (Build.VERSION.SDK_INT >= 33) {
            backCallback = BackApi33.register(this, new Runnable() {
                public void run() { handleBack(); }
            });
        }
        try {
            store = new AppStore(this);
            store.seedExample();
            if (state != null && state.getBoolean("editor")) {
                App app = store.find(state.getString("app"));
                showEditor(app, state.getString("file", ENTRY));
            } else {
                showHome(null);
            }
        } catch (IOException e) {
            TextView error = new TextView(this);
            error.setText("Could not open app storage: " + e.getMessage());
            error.setPadding(dp(20), dp(20), dp(20), dp(20));
            setContentView(error);
        }
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(dp(16), dp(12), dp(16), dp(12));
        layout.setFitsSystemWindows(true);
        return layout;
    }

    private TextView label(String text, int size) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(size);
        view.setPadding(0, dp(5), 0, dp(5));
        return view;
    }

    private Button button(String title, final Runnable action) {
        Button view = new Button(this);
        view.setText(title);
        view.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { action.run(); }
        });
        return view;
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    private android.graphics.Bitmap defaultIcon(String name) {
        int size = dp(40);
        android.graphics.Bitmap bitmap = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Canvas canvas = new android.graphics.Canvas(bitmap);
        android.graphics.Paint paint = new android.graphics.Paint();
        paint.setAntiAlias(true);
        paint.setColor(0xFF3B82F6);
        canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint);
        paint.setColor(0xFFFFFFFF);
        paint.setTextSize(size * 0.5f);
        paint.setTextAlign(android.graphics.Paint.Align.CENTER);
        String letter = name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase(Locale.ROOT);
        android.graphics.Paint.FontMetrics metrics = paint.getFontMetrics();
        float textY = size / 2f - (metrics.ascent + metrics.descent) / 2f;
        canvas.drawText(letter, size / 2f, textY, paint);
        return bitmap;
    }

    private void error(String message) {
        if (destroyed || isFinishing()) return;
        new AlertDialog.Builder(this).setTitle("Aperture")
                .setMessage(message == null ? "Something went wrong." : message)
                .setPositiveButton("OK", null).show();
    }

    private void showHome(String message) {
        screen = HOME;
        editor = null;
        selected = null;
        currentFile = null;
        handler.removeCallbacks(draftWriter);
        setTitle("Aperture Host");
        ScrollView scroll = new ScrollView(this);
        LinearLayout content = column();
        scroll.addView(content);
        content.addView(label("App library", 26));
        content.addView(label("Installed A Mini applications", 15));
        if (message != null) content.addView(label(message, 16));
        content.addView(button("Create app", new Runnable() {
            public void run() { askName("Create app", "My app", new NameAction() {
                public void accept(String name) throws IOException {
                    Map<String, String> files = new LinkedHashMap<String, String>();
                    files.put(ENTRY, TEMPLATE);
                    showEditor(store.install(name, files), ENTRY);
                }
            }); }
        }));
        content.addView(button("Install from files", new Runnable() {
            public void run() { pickFiles(); }
        }));
        try {
            List<App> apps = store.list();
            if (apps.isEmpty()) content.addView(label("No apps installed yet.", 16));
            for (final App app : apps) {
                LinearLayout card = column();
                LinearLayout header = new LinearLayout(this);
                header.setOrientation(LinearLayout.HORIZONTAL);
                header.setGravity(Gravity.CENTER_VERTICAL);
                ImageView icon = new ImageView(this);
                if (store.hasIcon(app)) {
                    try {
                        android.graphics.Bitmap bitmap = android.graphics.BitmapFactory.decodeFile(store.iconFile(app).getAbsolutePath());
                        if (bitmap != null) icon.setImageBitmap(bitmap);
                        else icon.setImageBitmap(defaultIcon(app.name));
                    } catch (Exception e) { icon.setImageBitmap(defaultIcon(app.name)); }
                } else {
                    icon.setImageBitmap(defaultIcon(app.name));
                }
                LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(dp(40), dp(40));
                iconParams.setMarginEnd(dp(12));
                icon.setLayoutParams(iconParams);
                icon.setScaleType(ImageView.ScaleType.CENTER_CROP);
                header.addView(icon);
                header.addView(label(app.name, 21));
                card.addView(header);
                LinearLayout row = new LinearLayout(this);
                row.addView(button("Run", new Runnable() {
                    public void run() { runApp(app, false, ENTRY); }
                }));
                row.addView(button("Edit", new Runnable() {
                    public void run() {
                        try { showEditor(app, ENTRY); }
                        catch (IOException e) { error(e.getMessage()); }
                    }
                }));
                row.addView(button("Export", new Runnable() {
                    public void run() { exportApp(app); }
                }));
                row.addView(button("Delete", new Runnable() {
                    public void run() { confirmDelete(app); }
                }));
                card.addView(row);
                content.addView(card);
            }
        } catch (IOException e) {
            content.addView(label("Could not list apps: " + e.getMessage(), 16));
        }
        setContentView(scroll);
    }

    private void exportApp(final App app) {
        try {
            String bundle = store.export(app);
            String fileName = app.name.replaceAll("[^A-Za-z0-9._-]", "_") + ".aminiapp";
            android.content.Intent intent = new android.content.Intent(android.content.Intent.ACTION_CREATE_DOCUMENT);
            intent.addCategory(android.content.Intent.CATEGORY_OPENABLE);
            intent.setType("application/json");
            intent.putExtra(android.content.Intent.EXTRA_TITLE, fileName);
            exportAppBundle = bundle;
            startActivityForResult(intent, 41);
        } catch (IOException e) {
            error("Export failed: " + e.getMessage());
        }
    }

    private String exportAppBundle;

    private interface NameAction { void accept(String name) throws IOException; }

    private void askName(String title, String initial, final NameAction action) {
        final EditText field = new EditText(this);
        field.setSingleLine(true);
        field.setText(initial);
        field.setSelection(field.length());
        new AlertDialog.Builder(this).setTitle(title).setView(field)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("OK", new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface d, int which) {
                        try { action.accept(field.getText().toString()); }
                        catch (IOException e) { error(e.getMessage()); }
                    }
                }).show();
    }

    private void confirmDelete(final App app) {
        new AlertDialog.Builder(this).setTitle("Delete " + app.name + "?")
                .setMessage("This removes its source files, drafts and saved data.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete", new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface d, int which) {
                        try { store.delete(app); showHome("App deleted."); }
                        catch (IOException e) { error(e.getMessage()); }
                    }
                }).show();
    }

    private void pickFiles() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        try { startActivityForResult(intent, PICK_DOCUMENT); }
        catch (android.content.ActivityNotFoundException e) { error("No document picker is available."); }
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == 41 && result == RESULT_OK && data != null && exportAppBundle != null) {
            android.net.Uri uri = data.getData();
            if (uri != null) {
                try (java.io.OutputStream out = getContentResolver().openOutputStream(uri)) {
                    if (out != null) out.write(exportAppBundle.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                    toast("App exported.");
                } catch (java.io.IOException e) {
                    error("Export failed: " + e.getMessage());
                }
            }
            exportAppBundle = null;
            return;
        }
        if (request != PICK_DOCUMENT || result != RESULT_OK || data == null) return;
        final List<Uri> uris = new ArrayList<Uri>();
        ClipData clips = data.getClipData();
        if (clips != null) {
            for (int i = 0; i < clips.getItemCount(); i++) {
                if (clips.getItemAt(i).getUri() != null) uris.add(clips.getItemAt(i).getUri());
            }
        } else if (data.getData() != null) uris.add(data.getData());
        if (uris.isEmpty()) return;
        if (uris.size() > 32) { error("Choose at most 32 source files."); return; }
        imports.execute(new Runnable() {
            public void run() {
                try {
                    Map<String, String> files = new LinkedHashMap<String, String>();
                    String firstName = null;
                    for (Uri uri : uris) {
                        String name = documentName(uri);
                        if (name == null || !name.toLowerCase(Locale.ROOT).endsWith(".mini"))
                            throw new IOException("Choose .mini source files.");
                        if (firstName == null) firstName = name;
                        String destination = uris.size() == 1 ? ENTRY : name;
                        if (!AppStore.validSourceName(destination) || files.containsKey(destination))
                            throw new IOException("Use unique, simple .mini file names.");
                        try (InputStream in = getContentResolver().openInputStream(uri)) {
                            if (in == null) throw new IOException("Could not open " + name);
                            files.put(destination, AppStore.readText(in));
                        }
                    }
                    if (!files.containsKey(ENTRY))
                        throw new IOException("Select main.mini along with its modules.");
                    String suggested = uris.size() == 1
                            ? firstName.substring(0, firstName.length() - 5) : "Imported app";
                    final String name = suggested.length() > 80 ? suggested.substring(0, 80) : suggested;
                    final Map<String, String> imported = files;
                    runOnUiThread(new Runnable() {
                        public void run() {
                            if (destroyed || isFinishing()) return;
                            askName("Install app", name, new NameAction() {
                                public void accept(String title) throws IOException {
                                    App app = store.install(title, imported);
                                    showHome("Installed " + app.name + ".");
                                }
                            });
                        }
                    });
                } catch (final Exception e) {
                    runOnUiThread(new Runnable() {
                        public void run() { error("Import failed: " + e.getMessage()); }
                    });
                }
            }
        });
    }

    private String documentName(Uri uri) throws IOException {
        try (Cursor cursor = getContentResolver().query(uri,
                new String[] { OpenableColumns.DISPLAY_NAME }, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) return cursor.getString(0);
        }
        throw new IOException("Could not read document name");
    }

    private void showEditor(final App app, final String file) throws IOException {
        String saved = store.readSource(app, file);
        String text = store.hasDraft(app, file) ? store.readDraft(app, file) : saved;
        handler.removeCallbacks(draftWriter);
        screen = EDITOR;
        selected = app;
        currentFile = file;
        baseline = saved;
        setTitle(app.name + " · " + file);
        LinearLayout layout = column();
        layout.addView(label(app.name + " / " + file, 18));
        HorizontalScrollView toolbar = new HorizontalScrollView(this);
        LinearLayout tools = new LinearLayout(this);
        toolbar.addView(tools);
        tools.addView(button("Save", new Runnable() {
            public void run() { if (saveEditor()) toast("Saved."); }
        }));
        tools.addView(button("Run", new Runnable() {
            public void run() { if (saveEditor()) runApp(app, true, file); }
        }));
        tools.addView(button("Files", new Runnable() {
            public void run() { chooseSource(); }
        }));
        tools.addView(button("Revert", new Runnable() {
            public void run() { confirmRevert(); }
        }));
        if (!ENTRY.equals(file)) tools.addView(button("Delete file", new Runnable() {
            public void run() { confirmDeleteSource(); }
        }));
        layout.addView(toolbar);
        final EditText field = new EditText(this);
        field.setTypeface(Typeface.MONOSPACE);
        field.setTextSize(15);
        field.setGravity(Gravity.TOP | Gravity.START);
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        field.setHorizontallyScrolling(true);
        field.setText(text);
        field.setSelection(0);
        editor = field;
        layout.addView(field, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));
        field.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                handler.removeCallbacks(draftWriter);
                handler.postDelayed(draftWriter, 700);
            }
            public void afterTextChanged(Editable text) {}
        });
        setContentView(layout);
        if (!text.equals(saved)) toast("Recovered unsaved draft.");
    }

    private boolean dirty() {
        return screen == EDITOR && editor != null && !editor.getText().toString().equals(baseline);
    }

    private void persistDraft() {
        if (screen != EDITOR || editor == null || selected == null) return;
        try {
            if (dirty()) store.saveDraft(selected, currentFile, editor.getText().toString());
            else store.clearDraft(selected, currentFile);
        } catch (IOException e) { toast("Could not save draft: " + e.getMessage()); }
    }

    private boolean saveEditor() {
        if (editor == null || selected == null) return false;
        String text = editor.getText().toString();
        try {
            store.saveSource(selected, currentFile, text);
            store.clearDraft(selected, currentFile);
            baseline = text;
            handler.removeCallbacks(draftWriter);
            return true;
        } catch (IOException e) { error("Could not save: " + e.getMessage()); return false; }
    }

    private void chooseSource() {
        try {
            persistDraft();
            final List<String> names = store.sources(selected);
            final String[] choices = new String[names.size() + 1];
            for (int i = 0; i < names.size(); i++) choices[i] = names.get(i);
            choices[names.size()] = "New module…";
            new AlertDialog.Builder(this).setTitle("Source files").setItems(choices,
                    new android.content.DialogInterface.OnClickListener() {
                public void onClick(android.content.DialogInterface d, int which) {
                    if (which == names.size()) {
                        askName("New module", "module.mini", new NameAction() {
                            public void accept(String name) throws IOException {
                                String file = name.trim();
                                store.newSource(selected, file);
                                showEditor(selected, file);
                            }
                        });
                    } else {
                        try { showEditor(selected, names.get(which)); }
                        catch (IOException e) { error(e.getMessage()); }
                    }
                }
            }).setNegativeButton("Cancel", null).show();
        } catch (IOException e) { error(e.getMessage()); }
    }

    private void confirmRevert() {
        new AlertDialog.Builder(this).setTitle("Revert file?")
                .setMessage("Discard the current unsaved changes.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Revert", new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface d, int which) {
                        try {
                            handler.removeCallbacks(draftWriter);
                            store.clearDraft(selected, currentFile);
                            showEditor(selected, currentFile);
                        } catch (IOException e) { error(e.getMessage()); }
                    }
                }).show();
    }

    private void confirmDeleteSource() {
        new AlertDialog.Builder(this).setTitle("Delete " + currentFile + "?")
                .setMessage("Other source files may still import it.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Delete", new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface d, int which) {
                        try {
                            handler.removeCallbacks(draftWriter);
                            store.deleteSource(selected, currentFile);
                            store.clearDraft(selected, currentFile);
                            showEditor(selected, ENTRY);
                        } catch (IOException e) { error(e.getMessage()); }
                    }
                }).show();
    }

    private void runApp(final App app, boolean fromEditor, String file) {
        handler.removeCallbacks(draftWriter);
        screen = RUNNING;
        selected = app;
        currentFile = file;
        editor = null;
        returnToEditor = fromEditor;
        TextView loading = label("Loading " + app.name + "…", 20);
        loading.setPadding(dp(16), dp(16), dp(16), dp(16));
        loading.setFitsSystemWindows(true);
        setContentView(loading);
        final AndroidHost host = new AndroidHost();
        final ApertureRuntime active = new ApertureRuntime(host,
                new AMiniBackend(this, store.sourceDir(app), store.dataDir(app)));
        runtime = active;
        worker = new Thread(new Runnable() {
            public void run() {
                try { active.run(store.readSource(app, ENTRY), ENTRY); }
                catch (IOException e) { host.print("Could not load app: " + e.getMessage()); }
                finally {
                    runOnUiThread(new Runnable() {
                        public void run() {
                            if (destroyed || isFinishing() || runtime != active) return;
                            active.close();
                            runtime = null;
                            worker = null;
                            finishRun(host.message());
                        }
                    });
                }
            }
        }, "aperture-app");
        worker.start();
    }

    private void finishRun(String message) {
        if (returnToEditor && selected != null) {
            try {
                showEditor(selected, currentFile);
                if (message != null) error(message);
            } catch (IOException e) { showHome(e.getMessage()); }
        } else showHome(message == null ? "App closed." : message);
    }

    private void stopRuntime() {
        ApertureRuntime active = runtime;
        runtime = null;
        if (active != null) active.close();
        if (worker != null) worker.interrupt();
        worker = null;
    }

    @Override
    public void onBackPressed() { handleBack(); }

    private void handleBack() {
        if (screen == RUNNING) {
            stopRuntime();
            finishRun(null);
        } else if (screen == EDITOR) {
            if (!dirty()) {
                persistDraft();
                showHome(null);
            } else {
                new AlertDialog.Builder(this).setTitle("Leave editor?")
                        .setMessage("Save your changes before returning to the library?")
                        .setNegativeButton("Discard", new android.content.DialogInterface.OnClickListener() {
                            public void onClick(android.content.DialogInterface d, int which) {
                                handler.removeCallbacks(draftWriter);
                                try { store.clearDraft(selected, currentFile); }
                                catch (IOException e) { error(e.getMessage()); return; }
                                showHome(null);
                            }
                        })
                        .setNeutralButton("Cancel", null)
                        .setPositiveButton("Save", new android.content.DialogInterface.OnClickListener() {
                            public void onClick(android.content.DialogInterface d, int which) {
                                if (saveEditor()) showHome(null);
                            }
                        }).show();
            }
        } else finish();
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(draftWriter);
        persistDraft();
        super.onPause();
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        if (screen == EDITOR) persistDraft();
        if (selected != null && (screen == EDITOR || (screen == RUNNING && returnToEditor))) {
            state.putBoolean("editor", true);
            state.putString("app", selected.id);
            state.putString("file", currentFile);
        }
        super.onSaveInstanceState(state);
    }

    @Override
    protected void onDestroy() {
        destroyed = true;
        if (Build.VERSION.SDK_INT >= 33 && backCallback != null) {
            BackApi33.unregister(this, backCallback);
        }
        handler.removeCallbacks(draftWriter);
        stopRuntime();
        imports.shutdownNow();
        super.onDestroy();
    }
}
