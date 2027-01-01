package com.kw.gdx.layout.util;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.util.RecoveryDraft;


import javax.swing.SwingUtilities;
import java.io.IOException;
import java.nio.file.Path;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/** 快照在编辑线程采集。写入和清理串行执行，避免保存后旧写入重新生成草稿。 */
public final class AutoSave {
    // 批量换图可能同时产生上百个草稿。共用串行队列，空闲后退出，避免每个标签常驻一个线程。
    private static final ExecutorService IO = new ThreadPoolExecutor(0, 1, 1, TimeUnit.SECONDS,
            new LinkedBlockingQueue<>(), r -> {
        Thread thread = new Thread(r, "layout-recovery");
        thread.setDaemon(false);
        return thread;
    });
    private final Consumer<String> warning;
    private final Path directory;
    private RecoveryDraft active;
    private String name;
    private long revision = -1;
    private boolean writing, closed;
    private long generation;

    public AutoSave(Path directory, Consumer<String> warning) {
        this.directory = directory;
        this.warning = warning;
    }

    public boolean saved(long current) { return active != null && revision == current; }

    public void capture(Path root, Path base, Path file, LayoutDocument doc, long current, Runnable saved) {
        if (closed || writing || revision == current) return;
        if (active == null) {
            active = new RecoveryDraft(directory);
            name = file == null ? root + " / 未命名布局" : file.toString();
        }
        RecoveryDraft target = active;
        long version = generation;
        RecoveryDraft.Snapshot snapshot = new RecoveryDraft.Snapshot(root, base, name, doc);
        writing = true;
        IO.execute(() -> {
            try {
                target.write(snapshot);
                SwingUtilities.invokeLater(() -> {
                    if (active != target || version != generation) return;
                    revision = current;
                    saved.run();
                });
            } catch (Exception ex) {
                report("自动保存失败    " + ex.getMessage());
            } finally {
                SwingUtilities.invokeLater(() -> {
                    if (version == generation) writing = false;
                });
            }
        });
    }

    public void adopt(RecoveryDraft draft, String label) {
        clear();
        active = draft;
        name = label;
    }

    /** 路径变更不增加撤销版本。允许立即排队重写，并将旧草稿保留到原子替换成功。 */
    public void invalidatePaths(Path root, Path file) {
        generation++;
        revision = -1;
        writing = false;
        name = file == null ? root + " / 未命名布局" : file.toString();
    }

    public void clear() {
        RecoveryDraft old = active;
        generation++;
        writing = false;
        active = null;
        revision = -1;
        if (old != null) IO.execute(() -> {
            try { old.delete(); }
            catch (IOException ex) { report("清理恢复草稿失败    " + ex.getMessage()); }
        });
    }

    private void report(String message) {
        SwingUtilities.invokeLater(() -> warning.accept(message));
    }

    public java.util.concurrent.Future<?> shutdown() {
        closed = true;
        clear();
        return IO.submit(() -> { });
    }
}
