package com.kw.gdx.layout;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import javax.swing.SwingUtilities;
import java.nio.file.*;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.Assert.*;

public class LayoutBrowserTest {
    @Rule public TemporaryFolder tmp=new TemporaryFolder();

    @Test public void nestedScenesAndEmptyDirectoriesSurviveReopening() throws Exception {
        Path project=tmp.getRoot().toPath();
        Path root=Files.createDirectories(project.resolve("assets/cocos"));
        Path dir=Files.createDirectories(root.resolve("大厅/弹窗"));
        Path empty=Files.createDirectory(LayoutBrowser.destination(root,"未使用",false));
        Path scene=LayoutBrowser.destination(dir,"奖励.json",true);
        LayoutBrowser.createScene(scene,720,1280);
        assertEquals(720,LayoutDocument.read(scene).width,0);
        assertEquals(1280,LayoutDocument.read(scene).height,0);
        try { LayoutBrowser.createScene(scene,200,100); fail("overwritten"); }
        catch(FileAlreadyExistsException expected) { assertEquals(720,LayoutDocument.read(scene).width,0); }
        AssetIndex index=new AssetIndex(project);
        assertTrue(index.layoutFolders.contains(empty));
        AtomicReference<Path> opened=new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> {
            LayoutBrowser browser=new LayoutBrowser(opened::set);
            browser.refresh(index,"");
            browser.reveal(empty);
            assertEquals(empty,browser.directory());
            browser.refresh(index,"奖励");
            assertEquals(4,browser.tree.getRowCount());
            assertNull(opened.get());
            browser.tree.setSelectionRow(3);
            assertEquals(scene,opened.get());
            assertEquals(dir,browser.directory());
            browser.refresh(index,"");
            assertEquals(scene,browser.tree.getLastSelectedPathComponent() instanceof javax.swing.tree.DefaultMutableTreeNode?
                ((javax.swing.tree.DefaultMutableTreeNode)browser.tree.getLastSelectedPathComponent()).getUserObject():null);
        });
    }

    @Test public void rejectsPathTraversalAndBlankNames() {
        for(String name:new String[]{"..","../abc","a/b","a\\b"," ",".json"}) {
            try { LayoutBrowser.destination(tmp.getRoot().toPath(),name,true); fail(name); }
            catch(IllegalArgumentException expected) { assertNotNull(expected.getMessage()); }
        }
    }
}
