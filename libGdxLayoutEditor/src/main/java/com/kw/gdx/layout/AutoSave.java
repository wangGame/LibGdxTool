package com.kw.gdx.layout;

import javax.swing.SwingUtilities;
import java.io.IOException;
import java.nio.file.Path;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/** 快照在编辑线程采集。写入和清理串行执行，避免保存后旧写入重新生成草稿。 */
final class AutoSave {
    private final ExecutorService io = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "layout-recovery");
        thread.setDaemon(false);
        return thread;
    });
    private final Consumer<String> warning;
    private final Path directory;
    private RecoveryDraft active;
    private String name;
    private long revision = -1;
    private boolean writing;

    AutoSave(Path directory, Consumer<String> warning) {
        this.directory = directory;
        this.warning = warning;
    }

    boolean saved(long current) { return active != null && revision == current; }

    void capture(Path root, Path base, Path file, LayoutDocument doc, long current, Runnable saved) {
        if (writing || revision == current) return;
        if (active == null) {
            active = new RecoveryDraft(directory);
            name = file == null ? root + " / 未命名布局" : file.toString();
        }
        RecoveryDraft target = active;
        RecoveryDraft.Snapshot snapshot = new RecoveryDraft.Snapshot(root, base, name, doc);
        writing = true;
        io.execute(() -> {
            try {
                target.write(snapshot);
                SwingUtilities.invokeLater(() -> {
                    if (active != target) return;
                    revision = current;
                    saved.run();
                });
            } catch (Exception ex) {
                report("自动保存失败    " + ex.getMessage());
            } finally {
                SwingUtilities.invokeLater(() -> writing = false);
            }
        });
    }

    void adopt(RecoveryDraft draft, String label) {
        clear();
        active = draft;
        name = label;
    }

    void clear() {
        RecoveryDraft old = active;
        active = null;
        revision = -1;
        if (old != null) io.execute(() -> {
            try { old.delete(); }
            catch (IOException ex) { report("清理恢复草稿失败    " + ex.getMessage()); }
        });
    }

    private void report(String message) {
        SwingUtilities.invokeLater(() -> warning.accept(message));
    }

    java.util.concurrent.Future<?> shutdown() {
        clear();
        java.util.concurrent.Future<?> done = io.submit(() -> { });
        io.shutdown();
        return done;
    }
}
