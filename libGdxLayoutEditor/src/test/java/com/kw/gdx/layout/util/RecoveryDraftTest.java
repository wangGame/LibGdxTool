package com.kw.gdx.layout.util;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.LayoutFile;
import com.kw.gdx.layout.util.AutoSave;
import com.kw.gdx.layout.util.RecoveryDraft;


import com.badlogic.gdx.utils.JsonValue;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import javax.swing.SwingUtilities;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.*;

public class RecoveryDraftTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();

    @Test public void recoverLatestWithoutTouchingOriginalOrSharingActiveDraft() throws Exception {
        Path root = temp.newFolder("assets").toPath(), dir = temp.newFolder("drafts").toPath();
        Path base = Files.createDirectories(root.resolve("cocos"));
        Path file = base.resolve("测试.json");
        LayoutDocument original = LayoutDocument.blank(640, 480);
        original.insert(original.root, "icon", "../images/bg.png", "", 0, 0, 25, 25);
        Files.write(file, new LayoutFile(original,base).encode(base));
        byte[] before = Files.readAllBytes(file);
        LayoutDocument doc = LayoutDocument.read(file);
        try (RecoveryDraft draft = new RecoveryDraft(dir)) {
            draft.write(new RecoveryDraft.Snapshot(root,base,file.toString(),doc));
            doc.json.addChild("extra", new JsonValue("保留\n动画"));
            doc.root.children.get(0).data.get("FileData").get("Path").set("../images/next.png");
            draft.write(new RecoveryDraft.Snapshot(root,base,file.toString(),doc));
            assertTrue(RecoveryDraft.available(dir).isEmpty());
        }
        RecoveryDraft recovered = RecoveryDraft.available(dir).get(0);
        assertTrue(recovered.claim());
        RecoveryDraft.Snapshot saved = recovered.read();
        assertEquals(base, saved.base);
        assertEquals(root, saved.root);
        LayoutDocument copy = saved.document();
        assertNull(copy.file);
        assertEquals("保留\n动画", copy.json.getString("extra"));
        assertEquals("../images/next.png",copy.root.children.get(0).resource());
        Path destination = base.resolve("copy.json");
        new LayoutFile(copy, saved.base).save(destination, false);
        JsonValue used = LayoutDocument.read(destination).json.get("Content").get("Content").get("UsedResources");
        assertEquals(1, used.size);
        assertEquals("images/next.png", used.getString(0));
        assertArrayEquals(before, Files.readAllBytes(file));
        recovered.delete();
        assertTrue(RecoveryDraft.available(dir).isEmpty());
    }

    @Test public void autoSaveSkipsSameRevisionAndQueuesCleanupAfterPendingWrite() throws Exception {
        Path root = temp.newFolder("assets").toPath(), dir = temp.newFolder("drafts").toPath();
        AtomicReference<String> error = new AtomicReference<>();
        AutoSave auto = new AutoSave(dir, error::set);
        LayoutDocument doc = LayoutDocument.blank();
        CountDownLatch saved = new CountDownLatch(1);
        SwingUtilities.invokeAndWait(() -> auto.capture(root, root, null, doc, 1, saved::countDown));
        assertTrue(saved.await(5, TimeUnit.SECONDS));
        AtomicReference<java.util.concurrent.Future<?>> done = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> {
            assertTrue(auto.saved(1));
            auto.capture(root,root,null,doc,1,() -> error.set("重复写入"));
            auto.capture(root,root,null,doc,2,() -> error.set("已过期"));
            done.set(auto.shutdown());
        });
        done.get().get(5, TimeUnit.SECONDS);
        SwingUtilities.invokeAndWait(() -> assertNull(error.get()));
        assertTrue(RecoveryDraft.available(dir).isEmpty());
    }

    @Test public void pathChangeReplacesPendingDraftAtSameRevision() throws Exception {
        Path root = temp.newFolder("assets").toPath(), dir = temp.newFolder("drafts").toPath();
        AtomicReference<String> error = new AtomicReference<>();
        AutoSave auto = new AutoSave(dir, error::set);
        LayoutDocument doc = LayoutDocument.blank();
        CountDownLatch saved = new CountDownLatch(1);
        SwingUtilities.invokeAndWait(() -> {
            auto.capture(root, root, null, doc, 1, () -> error.set("旧草稿"));
            Path file = root.resolve("moved.json");
            auto.invalidatePaths(root, file);
            auto.capture(root, root, file, doc, 1, saved::countDown);
        });
        assertTrue(saved.await(5, TimeUnit.SECONDS));
        assertNull(error.get());
        auto.shutdown().get(5, TimeUnit.SECONDS);
    }

    @Test public void corruptDraftDoesNotHideOtherUnsavedLayouts() throws IOException {
        Path dir = temp.newFolder("drafts").toPath();
        Files.write(dir.resolve("invalid.draft"), new byte[0]);
        try (RecoveryDraft draft = new RecoveryDraft(dir)) {
            draft.write(new RecoveryDraft.Snapshot(dir,dir,"新画布",LayoutDocument.blank(320,200)));
        }
        assertEquals(2, RecoveryDraft.available(dir).size());
    }
}
