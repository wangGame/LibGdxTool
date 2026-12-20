package com.kw.gdx.layout.canvas;
import com.kw.gdx.layout.LayoutStudio;
import com.kw.gdx.layout.canvas.Board;
import com.kw.gdx.layout.canvas.PreviewScene;
import com.kw.gdx.layout.canvas.SceneTree;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.LayoutDocument.Node;
import com.kw.gdx.layout.ui.PropertiesPanel;



import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.utils.JsonValue;

import org.junit.Test;

import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.awt.event.MouseEvent;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

import javax.swing.JTextField;
import javax.swing.JTree;
import javax.swing.SwingUtilities;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeModel;
import javax.swing.tree.TreePath;

public class LayoutTreeLockTest {
    private static PreviewScene sceneWith(LayoutDocument doc, Node... children) {
        PreviewScene scene = new PreviewScene(doc, Paths.get("."));
        Group root = new Group();
        root.setSize(doc.width, doc.height);
        scene.root = root;
        scene.actors.put(doc.root, root);
        scene.nodes.put(root, doc.root);
        for (Node node : children) {
            Group actor = new Group();
            actor.setBounds(0, 0, node.data.get("Size").getFloat("X"), node.data.get("Size").getFloat("Y"));
            root.addActor(actor);
            scene.actors.put(node, actor);
            scene.nodes.put(actor, node);
        }
        return scene;
    }

    @Test
    public void lockedCanvasNodePassesClicksThroughToUnderlyingNodesAndItsChildren() {
        LayoutDocument doc = LayoutDocument.blank();
        Node below = doc.insert(doc.root, "below", null, "", 0, 0, 1080, 1920);
        Node cover = doc.insert(doc.root, "cover", null, "", 0, 0, 1080, 1920);
        Node child = doc.insert(cover, "child", null, "", 10, 10, 100, 100);
        PreviewScene scene = sceneWith(doc, below, cover);
        // 把 child 也挂到 cover 对应的 Group 下
        Group coverActor = (Group) scene.actors.get(cover);
        Group childActor = new Group();
        childActor.setBounds(10, 10, 100, 100);
        coverActor.addActor(childActor);
        scene.actors.put(child, childActor);
        scene.nodes.put(childActor, child);

        Board board = new Board(n -> { }, s -> { }, s -> { });
        board.scene = scene;
        Vector2 center = new Vector2(540, 960);
        assertEquals("默认最上层节点被点中", cover, board.pick(scene.root, center));
        Vector2 onChild = new Vector2(50, 50);
        assertEquals("顶层组内部优先命中子节点", child, board.pick(scene.root, onChild));

        board.locked = node -> node == cover;
        assertEquals("锁定的覆盖节点可穿透到下层节点", below, board.pick(scene.root, center));
        assertEquals("锁定分组本身不可点，但其子节点仍可选中", child, board.pick(scene.root, onChild));
    }

    @Test
    public void treeSelectionRejectsLockedRows() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            LayoutDocument doc = LayoutDocument.blank();
            Node locked = doc.insert(doc.root, "locked", null, "", 0, 0, 10, 10);
            Node other = doc.insert(doc.root, "other", null, "", 0, 0, 10, 10);
            SceneTree tree = new SceneTree(false);
            DefaultMutableTreeNode root = new DefaultMutableTreeNode(doc.root);
            DefaultMutableTreeNode a = new DefaultMutableTreeNode(locked);
            DefaultMutableTreeNode b = new DefaultMutableTreeNode(other);
            root.add(a);
            root.add(b);
            tree.setModel(new DefaultTreeModel(root));
            tree.setSize(240, 200);
            tree.setSelectable(path -> ((DefaultMutableTreeNode) path.getLastPathComponent()).getUserObject() != locked);
            TreePath lockedPath = new TreePath(a.getPath());
            TreePath otherPath = new TreePath(b.getPath());
            tree.setSelectionPath(lockedPath);
            assertFalse("锁定节点不应被选中", tree.isPathSelected(lockedPath));
            tree.setSelectionPath(otherPath);
            assertTrue(tree.isPathSelected(otherPath));
            tree.addSelectionPath(lockedPath);
            assertFalse("多选也不能加入锁定节点", tree.isPathSelected(lockedPath));
            assertTrue(tree.isPathSelected(otherPath));
            tree.setSelectionPath(lockedPath);
            assertTrue("点击锁定行不应清掉原来的选中", tree.isPathSelected(otherPath));
            assertFalse(tree.isPathSelected(lockedPath));
        });
    }

    @Test
    public void clickingLockBadgeTogglesWithoutSelectingRow() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            LayoutDocument doc = LayoutDocument.blank();
            Node node = doc.insert(doc.root, "cover", null, "", 0, 0, 100, 100);
            SceneTree tree = new SceneTree(false);
            DefaultMutableTreeNode root = new DefaultMutableTreeNode(doc.root);
            DefaultMutableTreeNode item = new DefaultMutableTreeNode(node);
            root.add(item);
            tree.setModel(new DefaultTreeModel(root));
            tree.setSize(240, 160);
            tree.doLayout();
            TreePath path = new TreePath(item.getPath());
            Rectangle bounds = tree.getPathBounds(path);
            assertNotNull("节点行应已布局", bounds);
            Node[] toggled = new Node[1];
            tree.setSelectable(p -> ((DefaultMutableTreeNode) p.getLastPathComponent()).getUserObject() != node || toggled[0] != node);
            tree.lockSupport(p -> ((DefaultMutableTreeNode) p.getLastPathComponent()).getUserObject() != doc.root, p -> {
                toggled[0] = (Node) ((DefaultMutableTreeNode) p.getLastPathComponent()).getUserObject();
                // 模拟 LayoutStudio.toggleLock 锁定后的过滤
                tree.repaint();
            });
            int lockX = tree.getWidth() - SceneTree.LOCK_WIDTH / 2;
            int rowY = bounds.y + bounds.height / 2;
            tree.dispatchEvent(new MouseEvent(tree, MouseEvent.MOUSE_PRESSED, System.currentTimeMillis(), 0,
                    tree.getWidth() - 4, rowY, 1, false, MouseEvent.BUTTON1));
            assertEquals("点击行尾锁图标只触发锁定回调", node, toggled[0]);
            assertFalse("点击锁图标不应选中该行", tree.isPathSelected(path));

            toggled[0] = node;
            tree.dispatchEvent(new MouseEvent(tree, MouseEvent.MOUSE_PRESSED, System.currentTimeMillis(), 0,
                    lockX, rowY, 1, false, MouseEvent.BUTTON1));
            assertEquals(node, toggled[0]);
            assertFalse("锁定的行无法被选中", tree.isPathSelected(path));
            // 点击行主体（非锁区）时锁定行同样不被选中
            tree.dispatchEvent(new MouseEvent(tree, MouseEvent.MOUSE_PRESSED, System.currentTimeMillis(), 0,
                    20, rowY, 1, false, MouseEvent.BUTTON1));
            assertFalse(tree.isPathSelected(path));
        });
    }

    @Test
    public void lockGlyphIsPaintedAtRightEdgeOfRow() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            LayoutDocument doc = LayoutDocument.blank();
            Node node = doc.insert(doc.root, "node", null, "", 0, 0, 100, 100);
            SceneTree tree = new SceneTree(false);
            DefaultMutableTreeNode root = new DefaultMutableTreeNode(doc.root);
            DefaultMutableTreeNode item = new DefaultMutableTreeNode(node);
            root.add(item);
            tree.setModel(new DefaultTreeModel(root));
            tree.setSize(260, 80);
            tree.setRowHeight(28);
            tree.setCellRenderer((t, item1, selected, expanded, leaf, row, focus) -> {
                javax.swing.JLabel blank = new javax.swing.JLabel();
                blank.setOpaque(false);
                return blank;
            });
            tree.lockSupport(p -> ((DefaultMutableTreeNode) p.getLastPathComponent()).getUserObject() != doc.root, p -> {
            });
            tree.setLocked(p -> ((DefaultMutableTreeNode) p.getLastPathComponent()).getUserObject() == node);
            BufferedImage image = new BufferedImage(260, 80, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = image.createGraphics();
            tree.paint(g);
            g.dispose();
            int leftGold = 0, rightGold = 0;
            for (int y = 0; y < 80; y++) {
                for (int x = 0; x < 260; x++) {
                    Color c = new Color(image.getRGB(x, y));
                    // 锁图标金色描边的近似判定，避开抗锯齿混色像素
                    if (c.getRed() > 150 && c.getGreen() > 110 && c.getBlue() < 150 && c.getRed() > c.getBlue() + 40) {
                        if (x >= 260 - SceneTree.LOCK_WIDTH) rightGold++;
                        else leftGold++;
                    }
                }
            }
            assertTrue("锁图标应绘制在行最右端", rightGold > 0);
            assertEquals("锁图标不应再跟随名称出现在行中间", 0, leftGold);
        });
    }

    @Test
    public void rootCanvasSizeIsEditableWritesOnlySizeAndSupportsUndo() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            LayoutDocument doc = LayoutDocument.blank();
            PreviewScene scene = new PreviewScene(doc, Paths.get("."));
            scene.create();
            // 模拟加载的根节点：锚点为中心
            scene.root.setOrigin(540, 960);
            doc.root.data.addChild("AnchorPoint", new JsonValue(JsonValue.ValueType.object));
            JsonValue anchor = doc.root.data.get("AnchorPoint");
            anchor.addChild("ScaleX", new JsonValue(.5));
            anchor.addChild("ScaleY", new JsonValue(.5));
            Board board = new Board(n -> { }, s -> { }, s -> { });
            board.scene = scene;
            board.selected = doc.root;
            PropertiesPanel panel = new PropertiesPanel(board, s -> { });
            board.committed = () -> {
                doc.syncSize();
                panel.refresh();
            };
            panel.refresh();
            List<JTextField> fields = fields(panel);
            JTextField name = fields.get(0), x = fields.get(1), width = fields.get(3), height = fields.get(4);
            assertFalse("根节点名称仍不可改", name.isEditable());
            assertFalse("根节点位置仍不可改", x.isEditable());
            assertTrue("画布宽度可编辑", width.isEditable());
            assertTrue("画布高度可编辑", height.isEditable());
            assertEquals("1080", width.getText());
            assertEquals("1920", height.getText());

            width.setText("720");
            height.setText("1280");
            width.postActionEvent();
            assertEquals(720f, doc.width, 0);
            assertEquals(1280f, doc.height, 0);
            assertEquals(720f, scene.root.getWidth(), 0);
            assertEquals(1280f, scene.root.getHeight(), 0);
            assertEquals(720f, doc.root.data.get("Size").getFloat("X"), 0);
            assertEquals(1280f, doc.root.data.get("Size").getFloat("Y"), 0);
            assertNull("改画布尺寸不应给根节点写入 Position", doc.root.data.get("Position"));
            assertEquals(720 + " × " + 1280, LayoutStudio.selectionInfo(doc.root, doc.root, 1, doc.width, doc.height, null)
                    .replace("根节点   ", ""));

            assertNotNull(board.history.step(false));
            doc.syncSize();
            panel.refresh();
            assertEquals(1080f, doc.width, 0);
            assertEquals(1920f, doc.height, 0);
            assertEquals(1080f, scene.root.getWidth(), 0);
            assertEquals("1080", fields.get(3).getText());

            width.setText("0");
            width.postActionEvent();
            assertEquals("非法画布尺寸应被拒绝", 1080f, doc.width, 0);
            panel.refresh();
            assertEquals("1080", fields.get(3).getText());
        });
    }

    private static List<JTextField> fields(Container parent) {
        List<JTextField> result = new ArrayList<>();
        for (Component c : parent.getComponents()) {
            if (c instanceof JTextField) result.add((JTextField) c);
            else if (c instanceof Container) result.addAll(fields((Container) c));
        }
        return result;
    }
}
