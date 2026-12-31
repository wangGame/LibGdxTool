package com.kw.gdx.layout;

import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.utils.JsonValue;
import com.kw.gdx.layout.canvas.Board;
import com.kw.gdx.layout.canvas.PreviewScene;
import com.kw.gdx.layout.core.*;
import com.kw.gdx.layout.core.LayoutDocument.Node;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public class WorkspaceTest {
    @Rule public final TemporaryFolder temp = new TemporaryFolder();

    @Test public void restoreNamedTabsAndViewAndSkipDeletedFiles() throws Exception {
        Path root = temp.newFolder().toPath();
        LayoutTab a = tab(root.resolve("A.json")), b = tab(root.resolve("B.json"));
        try {
            JsonValue data = Workspace.encode(root, Arrays.asList(a,b), b);
            Workspace restored = Workspace.decode(root, data);
            assertEquals(2, restored.entries.size());
            assertSame(restored.entries.get(1), restored.active);
            Workspace.Entry entry = restored.active;
            assertSame(entry.doc.root.children.get(1), entry.selected);
            assertTrue(entry.locked.contains(entry.doc.root.children.get(0)));
            assertEquals(2.5f, entry.scale, .001f);
            assertEquals(88f, entry.vertical.get(0), .001f);
            assertEquals(47, entry.treeY);
            Files.delete(b.file.path);
            restored = Workspace.decode(root, data);
            assertEquals(1, restored.skipped);
            assertEquals(a.file.path, restored.active.doc.file);
        } finally {
            a.drafts.shutdown();
            b.drafts.shutdown();
        }
    }

    private LayoutTab tab(Path path) throws Exception {
        LayoutDocument doc = LayoutDocument.blank();
        for (int i=0; i<2; i++) doc.insert(doc.root, "same", null, "", 5, 9, 10, 10);
        LayoutFile file = new LayoutFile(doc, path.getParent());
        file.save(path, false);
        PreviewScene scene = new PreviewScene(doc, path.getParent());
        Board.Page page = new Board.Page(scene, new History(), doc.root.children.get(1),
                Collections.emptyList(), false, 2.5f, 10, 20, Collections.singletonList(88f), Collections.emptyList());
        LayoutTab tab = new LayoutTab(file, page, "", s -> fail(s));
        tab.locked.add(doc.root.children.get(0));
        tab.treeY = 47;
        return tab;
    }

    @Test public void clipboardSnapshotsOnlyOuterSelectionAndRebasesResources() throws Exception {
        Path root = temp.newFolder().toPath();
        LayoutDocument doc = LayoutDocument.blank();
        Node group = doc.insert(doc.root, "folder", null, "", 0,0,10,10);
        Node image = doc.insert(group, "child", "a.png", "", 1,2,4,4);
        doc.insert(group, "font", "../fonts/title.fnt", "", 2,3,5,6);
        PreviewScene from = new PreviewScene(doc, root.resolve("src"));
        from.actors.put(group, new Actor());
        from.actors.put(image, new Actor());
        Prefab.Clipboard clip = new Prefab.Clipboard();
        clip.copy(from, new java.util.HashSet<>(Arrays.asList(group, image)));
        image.data.get("FileData").get("Path").set("edited.png");
        assertEquals(1, clip.size());
        LayoutDocument dest = LayoutDocument.blank();
        dest.insert(dest.root, "folder", null, "", 0,0,10,10);
        Node pasted = clip.materialize(0, dest, root.resolve("dest"), dest.root).root.children.get(0);
        assertEquals("folder_2", pasted.name);
        assertEquals("../src/a.png", pasted.children.get(0).data.get("FileData").getString("Path"));
        assertEquals("../fonts/title.fnt", pasted.children.get(1).data.get("LabelBMFontFile_CNB").getString("Path"));
        assertNotEquals(pasted.data.getInt("ActionTag"), pasted.children.get(0).data.getInt("ActionTag"));
    }
}
