package com.kw.gdx.layout.ui;
import com.kw.gdx.layout.asset.AssetIndex.Art;

import com.kw.gdx.layout.asset.AssetIndex;
import com.kw.gdx.layout.asset.AtlasManifest;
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
import java.util.concurrent.atomic.AtomicReference;

import javax.imageio.ImageIO;
import javax.swing.JList;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.SwingUtilities;
import javax.swing.event.PopupMenuEvent;
import javax.swing.event.PopupMenuListener;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/** 资源库右键菜单：合图卡片 / 目录树可移除指定子图，浏览合图时子图行可直接「从合图移除」，只读合图不提供入口。 */
public class LibraryAtlasRemoveTest {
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

    private static void setField(Object target, String name, Object value) throws Exception {
        Field f = Library.class.getDeclaredField(name);
        f.setAccessible(true);
        f.set(target, value);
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
            if (c instanceof JMenuItem && !(c instanceof JMenu) && ((JMenuItem) c).getText().startsWith(textPrefix))
                return (JMenuItem) c;
        return null;
    }

    private static JMenu submenu(JPopupMenu menu, String text) {
        for (java.awt.Component c : menu.getComponents())
            if (c instanceof JMenu && text.equals(((JMenu) c).getText())) return (JMenu) c;
        return null;
    }

    private static int rowOf(JList<Object> list, java.util.function.Predicate<Object> matcher) {
        for (int i = 0; i < list.getModel().getSize(); i++)
            if (matcher.test(list.getModel().getElementAt(i))) return i;
        return -1;
    }

    @Test
    public void libraryPopupRemovesAtlasRegionsFromCardAndBrowsedSubImage() throws Exception {
        Assume.assumeFalse(GraphicsEnvironment.isHeadless());
        Path root = Files.createDirectories(temp.newFolder("proj").toPath().resolve("assets"));
        Path manifest = AtlasManifest.destination(Files.createDirectories(root.resolve("cocos")), "ui");
        AtlasManifest.create(manifest);
        Path a = image(root.resolve("images/a.png"), 8, 6, Color.RED);
        Path b = image(root.resolve("images/b.png"), 10, 5, Color.BLUE);
        Path c = image(root.resolve("images/c.png"), 6, 6, Color.GREEN);
        AtlasManifest.add(manifest, a, root);
        AtlasManifest.add(manifest, b, root);
        AtlasManifest.add(manifest, c, root);
        AssetIndex index = new AssetIndex(root);

        AtomicReference<Path> removedManifest = new AtomicReference<>();
        AtomicReference<String> removedRegion = new AtomicReference<>();
        StringBuilder status = new StringBuilder();
        Library[] holder = new Library[1];
        SwingUtilities.invokeAndWait(() -> {
            try {
                holder[0] = new Library(new Canvas(), (art, point) -> { }, status::append,
                        folder -> { }, (path, art) -> { },
                        (path, region) -> {
                            removedManifest.set(path);
                            removedRegion.set(region);
                        },
                        folder -> { }, folder -> { },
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
                @SuppressWarnings("unchecked")
                JList<Object> list = (JList<Object>) field(library, "list");
                JPopupMenu menu = list.getComponentPopupMenu();
                assertNotNull(menu);

                // 列表中的可编辑合图卡片：右键「移除合图图片」子菜单列出全部子图
                int card = rowOf(list, value -> value instanceof Path && ((Path) value).toString().endsWith("ui.atlas.json"));
                assertTrue("资源列表应显示合图卡片", card >= 0);
                list.setSelectedIndex(card);
                firePopup(menu);
                JMenuItem single = item(menu, "从合图移除");
                assertNotNull(single);
                assertFalse("合图卡片上不显示单个子图移除项", single.isVisible());
                JMenu removeItems = submenu(menu, "移除合图图片");
                assertNotNull(removeItems);
                assertTrue(removeItems.isVisible());
                assertEquals(3, removeItems.getItemCount());
                assertEquals("images/a", removeItems.getItem(0).getText());
                assertEquals("images/b", removeItems.getItem(1).getText());
                assertEquals("images/c", removeItems.getItem(2).getText());
                removeItems.getItem(1).doClick(0);
                assertEquals(manifest.toAbsolutePath().normalize(), removedManifest.get());
                assertEquals("images/b", removedRegion.get());

                // 浏览可编辑合图后右键子图：提供「从合图移除 子图名」
                setField(library, "scope", root.relativize(manifest));
                setField(library, "parts", AssetIndex.regions(manifest));
                filter(library);
                int sub = rowOf(list, value -> value instanceof Art && "images/b".equals(((Art) value).region));
                assertTrue("浏览合图时应列出子图", sub >= 0);
                list.setSelectedIndex(sub);
                firePopup(menu);
                single = item(menu, "从合图移除");
                assertNotNull(single);
                assertTrue(single.isVisible());
                assertTrue(single.isEnabled());
                assertEquals("从合图移除  images/b", single.getText());
                removeItems = submenu(menu, "移除合图图片");
                assertFalse("浏览子图列表时不再显示合图卡片子菜单", removeItems.isVisible());
                removedManifest.set(null);
                removedRegion.set(null);
                single.doClick(0);
                assertEquals(manifest.toAbsolutePath().normalize(), removedManifest.get());
                assertEquals("images/b", removedRegion.get());

                // 只读合图（普通 plist）浏览子图时不提供移除入口
                Path readOnly = Files.writeString(root.resolve("cocos/legacy.plist"), "<plist/>");
                Art legacy = new Art(readOnly, root.resolve("cocos/legacy.png"), "old", 0, 0, 4, 4, false);
                setField(library, "scope", Path.of("cocos/legacy.plist"));
                setField(library, "parts", List.of(legacy));
                filter(library);
                list.setSelectedIndex(0);
                firePopup(menu);
                single = item(menu, "从合图移除");
                assertNotNull(single);
                assertFalse("普通合图保持只读", single.isVisible());
                assertFalse(submenu(menu, "移除合图图片").isVisible());
            } catch (Exception ex) {
                throw new RuntimeException(ex);
            }
        });
        holder[0].dispose();
    }
}
