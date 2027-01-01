package com.kw.gdx.layout.ui;
import com.kw.gdx.layout.asset.AssetFolders;
import com.kw.gdx.layout.asset.AssetIndex;
import com.kw.gdx.layout.asset.AtlasManifest;
import com.kw.gdx.layout.asset.ResourceTree;
import com.kw.gdx.layout.ui.Library;


import org.junit.Assume;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.awt.Canvas;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import javax.imageio.ImageIO;
import javax.swing.JList;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.JTree;
import javax.swing.SwingUtilities;
import javax.swing.event.PopupMenuEvent;
import javax.swing.event.PopupMenuListener;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.TreePath;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/** 资源库目录树 / 列表右键：新建文件夹（建在所选目录下并自动刷新选中）、仅空文件夹可删除。 */
public class LibraryFolderTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();

    private static Path image(Path file, int w, int h, Color color) throws Exception {
        Files.createDirectories(file.getParent());
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setColor(color);
        g.fillRect(0, 0, w, h);
        g.dispose();
        ImageIO.write(img, "png", file.toFile());
        return file;
    }

    private static Object field(Object target, String name) throws Exception {
        Field f = Library.class.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(target);
    }

    private static void filter(Library library) throws Exception {
        Method m = Library.class.getDeclaredMethod("filter");
        m.setAccessible(true);
        m.invoke(library);
    }

    private static void firePopup(JPopupMenu menu) {
        for (PopupMenuListener listener : menu.getPopupMenuListeners())
            listener.popupMenuWillBecomeVisible(new PopupMenuEvent(menu));
    }

    private static JMenuItem item(JPopupMenu menu, String textPrefix) {
        for (java.awt.Component c : menu.getComponents())
            if (c instanceof JMenuItem && !(c instanceof javax.swing.JMenu) && ((JMenuItem) c).getText().startsWith(textPrefix))
                return (JMenuItem) c;
        return null;
    }

    private static TreePath findPath(JTree tree, Object key) {
        for (int i = 0; i < tree.getRowCount(); i++) {
            TreePath path = tree.getPathForRow(i);
            Object node = path == null ? null : path.getLastPathComponent();
            if (node instanceof DefaultMutableTreeNode && java.util.Objects.equals(((DefaultMutableTreeNode) node).getUserObject(), key))
                return path;
        }
        return null;
    }

    @Test
    public void treeAndListMenusCreateFoldersInSelectedDirectoryAndDeleteEmptyOnes() throws Exception {
        Assume.assumeFalse(GraphicsEnvironment.isHeadless());
        Path root = Files.createDirectories(temp.newFolder("proj").toPath().resolve("assets"));
        Path images = Files.createDirectories(root.resolve("images"));
        image(images.resolve("a.png"), 4, 4, Color.RED);
        Path cocos = Files.createDirectories(root.resolve("cocos"));
        Path manifest = AtlasManifest.destination(cocos, "ui");
        AtlasManifest.create(manifest);
        AssetIndex index = new AssetIndex(root);
        Path home = AssetFolders.create(index, root, "home");
        Path tmp = AssetFolders.create(index, root, "tmp");

        AtomicReference<Path> newFolderTarget = new AtomicReference<>();
        AtomicReference<Path> removedTarget = new AtomicReference<>();
        AtomicBoolean createNested = new AtomicBoolean(false);
        StringBuilder status = new StringBuilder();
        Library[] holder = new Library[1];
        SwingUtilities.invokeAndWait(() -> {
            try {
                holder[0] = new Library(new Canvas(), (art, point) -> { }, status::append,
                        folder -> { }, (path, art) -> { }, (path, region) -> { },
                        folder -> {
                            newFolderTarget.set(folder);
                            if (createNested.get()) {
                                Path created = AssetFolders.create(index, folder, "新目录");
                                holder[0].assetsChanged();
                                holder[0].reveal(index.root.relativize(created));
                            }
                        },
                        folder -> {
                            removedTarget.set(folder);
                            AssetFolders.removeEmpty(index, folder);
                            holder[0].folderRemoved(index.root.relativize(folder));
                        },
                        new Library.ImageDrop() {
                            @Override
                            public void canvas(List<Path> files, java.awt.Point drop, Path folder) {
                            }

                            @Override
                            public void folder(List<Path> files, Path folder) {
                            }

                            @Override
                            public void atlas(List<Path> files, Path atlas) {
                            }
                        });
                Library library = holder[0];
                library.open(index);
                filter(library);
                ResourceTree nav = (ResourceTree) field(library, "navigation");
                JTree tree = nav.tree;
                JPopupMenu treeMenu = tree.getComponentPopupMenu();
                @SuppressWarnings("unchecked")
                JList<Object> list = (JList<Object>) field(library, "list");
                JPopupMenu listMenu = list.getComponentPopupMenu();
                assertNotNull(treeMenu);
                assertNotNull(listMenu);
                assertNotNull("空文件夹应显示在目录树", findPath(tree, Path.of("home")));

                // 分类「全部资源」：新建文件夹落到资源根目录，不显示删除空文件夹
                tree.setSelectionPath(findPath(tree, ResourceTree.Category.ALL));
                firePopup(treeMenu);
                JMenuItem newFolder = item(treeMenu, "新建文件夹");
                JMenuItem removeFolder = item(treeMenu, "删除空文件夹");
                assertNotNull(newFolder);
                assertNotNull(removeFolder);
                assertTrue(newFolder.isEnabled());
                assertFalse("分类节点不显示删除空文件夹", removeFolder.isVisible());
                newFolderTarget.set(null);
                newFolder.doClick(0);
                assertEquals(root.toAbsolutePath().normalize(), newFolderTarget.get());

                // 选中空文件夹：新建落在此目录内；可删除该空文件夹
                tree.setSelectionPath(findPath(tree, Path.of("home")));
                firePopup(treeMenu);
                newFolderTarget.set(null);
                newFolder.doClick(0);
                assertEquals(home.toAbsolutePath().normalize(), newFolderTarget.get());
                assertTrue(removeFolder.isVisible());
                assertTrue(removeFolder.isEnabled());
                assertEquals("删除空文件夹  home", removeFolder.getText());

                // 含图片的目录：仍可新建子文件夹，但不能删除
                tree.setSelectionPath(findPath(tree, Path.of("images")));
                firePopup(treeMenu);
                newFolderTarget.set(null);
                newFolder.doClick(0);
                assertEquals(images.toAbsolutePath().normalize(), newFolderTarget.get());
                assertTrue(removeFolder.isVisible());
                assertFalse("非空文件夹不可删除", removeFolder.isEnabled());

                // 合图文件节点：新建文件夹落到所在目录，不显示删除文件夹
                TreePath packs = findPath(tree, ResourceTree.Category.PACKS);
                assertNotNull("目录树应有合图分类", packs);
                tree.expandPath(packs);
                Path manifestKey = root.relativize(manifest.toAbsolutePath().normalize());
                TreePath manifestPath = findPath(tree, manifestKey);
                assertNotNull("展开合图分类后应显示合图文件节点", manifestPath);
                tree.setSelectionPath(manifestPath);
                firePopup(treeMenu);
                assertFalse("文件节点不显示删除文件夹", removeFolder.isVisible());
                newFolderTarget.set(null);
                newFolder.doClick(0);
                assertEquals(cocos.toAbsolutePath().normalize(), newFolderTarget.get());

                // 资源列表右键：在当前浏览目录新建文件夹
                tree.setSelectionPath(findPath(tree, Path.of("home")));
                filter(library);
                firePopup(listMenu);
                JMenuItem listNew = item(listMenu, "新建文件夹");
                assertNotNull(listNew);
                assertTrue(listNew.isEnabled());
                newFolderTarget.set(null);
                listNew.doClick(0);
                assertEquals(home.toAbsolutePath().normalize(), newFolderTarget.get());

                // 新建后自动刷新目录树并选中新文件夹，列表为空
                createNested.set(true);
                listNew.doClick(0);
                Path created = home.resolve("新目录");
                assertTrue("新文件夹应写入磁盘", Files.isDirectory(created));
                assertTrue(index.folders.contains(Path.of("home/新目录")));
                assertNotNull("刷新后目录树应出现新文件夹", findPath(tree, Path.of("home/新目录")));
                Object selectedNode = ((DefaultMutableTreeNode) tree.getLastSelectedPathComponent()).getUserObject();
                assertEquals(Path.of("home/新目录"), selectedNode);
                assertEquals("空文件夹浏览列表应为空", 0, list.getModel().getSize());
                assertEquals("资源总数不受空文件夹影响", 2, index.files.size());

                // 删除空文件夹 tmp：目录树移除，浏览中的目录回到全部资源
                tree.setSelectionPath(findPath(tree, Path.of("tmp")));
                firePopup(treeMenu);
                assertTrue(removeFolder.isVisible());
                assertTrue(removeFolder.isEnabled());
                assertEquals("删除空文件夹  tmp", removeFolder.getText());
                removedTarget.set(null);
                removeFolder.doClick(0);
                assertEquals(tmp.toAbsolutePath().normalize(), removedTarget.get());
                assertFalse(Files.exists(tmp));
                assertNull("删除后目录树不再有该节点", findPath(tree, Path.of("tmp")));
                assertFalse(index.folders.contains(Path.of("tmp")));
                Object fallback = ((DefaultMutableTreeNode) tree.getLastSelectedPathComponent()).getUserObject();
                assertEquals("被删目录的浏览应回到全部资源", ResourceTree.Category.ALL, fallback);
                library.moveImages = (files, folder) -> { };
                tree.setSelectionPath(findPath(tree, Path.of("images")));
                list.setSelectedIndex(0);
                firePopup(listMenu);
                assertTrue(item(listMenu, "移动到目录").isVisible());
                assertEquals(javax.swing.TransferHandler.COPY_OR_MOVE, list.getTransferHandler().getSourceActions(list));
                Path source = images.resolve("a.png");
                com.kw.gdx.layout.asset.ImageMove moved = new com.kw.gdx.layout.asset.ImageMove(
                        index, java.util.Collections.singletonList(source), home);
                library.imagesMoved(moved.paths);
                assertEquals(Path.of("home/a.png"), list.getSelectedValue());
                assertEquals(home, library.currentFolder());
                tree.setSelectionPath(findPath(tree, Path.of("cocos")));
                list.setSelectedIndex(0);
                firePopup(listMenu);
                assertFalse(item(listMenu, "移动到目录").isVisible());
                assertEquals(javax.swing.TransferHandler.MOVE, list.getTransferHandler().getSourceActions(list));
            } catch (Exception ex) {
                throw new RuntimeException(ex);
            }
        });
        holder[0].dispose();
    }
}
