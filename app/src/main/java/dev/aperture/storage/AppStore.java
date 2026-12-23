package dev.aperture.storage;

import android.content.Context;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Stores installed source files and each app's working data in the host's private storage. */
public final class AppStore {
    private static final int MAX_SOURCE_BYTES = 1024 * 1024;
    private final Context context;
    private final File root;

    public static final class App {
        public final String id;
        public final String name;
        App(String id, String name) { this.id = id; this.name = name; }
        @Override public String toString() { return name; }
    }

    public AppStore(Context context) throws IOException {
        this.context = context.getApplicationContext();
        root = new File(context.getFilesDir(), "aperture/apps");
        ensureDirectory(root);
    }

    private static void ensureDirectory(File dir) throws IOException {
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("Could not create storage");
    }

    public static String readText(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int n;
        while ((n = in.read(buffer)) != -1) {
            if (out.size() + n > MAX_SOURCE_BYTES) throw new IOException("Source exceeds 1 MiB");
            out.write(buffer, 0, n);
        }
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }

    private static String readFile(File file) throws IOException {
        try (InputStream in = new FileInputStream(file)) { return readText(in); }
    }

    private static void writeFile(File file, String text) throws IOException {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > MAX_SOURCE_BYTES) throw new IOException("Source exceeds 1 MiB");
        ensureDirectory(file.getParentFile());
        File temp = File.createTempFile("save-", ".tmp", file.getParentFile());
        try {
            try (FileOutputStream out = new FileOutputStream(temp)) { out.write(bytes); }
            if (!temp.renameTo(file)) throw new IOException("Could not save file");
        } finally { if (temp.exists()) temp.delete(); }
    }

    private static String validName(String name) throws IOException {
        String result = name.trim();
        if (result.isEmpty() || result.length() > 80) throw new IOException("Use a name of 1 to 80 characters");
        return result;
    }

    public static boolean validSourceName(String name) {
        return name != null && name.length() <= 100 && name.matches("[A-Za-z_][A-Za-z0-9_-]*\\.mini");
    }

    private File appDir(App app) { return new File(root, app.id); }
    public File sourceDir(App app) { return new File(appDir(app), "src"); }
    public File dataDir(App app) { return new File(appDir(app), "data"); }

    private File sourceFile(App app, String name) throws IOException {
        if (!validSourceName(name)) throw new IOException("Use a simple file name ending in .mini");
        return new File(sourceDir(app), name);
    }

    public App find(String id) throws IOException {
        for (App app : list()) if (app.id.equals(id)) return app;
        throw new IOException("App was not found");
    }

    public List<App> list() throws IOException {
        List<App> apps = new ArrayList<App>();
        File[] dirs = root.listFiles();
        if (dirs == null) throw new IOException("Could not list apps");
        for (File dir : dirs) {
            if (!dir.isDirectory() || !new File(dir, "name.txt").isFile()
                    || !new File(dir, "src/main.mini").isFile()) continue;
            apps.add(new App(dir.getName(), readFile(new File(dir, "name.txt"))));
        }
        Collections.sort(apps, new Comparator<App>() {
            public int compare(App a, App b) { return a.name.compareToIgnoreCase(b.name); }
        });
        return apps;
    }

    public App install(String name, Map<String, String> files) throws IOException {
        name = validName(name);
        if (!files.containsKey("main.mini")) throw new IOException("An app needs main.mini");
        for (String file : files.keySet()) {
            if (!validSourceName(file)) throw new IOException("Invalid source file name: " + file);
        }
        App app = new App(UUID.randomUUID().toString(), name);
        File dir = appDir(app);
        ensureDirectory(dir);
        try {
            ensureDirectory(sourceDir(app));
            ensureDirectory(dataDir(app));
            for (Map.Entry<String, String> entry : files.entrySet()) {
                writeFile(sourceFile(app, entry.getKey()), entry.getValue());
            }
            writeFile(new File(dir, "name.txt"), name);
            return app;
        } catch (IOException e) {
            removeTree(dir);
            throw e;
        }
    }

    public List<String> sources(App app) throws IOException {
        List<String> names = new ArrayList<String>();
        File[] files = sourceDir(app).listFiles();
        if (files == null) throw new IOException("Could not list source files");
        for (File file : files) if (file.isFile() && validSourceName(file.getName())) names.add(file.getName());
        Collections.sort(names);
        return names;
    }

    public String readSource(App app, String name) throws IOException { return readFile(sourceFile(app, name)); }
    public void saveSource(App app, String name, String source) throws IOException {
        writeFile(sourceFile(app, name), source);
    }
    public void newSource(App app, String name) throws IOException {
        File file = sourceFile(app, name);
        if (file.exists()) throw new IOException("That file already exists");
        writeFile(file, "# A Mini module\n");
    }
    public void deleteSource(App app, String name) throws IOException {
        if ("main.mini".equals(name)) throw new IOException("The entry file cannot be deleted");
        if (!sourceFile(app, name).delete()) throw new IOException("Could not delete source file");
    }

    public boolean hasDraft(App app, String name) throws IOException { return draftFile(app, name).isFile(); }
    private File draftFile(App app, String name) throws IOException {
        if (!validSourceName(name)) throw new IOException("Invalid source file name");
        return new File(new File(appDir(app), "drafts"), name);
    }
    public void saveDraft(App app, String name, String source) throws IOException {
        writeFile(draftFile(app, name), source);
    }
    public String readDraft(App app, String name) throws IOException { return readFile(draftFile(app, name)); }
    public void clearDraft(App app, String name) throws IOException { draftFile(app, name).delete(); }

    public void delete(App app) throws IOException {
        if (!removeTree(appDir(app))) throw new IOException("Could not delete all app files");
    }

    private static boolean removeTree(File file) {
        boolean ok = true;
        File[] children = file.listFiles();
        if (children != null) for (File child : children) ok = removeTree(child) && ok;
        return file.delete() && ok;
    }

    public void seedExample() throws IOException {
        if (context.getSharedPreferences("aperture_library", Context.MODE_PRIVATE).getBoolean("seeded", false)) return;
        String source;
        try (InputStream in = context.getAssets().open("apps/counter.mini")) { source = readText(in); }
        java.util.Map<String, String> files = new java.util.LinkedHashMap<String, String>();
        files.put("main.mini", source);
        install("Counter", files);
        context.getSharedPreferences("aperture_library", Context.MODE_PRIVATE).edit().putBoolean("seeded", true).apply();
    }
}
