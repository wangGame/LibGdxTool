package com.kw.gdx.layout.core;
import com.kw.gdx.layout.canvas.Board;
import com.kw.gdx.layout.canvas.PreviewScene;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.ui.PropertiesPanel;


import com.badlogic.gdx.scenes.scene2d.Actor;
import org.junit.Test;

import javax.swing.*;
import java.lang.reflect.Field;
import java.nio.file.Paths;

import static org.junit.Assert.*;

/** 属性面板「位置」栏显示 / 编辑锚点位置（与布局 JSON 的 Position 一致），而非 scene2d 左下角。 */
public class AnchorPositionTest {
    private static JTextField field(PropertiesPanel panel, String name) throws Exception {
        Field f = PropertiesPanel.class.getDeclaredField(name);
        f.setAccessible(true);
        return (JTextField) f.get(panel);
    }

    @Test
    public void positionDisplaysAndEditsAnchorPoint() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try {
                Board board = new Board(n -> {}, s -> fail(s), s -> {});
                board.scene = new PreviewScene(LayoutDocument.blank(), Paths.get("."));
                board.scene.create();
                board.selected = board.scene.insert(board.scene.doc.root, null, null, null);
                Actor actor = board.scene.actors.get(board.selected);
                PropertiesPanel panel = new PropertiesPanel(board, s -> {});
                board.committed = panel::refresh;

                // 空 Group 尺寸 240×160、anchor 0.5。左下角 (100,200) -> 锚点位置 (220,280)
                actor.setPosition(100f, 200f);
                panel.refresh();
                JTextField x = field(panel, "x"), y = field(panel, "y");
                assertEquals("220", x.getText());
                assertEquals("280", y.getText());

                // 直接编辑锚点位置为 (300,400)：左下角应反算为 (180,320)
                x.setText("300");
                y.setText("400");
                assertTrue("编辑锚点位置应能应用", panel.apply());
                assertEquals(300f, actor.getX() + actor.getOriginX(), 0f);
                assertEquals(400f, actor.getY() + actor.getOriginY(), 0f);
                assertEquals(180f, actor.getX(), 0f);
                assertEquals(320f, actor.getY(), 0f);
                // 写回 JSON 的 Position 即锚点位置
                assertEquals(300f, board.selected.data.get("Position").getFloat("X"), 0f);
                assertEquals(400f, board.selected.data.get("Position").getFloat("Y"), 0f);

                // 改锚点到 (0,0)：锚点位置保持 (300,400) 不动，左下角随之变为 (300,400)
                panel.refresh();
                assertEquals("300", field(panel, "x").getText());
                assertEquals("400", field(panel, "y").getText());
                JTextField ax = field(panel, "ax"), ay = field(panel, "ay");
                ax.setText("0");
                ay.setText("0");
                assertTrue("改锚点应能应用", panel.apply());
                assertEquals(300f, actor.getX() + actor.getOriginX(), 0f);
                assertEquals(400f, actor.getY() + actor.getOriginY(), 0f);
                assertEquals(300f, actor.getX(), 0f);
                assertEquals(400f, actor.getY(), 0f);
            } catch (Exception ex) {
                throw new RuntimeException(ex);
            }
        });
    }

    /** 改宽 / 高时锚点位置（面板显示值、JSON Position）保持不动，左下角随之调整。 */
    @Test
    public void resizingKeepsAnchorPosition() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try {
                Board board = new Board(n -> {}, s -> fail(s), s -> {});
                board.scene = new PreviewScene(LayoutDocument.blank(), Paths.get("."));
                board.scene.create();
                board.selected = board.scene.insert(board.scene.doc.root, null, null, null);
                Actor actor = board.scene.actors.get(board.selected);
                PropertiesPanel panel = new PropertiesPanel(board, s -> {});
                board.committed = panel::refresh;

                // 240×160、anchor 0.5，左下角 (100,200) -> 锚点位置 (220,280)
                actor.setPosition(100f, 200f);
                panel.refresh();
                assertEquals("220", field(panel, "x").getText());
                assertEquals("280", field(panel, "y").getText());

                field(panel, "w").setText("400");
                assertTrue("改宽应能应用", panel.apply());
                assertEquals(220f, actor.getX() + actor.getOriginX(), 0f);
                assertEquals(280f, actor.getY() + actor.getOriginY(), 0f);
                assertEquals(20f, actor.getX(), 0f);
                assertEquals(200f, actor.getY(), 0f);
                assertEquals(220f, board.selected.data.get("Position").getFloat("X"), 0f);
                assertEquals(280f, board.selected.data.get("Position").getFloat("Y"), 0f);

                // 继续改高，锚点位置仍不动
                panel.refresh();
                field(panel, "h").setText("320");
                assertTrue("改高应能应用", panel.apply());
                assertEquals(220f, actor.getX() + actor.getOriginX(), 0f);
                assertEquals(280f, actor.getY() + actor.getOriginY(), 0f);
                assertEquals(20f, actor.getX(), 0f);
                assertEquals(120f, actor.getY(), 0f);

                // 显式编辑位置框仍以输入为准
                panel.refresh();
                field(panel, "x").setText("300");
                field(panel, "y").setText("400");
                assertTrue("编辑位置应能应用", panel.apply());
                assertEquals(300f, actor.getX() + actor.getOriginX(), 0f);
                assertEquals(400f, actor.getY() + actor.getOriginY(), 0f);
            } catch (Exception ex) {
                throw new RuntimeException(ex);
            }
        });
    }

    /** 端点锚点（左下 / 右上）改尺寸时，对应的那条边保持不动。 */
    @Test
    public void resizingKeepsEdgeForEdgeAnchor() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            try {
                Board board = new Board(n -> {}, s -> fail(s), s -> {});
                board.scene = new PreviewScene(LayoutDocument.blank(), Paths.get("."));
                board.scene.create();
                board.selected = board.scene.insert(board.scene.doc.root, null, null, null);
                Actor actor = board.scene.actors.get(board.selected);
                PropertiesPanel panel = new PropertiesPanel(board, s -> {});
                board.committed = panel::refresh;

                actor.setPosition(100f, 200f);
                panel.refresh();
                field(panel, "ax").setText("0");
                field(panel, "ay").setText("1");
                assertTrue("改锚点应能应用", panel.apply());
                // 锚点位置保持 (220,280) 不动；锚点设为 (0,1) 后左下角变为 (220,120)
                assertEquals(220f, actor.getX() + actor.getOriginX(), 0f);
                assertEquals(280f, actor.getY() + actor.getOriginY(), 0f);
                assertEquals(220f, actor.getX(), 0f);
                assertEquals(120f, actor.getY(), 0f);

                panel.refresh();
                field(panel, "w").setText("400");
                field(panel, "h").setText("320");
                assertTrue("改尺寸应能应用", panel.apply());
                // 锚点位置仍 (220,280)：左边缘 x=220 与上边缘 y+h=280 保持不动
                assertEquals(220f, actor.getX() + actor.getOriginX(), 0f);
                assertEquals(280f, actor.getY() + actor.getOriginY(), 0f);
                assertEquals(220f, actor.getX(), 0f);
                assertEquals(-40f, actor.getY(), 0f);
            } catch (Exception ex) {
                throw new RuntimeException(ex);
            }
        });
    }
}
