package com.kw.gdx.layout.ui;
import com.kw.gdx.layout.asset.AssetIndex;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.ui.LayoutBrowser;


import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import java.awt.event.MouseEvent;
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
            // 没有布局的目录默认不显示
            browser.reveal(empty);
            assertNull(browser.selected());
            assertEquals(root,browser.directory());
            // 本次会话新建的空目录保留显示，便于继续往里新建场景
            browser.keep(empty);
            browser.refresh(index,"");
            browser.reveal(empty);
            assertEquals(empty,browser.directory());
            browser.refresh(index,"奖励");
            assertEquals(4,browser.tree.getRowCount());
            assertNull(opened.get());
            browser.tree.setSelectionRow(3);
            // 单击只登记待打开；拖拽期间会取消，避免 load() 重建树打断拖动
            assertNull("延迟打开前不应触发",opened.get());
            browser.flushOpen();
            assertEquals(scene,opened.get());
            assertEquals(dir,browser.directory());
            browser.refresh(index,"");
            assertEquals(scene,browser.tree.getLastSelectedPathComponent() instanceof javax.swing.tree.DefaultMutableTreeNode?
                ((javax.swing.tree.DefaultMutableTreeNode)browser.tree.getLastSelectedPathComponent()).getUserObject():null);
        });
    }

    @Test public void latestClickSurvivesLoadingAndSameRowCanBeRetried() throws Exception {
        Path root = tmp.newFolder("assets").toPath();
        Path a = root.resolve("A.json"), b = root.resolve("B.json"), c = root.resolve("C.json");
        for (Path path : java.util.Arrays.asList(a,b,c)) LayoutBrowser.createScene(path,200,200);
        AssetIndex index = new AssetIndex(root);
        SwingUtilities.invokeAndWait(() -> {
            java.util.List<Path> opened = new java.util.ArrayList<>();
            boolean[] busy = {true};
            LayoutBrowser browser = new LayoutBrowser(opened::add, () -> busy[0]);
            browser.refresh(index, "");
            browser.tree.setSize(400,400);
            browser.reveal(a);
            int first = browser.tree.getLeadSelectionRow();
            browser.tree.setSelectionRow(first+1);
            browser.flushOpen();
            browser.tree.setSelectionRow(first+2);
            browser.revealLoaded(a);
            browser.flushOpen();
            assertTrue(opened.isEmpty());
            busy[0] = false;
            browser.flushOpen();
            assertEquals(java.util.Collections.singletonList(c), opened);
            java.awt.Rectangle row = browser.tree.getRowBounds(first+2);
            for (int id : new int[]{MouseEvent.MOUSE_PRESSED, MouseEvent.MOUSE_DRAGGED, MouseEvent.MOUSE_RELEASED}) {
                MouseEvent event = new MouseEvent(browser.tree,id,1,0,
                        row.x+5+(id==MouseEvent.MOUSE_PRESSED ? 0 : 1),row.y+8,1,false,
                        id==MouseEvent.MOUSE_DRAGGED ? MouseEvent.NOBUTTON : MouseEvent.BUTTON1);
                browser.tree.dispatchEvent(event);
            }
            browser.flushOpen();
            assertEquals(java.util.Arrays.asList(c,c),opened);
        });
    }

    @Test public void onlyDirectoriesWithLayoutsAreShown() throws Exception {
        Path project=tmp.getRoot().toPath();
        Path root=Files.createDirectories(project.resolve("assets/cocos"));
        Files.createDirectories(root.resolve("bg/按钮"));
        Path unused=Files.createDirectories(root.resolve("未使用"));
        Path layoutDir=Files.createDirectories(root.resolve("大厅/弹窗"));
        Path scene=LayoutBrowser.destination(layoutDir,"奖励.json",true);
        LayoutBrowser.createScene(scene,720,1280);
        AssetIndex index=new AssetIndex(project);
        SwingUtilities.invokeAndWait(() -> {
            LayoutBrowser browser=new LayoutBrowser(p->{ });
            browser.refresh(index,"");
            javax.swing.tree.DefaultMutableTreeNode model=
                (javax.swing.tree.DefaultMutableTreeNode)browser.tree.getModel().getRoot();
            assertEquals("根下只保留有布局的目录",1,model.getChildCount());
            javax.swing.tree.DefaultMutableTreeNode hall=
                (javax.swing.tree.DefaultMutableTreeNode)model.getChildAt(0);
            assertEquals("大厅",((Path)hall.getUserObject()).getFileName().toString());
            assertEquals(1,hall.getChildCount());
            javax.swing.tree.DefaultMutableTreeNode popup=
                (javax.swing.tree.DefaultMutableTreeNode)hall.getChildAt(0);
            assertEquals("弹窗",((Path)popup.getUserObject()).getFileName().toString());
            assertEquals(1,popup.getChildCount());
            assertEquals(scene,((javax.swing.tree.DefaultMutableTreeNode)popup.getChildAt(0)).getUserObject());

            browser.keep(unused);
            browser.refresh(index,"");
            javax.swing.tree.DefaultMutableTreeNode after=
                (javax.swing.tree.DefaultMutableTreeNode)browser.tree.getModel().getRoot();
            assertEquals("新建的空目录保留显示",2,after.getChildCount());
        });
    }

    @Test public void rejectsPathTraversalAndBlankNames() {
        for(String name:new String[]{"..","../abc","a/b","a\\b"," ",".json"}) {
            try { LayoutBrowser.destination(tmp.getRoot().toPath(),name,true); fail(name); }
            catch(IllegalArgumentException expected) { assertNotNull(expected.getMessage()); }
        }
    }

    @Test public void dropFolderResolvesDirectoryFileAndEmptyTarget() throws Exception {
        Path project=tmp.getRoot().toPath();
        Path root=Files.createDirectories(project.resolve("assets/cocos"));
        Path folder=Files.createDirectories(root.resolve("页面"));
        Path scene=LayoutBrowser.destination(folder,"s.json",true);
        LayoutBrowser.createScene(scene,720,1280);
        AssetIndex index=new AssetIndex(project);

        javax.swing.tree.DefaultMutableTreeNode dirNode=
            new javax.swing.tree.DefaultMutableTreeNode(folder,true);
        javax.swing.tree.DefaultMutableTreeNode fileNode=
            new javax.swing.tree.DefaultMutableTreeNode(scene,false);
        assertEquals("拖到目录节点→该目录",folder,
            LayoutBrowser.dropFolder(index,new javax.swing.tree.TreePath(dirNode)));
        assertEquals("拖到文件节点→其所在目录",folder,
            LayoutBrowser.dropFolder(index,new javax.swing.tree.TreePath(fileNode)));
        assertEquals("拖到树外空白→布局根",root,
            LayoutBrowser.dropFolder(index,null));
    }
}
