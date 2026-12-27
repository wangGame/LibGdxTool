package com.kw.gdx.layout.ui;
import com.kw.gdx.layout.canvas.Board;
import com.kw.gdx.layout.canvas.PreviewScene;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.ui.PropertiesPanel;


import com.badlogic.gdx.scenes.scene2d.Actor;
import org.junit.Test;
import javax.swing.*;
import java.awt.Component;
import java.awt.Container;
import java.awt.event.MouseWheelEvent;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

public class PropertyWheelTest {
    @Test public void expressionsCheckPrecedenceAndInvalidNumbers() {
        assertEquals(520, NumberExpression.evaluate("(1080 - 40) / 2"), 0);
        assertEquals(-7, NumberExpression.evaluate(" -1 + 2 * -(2+1) "), 0);
        assertEquals(1.25f, NumberExpression.evaluate("1e-1 * 10 + .25"), 0);
        for (String bad : new String[]{"", "2 3", "1/0", "5/(1-1)", "2+", "(1", "2)", "NaN", "1e100", "2px", "1;2"}) {
            try {
                NumberExpression.evaluate(bad);
                fail(bad);
            } catch (NumberFormatException expected) { }
        }
    }

    @Test public void gestureUndoBoundariesAndLabelDrag() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Board b = new Board(n -> {}, s -> fail(s), s -> {});
            b.scene = new PreviewScene(LayoutDocument.blank(), Paths.get("."));
            b.scene.create();
            b.selected = b.scene.insert(b.scene.doc.root, null, null, null);
            PropertiesPanel panel = new PropertiesPanel(b, s -> fail(s));
            b.committed = panel::refresh;
            panel.refresh();
            JTextField x = controls(panel, JTextField.class).get(1);
            x.setText("(600 - 10) / 2");
            x.postActionEvent();
            assertEquals("295", x.getText());
            roll(x, -1);
            roll(x, -1);
            assertEquals("297", x.getText());
            b.history.markSaved();
            roll(x, -1);
            roll(x, -1);
            assertEquals("299", x.getText());
            b.history.step(false);
            panel.refresh();
            assertEquals("297", x.getText());
            assertFalse(b.history.dirty());
            b.history.step(false);
            panel.refresh();
            assertEquals("295", x.getText());
            b.history.step(true);
            panel.refresh();
            assertEquals("297", x.getText());
            JLabel position = controls(panel, JLabel.class).stream()
                    .filter(l -> "位置".equals(l.getText())).findFirst().get();
            send(position, java.awt.event.MouseEvent.MOUSE_PRESSED, 100);
            send(position, java.awt.event.MouseEvent.MOUSE_DRAGGED, 108);
            send(position, java.awt.event.MouseEvent.MOUSE_DRAGGED, 120);
            assertEquals("302", x.getText());
            send(position, java.awt.event.MouseEvent.MOUSE_RELEASED, 120);
            b.history.step(false);
            panel.refresh();
            assertEquals("297", x.getText());
            b.history.step(true);
            panel.refresh();
            assertEquals("302", x.getText());
        });
    }

    private static void send(JLabel label, int id, int screenX) {
        label.dispatchEvent(new java.awt.event.MouseEvent(label, id, System.currentTimeMillis(),
                java.awt.event.MouseEvent.BUTTON1_DOWN_MASK, 1, 1, screenX, 1, 1, false,
                id == java.awt.event.MouseEvent.MOUSE_DRAGGED ? 0 : 1));
    }

    private static <T> List<T> controls(Container parent,Class<T> type) {
        List<T> result=new ArrayList<>();
        for(Component c:parent.getComponents()) {
            if(type.isInstance(c)) result.add(type.cast(c));
            else if(c instanceof Container) result.addAll(controls((Container)c,type));
        }
        return result;
    }

    @Test public void switchingFromRootToActorKeepsAllFieldsOutOfIme() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Board board=new Board(n -> {},s -> fail(s),s -> {});
            board.scene=new PreviewScene(LayoutDocument.blank(),Paths.get("."));
            board.scene.create();
            PropertiesPanel panel=new PropertiesPanel(board,s -> {});
            List<Object> imeClients=new ArrayList<>();
            JPanel host=new JPanel() {
                public final java.awt.im.InputContext context=new java.awt.im.InputContext() {
                    @Override public void dispatchEvent(java.awt.AWTEvent e) { imeClients.add(e.getSource()); }
                };
                @Override public java.awt.im.InputContext getInputContext() { return context; }
            };
            host.add(panel);
            board.selected=board.scene.doc.root;
            panel.refresh();
            board.selected=board.scene.insert(board.selected,null,null,null);
            panel.refresh();
            List<JTextField> fields=controls(panel,JTextField.class);
            for(JTextField field:fields) {
                field.dispatchEvent(new java.awt.event.MouseEvent(field,java.awt.event.MouseEvent.MOUSE_MOVED,
                    System.currentTimeMillis(),0,1,1,0,false));
            }
            // 所有字段（含 name/text）都必须禁用输入法，避免焦点切换触发 native IME 挂起
            for(JTextField field:fields) assertFalse(imeClients.contains(field));
        });
    }

    private static void roll(JTextField field,double turns) {
        field.dispatchEvent(new MouseWheelEvent(field,MouseWheelEvent.MOUSE_WHEEL,System.currentTimeMillis(),
            0,2,2,2,2,0,false,MouseWheelEvent.WHEEL_UNIT_SCROLL,3,(int)turns,turns));
    }

    @Test public void altWheelTemporarilyUsesOneTenthStep() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Board board = new Board(n -> {}, s -> fail(s), s -> {});
            board.scene = new PreviewScene(LayoutDocument.blank(), Paths.get("."));
            board.scene.create();
            board.selected = board.scene.insert(board.scene.doc.root, null, null, null);
            PropertiesPanel panel = new PropertiesPanel(board, s -> fail(s));
            board.committed = panel::refresh;
            panel.refresh();
            JTextField x = controls(panel, JTextField.class).get(1);
            float start = Float.parseFloat(x.getText());
            x.dispatchEvent(new MouseWheelEvent(x, MouseWheelEvent.MOUSE_WHEEL, System.currentTimeMillis(),
                    MouseWheelEvent.ALT_DOWN_MASK, 2,2,2,2,0,false, MouseWheelEvent.WHEEL_UNIT_SCROLL,3,-1,-1));
            assertEquals(start + .1f, Float.parseFloat(x.getText()), .001f);
            roll(x, -1);
            assertEquals(start + 1.1f, Float.parseFloat(x.getText()), .001f);
        });
    }

    @Test public void wheelEditsLivePoseAndSupportsUndo() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Board board=new Board(n -> {},s -> fail(s),s -> {});
            board.scene=new PreviewScene(LayoutDocument.blank(),Paths.get("."));
            board.scene.create();
            board.selected=board.scene.insert(board.scene.doc.root,null,null,null);
            Actor actor=board.scene.actors.get(board.selected);
            PropertiesPanel panel=new PropertiesPanel(board,s -> {});
            board.committed=panel::refresh;
            panel.refresh();
            List<JTextField> inputs=controls(panel,JTextField.class);
            JTextField x=inputs.get(1),width=inputs.get(3),scale=inputs.get(5),angle=inputs.get(9);
            JTextField scaleY=inputs.get(6);
            roll(scaleY,-1);
            assertEquals(2,actor.getScaleX(),0);
            assertEquals(2,actor.getScaleY(),0);
            for(JCheckBox box:controls(panel,JCheckBox.class)) if("联动".equals(box.getText())) box.doClick(0);
            scaleY.setText("3");
            scaleY.postActionEvent();
            assertEquals(2,actor.getScaleX(),0);
            assertEquals(3,actor.getScaleY(),0);
            board.history.step(false);
            board.history.step(false);
            panel.refresh();
            actor.setX(201.75363f);
            actor.setScaleY(1.23456f);
            panel.refresh();
            // 位置栏显示锚点位置（左下角 + 锚点比例 × 尺寸），不再是左下角
            assertEquals("321.75",x.getText());
            assertEquals("1.23",scaleY.getText());
            angle.setText("12");
            angle.postActionEvent();
            assertEquals(1.23456f,actor.getScaleY(),0);
            assertEquals(201.75363f,actor.getX(),0);
            board.history.step(false);
            actor.setX(201.75f);
            panel.refresh();
            float original=actor.getX();
            roll(x,-1);
            assertEquals(original+1,actor.getX(),0);
            board.history.step(false);
            panel.refresh();
            assertEquals(original,actor.getX(),0);
            for(JButton b:controls(panel,JButton.class)) if("0.5".equals(b.getText())) b.doClick(0);
            roll(width,3);
            assertEquals(238.5f,actor.getWidth(),0);
            roll(scale,2);
            assertEquals(1,actor.getScaleX(),0);
            assertEquals("1",scale.getText());
            for(JButton b:controls(panel,JButton.class)) if("0.1".equals(b.getText())) b.doClick(0);
            roll(angle,-0.5);
            assertEquals(0,actor.getRotation(),0);
            roll(angle,-0.5);
            assertEquals(0.1f,actor.getRotation(),0);
            for(int i=0;i<9;i++) roll(angle,-1);
            assertEquals("1",angle.getText());
            assertEquals(359,board.selected.data.getFloat("Rotation"),0);
            roll(width,3000);
            assertEquals(0,actor.getWidth(),0);
            board.selected=board.scene.doc.root;
            panel.refresh();
            roll(width,1);
            assertEquals(1080,board.scene.root.getWidth(),0);
        });
    }
}
