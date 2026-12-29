package ch.plum.dishonoredrecomp;

import android.app.Activity;
import android.content.ClipData;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Run the pinned engine's importer before its first autostart. Only the signed source is allowed. */
public final class ImportActivity extends Activity {
    private static final ExecutorService WORK = Executors.newSingleThreadExecutor();
    private TextView message;
    private ProgressBar bar;
    private volatile boolean stopped;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setGravity(Gravity.CENTER);
        layout.setBackgroundColor(Color.rgb(16, 20, 24));
        message = new TextView(this);
        message.setTextSize(19);
        message.setTextColor(Color.WHITE);
        message.setGravity(Gravity.CENTER);
        message.setText("Preparing Dishonored…");
        layout.addView(message, -1, -2);
        bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(1000);
        bar.setIndeterminate(true);
        layout.addView(bar, getResources().getDisplayMetrics().widthPixels * 2 / 3, -2);
        setContentView(layout);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        ClipData clip = getIntent().getClipData();
        Uri grant = clip != null && clip.getItemCount() == 1 ? clip.getItemAt(0).getUri() : null;
        WORK.execute(() -> {
            try {
                String folder = prepare(grant);
                runOnUiThread(() -> {
                    if (stopped || isFinishing()) return;
                    boolean turnip = new File(getApplicationInfo().nativeLibraryDir, "libvulkan_turnip.so").isFile();
                    startActivity(new Intent(this, PlayActivity.class)
                            // v0.1.13's single-core fallback for a rendering thread crash on Thor.
                            .putExtra("env", "TM_PARALLEL_JIT=0" + (turnip ? ";AC_VK_DRIVER=turnip" : ""))
                            .putExtra("game_dir", folder).putExtra("autostart", true));
                    finish();
                });
            } catch (Exception e) {
                android.util.Log.e("DishonoredImport", "Import failed", e);
                runOnUiThread(() -> {
                    if (stopped) return;
                    getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                    bar.setVisibility(android.view.View.GONE);
                    message.setText("Dishonored could not start\n" + e.getMessage()
                            + "\nReturn to PortHub and press Play to retry.");
                });
            }
        });
    }

    private String prepare(Uri grant) throws IOException {
        Uri source;
        String folder;
        long bytes;
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                getAssets().open("porthub/source.txt"), StandardCharsets.UTF_8))) {
            source = Uri.parse(reader.readLine());
            bytes = Long.parseLong(reader.readLine());
            folder = "PortHub_" + UUID.fromString(reader.readLine());
            prefix = reader.readLine();
            if (prefix == null) prefix = "";
            if (!prefix.isEmpty()) prefix += "/";
        }
        File root = new File(getFilesDir(), folder);
        File ready = new File(root, ".import-ok");
        if (ready.isFile()) {
            if (!GameImporter.installed(root)) throw new IOException("Reconnect the storage containing the game.");
            return folder;
        }
        File dest = null;
        long free = -1;
        for (File volume : getExternalFilesDirs(null)) {
            if (volume == null) continue;
            File candidate = new File(volume, folder);
            long available = volume.getUsableSpace();
            if (available > free) { dest = candidate; free = available; }
        }
        if (!"content".equals(source.getScheme()) || !source.equals(grant))
            throw new IOException("The original archive is needed for the first launch.");
        if (dest == null || bytes <= 0 || bytes > free - (250L << 20))
            throw new IOException("Free space for the extracted game on internal storage or an SD card.");
        extract(source, root, dest, bytes);
        if (!GameImporter.installed(root) || !ready.createNewFile())
            throw new IOException("The original Windows installation is incomplete.");
        return folder;
    }

    // Keep UE3 directory scans off emulated storage. Small files live in private storage.
    // The larger assets live in the app's external directory, linked from the same tree.
    private void extract(Uri source, File root, File dest, long expected) throws IOException {
        byte[] buf = new byte[256 * 1024];
        long copied = 0, last = 0;
        boolean small = getFilesDir().getUsableSpace() > (768L << 20);
        long internalBudget = small ? 256L << 20 : 0;
        try (java.io.InputStream raw = getContentResolver().openInputStream(source)) {
            if (raw == null) throw new IOException("The selected archive is unavailable.");
            try (java.util.zip.ZipInputStream zip = new java.util.zip.ZipInputStream(
                    new java.io.BufferedInputStream(raw, 1 << 20))) {
                java.util.zip.ZipEntry entry;
                while ((entry = zip.getNextEntry()) != null) {
                    if (stopped) throw new IOException("Import stopped.");
                    if (entry.isDirectory()) continue;
                    String path = relative(entry.getName());
                    if (path == null || !GameImporter.wanted(path)) continue;
                    File file = new File(root, path);
                    File payload = new File(dest, path);
                    // Never follow an old link to write data, including on an interrupted import.
                    if (java.nio.file.Files.isSymbolicLink(file.toPath()) || file.isFile()) {
                        if (!file.delete()) throw new IOException("Cannot restart import.");
                    }
                    ensureDir(file.getParentFile());
                    boolean local = entry.getSize() >= 0 && entry.getSize() <= Math.min(buf.length, internalBudget);
                    File target = local ? file : payload;
                    ensureDir(target.getParentFile());
                    try (java.io.FileOutputStream out = new java.io.FileOutputStream(target)) {
                        int n;
                        while ((n = zip.read(buf)) != -1) {
                            if (stopped) throw new IOException("Import stopped.");
                            if (n > expected - copied) throw new IOException("Archive contents changed. Set up again.");
                            out.write(buf, 0, n);
                            copied += n;
                            long now = android.os.SystemClock.elapsedRealtime();
                            if (now - last >= 200) {
                                last = now;
                                showProgress(path, (int) Math.min(999, copied * 1000.0 / expected));
                            }
                        }
                    }
                    if (local) internalBudget -= entry.getSize();
                    else try {
                        android.system.Os.symlink(payload.getAbsolutePath(), file.getAbsolutePath());
                    } catch (android.system.ErrnoException e) {
                        throw new IOException("Cannot link the imported game files.", e);
                    }
                }
            }
        }
        if (copied != expected) throw new IOException("Files changed or missing. Set up again.");
    }

    private static void ensureDir(File dir) throws IOException {
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("Cannot create game directory.");
    }

    // Match the same single wrapper folder accepted by PortHub, without accepting a
    // second game or any path escaping the selected installation.
    private String relative(String name) throws IOException {
        String path = name.replace('\\', '/');
        if (path.startsWith("/") || path.contains("//")) throw new IOException("Invalid archive path.");
        for (String part : path.split("/"))
            if (".".equals(part) || "..".equals(part)) throw new IOException("Invalid archive path.");
        if (prefix.isEmpty()) return path;
        return path.startsWith(prefix) ? path.substring(prefix.length()) : null;
    }

    private String prefix;

    private void showProgress(String file, int value) {
        runOnUiThread(() -> {
            if (stopped) return;
            bar.setIndeterminate(false);
            bar.setProgress(value);
            message.setText("Importing Dishonored  " + (value / 10) + "%\n" + file);
        });
    }

    @Override protected void onDestroy() {
        stopped = true;
        super.onDestroy();
    }
}
