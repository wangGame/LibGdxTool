package com.kw.gdx.layout.ui;
import com.kw.gdx.layout.asset.AssetIndex.Art;

import com.kw.gdx.layout.canvas.Artwork;
import com.kw.gdx.layout.canvas.Board;
import com.kw.gdx.layout.canvas.PreviewScene;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.LayoutDocument.Node;
import com.kw.gdx.layout.ui.Library;
import com.kw.gdx.layout.ui.PropertiesPanel;



import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import org.junit.Test;

import javax.swing.JComboBox;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.TransferHandler;
import java.awt.datatransfer.StringSelection;
import java.lang.reflect.Field;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.*;

/** 纹理行下拉匹配、拖放导入与图片节点显示逻辑（headless，不启动 GL 窗口）。 */
public class TextureDropTest {

    private static Art texture(String relative) {
        Path file = Paths.get("").toAbsolutePath().normalize().resolve(relative);
        return new Art(file, file, null, 0, 0, 0, 0, false);
    }

    private static Art region(String atlas, String name) {
        Path file = Paths.get("").toAbsolutePath().normalize().resolve(atlas);
        return new Art(file, file.resolveSibling("ui.png"), name, 0, 0, 16, 16, false);
    }

    private static Art font() {
        Path file = Paths.get("").toAbsolutePath().normalize().resolve("font/a.fnt");
        return new Art(file, file, null, 0, 0, 0, 0, false);
    }

    private static JComboBox<?> combo(PropertiesPanel panel) {
        try {
            Field f = PropertiesPanel.class.getDeclaredField("texture");
            f.setAccessible(true);
            return (JComboBox<?>) f.get(panel);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static JPanel textureLine(PropertiesPanel panel) {
        try {
            Field f = PropertiesPanel.class.getDeclaredField("textureLine");
            f.setAccessible(true);
            return (JPanel) f.get(panel);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    @Test public void switchingTexturesReusesModelAndDraggingDoesNotScanAssets() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Board board = new Board(n -> {}, s -> fail(s), s -> {});
            PreviewScene scene = new PreviewScene(LayoutDocument.blank(), Paths.get("").toAbsolutePath());
            scene.create();
            board.scene = scene;
            board.selected = scene.doc.insert(scene.doc.root, "icon", "a/icon.png", "", 0, 0, 32, 32);
            Image image = new Image();
            image.setBounds(0, 0, 32, 32);
            scene.actors.put(board.selected, image);
            PropertiesPanel panel = new PropertiesPanel(board, s -> fail(s));
            java.util.List<Art> items = new java.util.ArrayList<>();
            items.add(texture("a/icon.png"));
            for (int i = 0; i < 500; i++) items.add(texture("images/" + i + ".png"));
            items.add(texture("b/icon.png"));
            panel.textureSources = () -> items;
            panel.refresh();
            JComboBox<?> box = combo(panel);
            Object model = box.getModel();
            int[] renders = {0};
            box.setRenderer((l, value, i, selected, focused) -> {
                renders[0]++;
                return new javax.swing.JLabel();
            });
            board.selected.data.get("FileData").get("Path").set("b/icon.png");
            panel.refresh();
            assertSame(model, box.getModel());
            assertEquals(items.size() - 1, box.getSelectedIndex());
            assertTrue("切换时不能逐项测量纹理", renders[0] < 20);
            panel.textureSources = () -> { throw new AssertionError("拖动不应查询资源列表"); };
            image.moveBy(30, 40);
            panel.refreshGeometry();
            assertFalse(board.history.dirty());
        });
    }

    @Test
    public void textureFromAcceptsTexturesOnly() {
        Art png = texture("images/a.png");
        Art atlasRegion = region("atlas/ui.atlas", "btn");
        assertSame(png, PropertiesPanel.textureFrom(new Library.ArtTransfer(png)));
        assertSame(atlasRegion, PropertiesPanel.textureFrom(new Library.ArtTransfer(atlasRegion)));
        assertNull(PropertiesPanel.textureFrom(new Library.ArtTransfer(font())));
        assertNull(PropertiesPanel.textureFrom(new StringSelection("images/a.png")));
        assertNull(PropertiesPanel.textureFrom(null));
    }

    @Test
    public void imageNodeShowsTextureRowMatchesCurrentAndAcceptsDrop() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Path base = Paths.get("").toAbsolutePath().normalize();
            Board board = new Board(n -> {}, s -> fail(s), s -> { });
            PreviewScene scene = new PreviewScene(LayoutDocument.blank(), base);
            scene.create();
            LayoutDocument.Node imageNode = scene.doc.insert(scene.doc.root, "hero.png", "images/hero.png", "", 200, 300, 64, 64);
            Image image = new Image();
            image.setBounds(200, 300, 64, 64);
            scene.actors.put(imageNode, image);
            LayoutDocument.Node groupNode = scene.doc.insert(scene.doc.root, null, null, null, 10, 10, 120, 80);
            scene.actors.put(groupNode, new Group());
            board.scene = scene;
            board.selected = imageNode;

            PropertiesPanel panel = new PropertiesPanel(board, s -> { });
            board.committed = panel::refresh;
            Art hero = texture("images/hero.png");
            Art other = texture("images/other.png");
            Art atlasRegion = region("atlas/ui.atlas", "btn");
            panel.textureSources = () -> Arrays.asList(hero, other, atlasRegion);
            AtomicReference<Art> changed = new AtomicReference<>();
            panel.textureChange = changed::set;
            panel.refresh();

            JComboBox<?> combo = combo(panel);
            JPanel line = textureLine(panel);
            assertNotNull("图片节点应显示纹理行", line.getParent());
            assertEquals("纹理行应包含当前纹理与全部候选", 3, combo.getItemCount());
            assertEquals("当前纹理应被选中", 0, combo.getSelectedIndex());
            assertEquals("hero.png", combo.getSelectedItem());
            assertNotNull("纹理下拉应安装 TransferHandler", combo.getTransferHandler());
            assertNotNull("纹理行应安装 TransferHandler", line.getTransferHandler());
            assertTrue("纹理行应可接收拖放", combo.getDropTarget() != null);

            combo.setSelectedIndex(1);
            assertSame("选择下拉项应回调对应资源", other, changed.get());

            AtomicReference<Art> dropped = new AtomicReference<>();
            panel.textureDrop = dropped::set;
            TransferHandler handler = combo.getTransferHandler();
            assertTrue(handler.importData(new TransferHandler.TransferSupport(combo, new Library.ArtTransfer(atlasRegion))));
            assertSame("拖放纹理应回调对应资源", atlasRegion, dropped.get());
            dropped.set(null);
            assertFalse("字体不应被纹理行接受",
                    handler.importData(new TransferHandler.TransferSupport(combo, new Library.ArtTransfer(font()))));
            assertNull(dropped.get());

            // 合图子图作为当前纹理时应匹配并选中对应项
            imageNode.data.get("FileData").get("Path").set("btn.png");
            imageNode.data.get("FileData").get("Plist").set("atlas/ui.atlas");
            panel.refresh();
            assertEquals(3, combo.getItemCount());
            assertEquals("合图当前纹理应匹配到对应子图", 2, combo.getSelectedIndex());
            assertEquals("btn  ·  ui.atlas", combo.getSelectedItem());

            // 当前纹理不在项目列表时给出占位项
            imageNode.data.get("FileData").get("Path").set("images/missing.png");
            imageNode.data.get("FileData").get("Plist").set("");
            panel.refresh();
            assertEquals(4, combo.getItemCount());
            assertEquals(0, combo.getSelectedIndex());
            assertEquals("missing.png", combo.getSelectedItem());

            // 非图片节点隐藏纹理行
            board.selected = groupNode;
            panel.refresh();
            assertNull("非图片节点不应显示纹理行", line.getParent());
            assertFalse("图片节点判定应对非图片返回 false", Artwork.replaceable(scene, groupNode));
        });
    }
}
