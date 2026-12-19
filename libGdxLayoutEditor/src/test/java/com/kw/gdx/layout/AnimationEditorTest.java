package com.kw.gdx.layout;

import org.junit.Test;

import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.*;

/** 动画面板：步骤编辑、顺序/同步、分轴设置、方案管理、保存回调与代码生成（headless）。 */
public class AnimationEditorTest {

    private static LayoutAnim.Initial initial(float x, float y) {
        return new LayoutAnim.Initial(x, y, 1, 1, 0, 1);
    }

    @Test
    public void editorAddsStepsEditsFieldsAndProducesCode() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AtomicReference<List<LayoutAnim.Clip>> applied = new AtomicReference<>();
            AnimationEditor editor = new AnimationEditor("btnStart", initial(100, 200), null);
            editor.apply = applied::set;
            assertEquals(1, editor.clips.size());
            assertEquals("动画 1", editor.clips.get(0).name);

            editor.addMove.doClick(0);
            assertEquals(1, editor.model.size());
            assertEquals("100", editor.moveX.getText());
            assertEquals("200", editor.moveY.getText());
            editor.moveX.setText("300");
            editor.moveY.setText("400");
            editor.moveDurX.setText("0.5");
            LayoutAnim.Step move = editor.clips.get(0).steps.get(0);
            assertEquals(300f, move.x, 1e-4f);
            assertEquals(400f, move.y, 1e-4f);
            assertEquals(0.5f, move.durationX, 1e-4f);
            assertEquals(0.5f, move.durationY, 1e-4f);

            editor.addAlpha.doClick(0);
            assertEquals(2, editor.model.size());
            assertEquals("100", editor.alphaPercent.getText());
            editor.alphaPercent.setText("0");
            editor.alphaDur.setText("0.25");
            LayoutAnim.Step alpha = editor.clips.get(0).steps.get(1);
            assertEquals(0f, alpha.x, 1e-4f);
            assertEquals(0.25f, alpha.durationX, 1e-4f);

            editor.parallelCheck.doClick(0);
            assertTrue(alpha.parallel);
            assertTrue(editor.typeTitle.getText().contains("同步"));
            assertTrue("同步时总时长取较长步骤 0.5s： " + editor.total.getText(), editor.total.getText().contains("0.5s"));

            editor.saveNow();
            assertTrue(editor.status.getText().trim().isEmpty());
            assertNotNull("保存应回调外部", applied.get());
            assertEquals(2, applied.get().get(0).steps.size());
            assertTrue(applied.get().get(0).steps.get(1).parallel);

            // 追加一个顺序步骤后应整体包进 sequence，前两步保留 parallel
            editor.addRotate.doClick(0);
            editor.rotateAngle.setText("90");
            editor.rotateDur.setText("0.2");
            String code = editor.code();
            assertNotNull(code);
            assertTrue(code.contains("play_btnStart_1"));
            assertTrue(code.contains("Actions.moveTo(300f, 400f, 0.5f, Interpolation.sineOut)"));
            assertTrue(code.contains("Actions.alpha(0f, 0.25f, Interpolation.sineOut)"));
            assertTrue(code.contains("Actions.parallel("));
            assertTrue(code.contains("Actions.sequence("));
            assertTrue(code.contains("Actions.rotateTo(90f, 0.2f, Interpolation.sineOut)"));

            editor.selectStep(0);
            editor.moveDurX.setText("1");
            assertTrue(editor.code().contains("Actions.moveTo(300f, 400f, 1f, Interpolation.sineOut)"));
        });
    }

    @Test
    public void separateMoveUsesTwoDurationsAndRejectsInvalidInput() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AnimationEditor editor = new AnimationEditor("panel", initial(10, 20), null);
            editor.addMove.doClick(0);
            assertFalse("合并模式下隐藏 Y 时长", editor.moveDurY.isVisible());
            LayoutAnim.Step s = editor.clips.get(0).steps.get(0);

            editor.moveSeparate.doClick(0);
            assertTrue(s.separate);
            assertTrue("分开模式显示 Y 时长", editor.moveDurY.isVisible());
            editor.moveX.setText("210");
            editor.moveY.setText("80");
            editor.moveDurX.setText("0.2");
            editor.moveDurY.setText("0.6");
            assertEquals(210f, s.x, 1e-4f);
            assertEquals(80f, s.y, 1e-4f);
            assertEquals(0.2f, s.durationX, 1e-4f);
            assertEquals(0.6f, s.durationY, 1e-4f);

            String code = editor.code();
            assertNotNull(code);
            assertTrue(code.contains("Actions.moveBy(200f, 0f, 0.2f, Interpolation.sineOut)"));
            assertTrue(code.contains("Actions.moveBy(0f, 60f, 0.6f, Interpolation.sineOut)"));

            // 关闭分开设置：Y 时长同步为 X 时长，隐藏 Y 字段
            editor.moveSeparate.doClick(0);
            assertFalse(s.separate);
            assertFalse(editor.moveDurY.isVisible());
            assertEquals(s.durationX, s.durationY, 1e-4f);

            // 非法数字不污染模型并给出提示
            editor.moveX.setText("abc");
            assertEquals("请输入有效的数字", editor.status.getText());
            assertEquals(210f, s.x, 1e-4f);
            editor.moveX.setText("220");
            assertTrue(editor.status.getText().trim().isEmpty());
            assertEquals(220f, s.x, 1e-4f);

            // 非法时长：保存被拒绝且不触发回调
            AtomicReference<List<LayoutAnim.Clip>> applied = new AtomicReference<>();
            editor.apply = applied::set;
            editor.moveDurX.setText("0");
            editor.saveNow();
            assertNull("非法时长不应保存", applied.get());
            assertTrue(editor.status.getText().contains("时长"));
            editor.moveDurX.setText("0.4");
            editor.saveNow();
            assertNotNull(applied.get());
            assertTrue(editor.status.getText().trim().isEmpty());
        });
    }

    @Test
    public void separateScaleUsesRatiosAndAlphaValidation() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AnimationEditor editor = new AnimationEditor("img", initial(0, 0), null);
            editor.addScale.doClick(0);
            editor.scaleSeparate.doClick(0);
            editor.scaleX.setText("2");
            editor.scaleY.setText("1.5");
            editor.scaleDurX.setText("0.3");
            editor.scaleDurY.setText("0.5");
            LayoutAnim.Step s = editor.clips.get(0).steps.get(0);
            assertEquals(2f, s.x, 1e-4f);
            assertEquals(1.5f, s.y, 1e-4f);
            assertEquals(0.3f, s.durationX, 1e-4f);
            assertEquals(0.5f, s.durationY, 1e-4f);

            String code = editor.code();
            assertNotNull(code);
            assertTrue(code.contains("Actions.scaleBy(1f, 0f, 0.3f, Interpolation.sineOut)"));
            assertTrue(code.contains("Actions.scaleBy(0f, 0.5f, 0.5f, Interpolation.sineOut)"));

            editor.addAlpha.doClick(0);
            editor.alphaPercent.setText("150");
            assertNull("透明度超出 0–100% 不应生成代码", editor.code());
            assertTrue(editor.status.getText().contains("透明度"));
            editor.alphaPercent.setText("40");
            String alphaCode = editor.code();
            assertNotNull(alphaCode);
            assertTrue(alphaCode.contains("Actions.alpha(0.4f, 0.3f, Interpolation.sineOut)"));
            assertTrue(editor.status.getText().trim().isEmpty());
        });
    }

    @Test
    public void managesClipsAndStepOrder() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AnimationEditor editor = new AnimationEditor("btn", initial(0, 0), null);
            assertTrue(editor.addClip());
            assertEquals(2, editor.clips.size());
            assertEquals(2, editor.clipCombo.getItemCount());
            assertEquals("动画 2", editor.clipCombo.getSelectedItem());

            assertTrue(editor.renameClip("点击放大"));
            assertEquals("点击放大", editor.clipCombo.getSelectedItem());
            assertFalse("名称重复应被拒绝", editor.renameClip("动画 1"));
            assertTrue(editor.status.getText().contains("重复"));
            assertTrue(editor.renameClip("点击"));
            assertEquals("点击", editor.clips.get(1).name);

            editor.addMove.doClick(0);
            editor.addRotate.doClick(0);
            editor.parallelCheck.doClick(0);
            assertEquals(2, editor.clips.get(1).steps.size());
            assertTrue(editor.clips.get(1).steps.get(1).parallel);
            assertEquals(1, editor.index);

            // 上移：旋转移到第一位，第一步的同步标记被归一化
            editor.stepUp.doClick(0);
            assertEquals(0, editor.index);
            assertEquals(LayoutAnim.Type.ROTATE, editor.clips.get(1).steps.get(0).type);
            assertFalse(editor.clips.get(1).steps.get(0).parallel);
            assertEquals(LayoutAnim.Type.ROTATE, editor.model.getElementAt(0).type);

            // 列表选中切换属性面板
            editor.list.setSelectedIndex(1);
            assertEquals(1, editor.index);
            assertTrue(editor.typeTitle.getText().contains("平移"));

            editor.stepDown.doClick(0);
            assertEquals(1, editor.index);
            assertFalse(editor.stepDown.isEnabled());

            editor.stepRemove.doClick(0);
            assertEquals(1, editor.clips.get(1).steps.size());
            assertEquals(0, editor.index);

            // 切换方案
            editor.clipCombo.setSelectedIndex(0);
            assertSame(editor.clips.get(0), editor.clip);
            assertEquals(0, editor.model.size());
            assertFalse(editor.stepRemove.isEnabled());

            // 删除全部方案后仍可新建
            assertTrue(editor.removeClip());
            assertEquals(1, editor.clips.size());
            assertTrue(editor.removeClip());
            assertEquals(0, editor.clips.size());
            assertNull(editor.clip);
            assertEquals(0, editor.clipCombo.getItemCount());
            assertFalse(editor.addMove.isEnabled());
            assertTrue(editor.addClip());
            assertEquals(1, editor.clips.size());
            assertEquals("动画 1", editor.clip.name);
            assertTrue(editor.addMove.isEnabled());
        });
    }

    @Test
    public void editorPanelRendersWithSteps() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AnimationEditor editor = new AnimationEditor("hero", initial(100, 200), null);
            editor.addMove.doClick(0);
            editor.moveSeparate.doClick(0);
            editor.addScale.doClick(0);
            editor.addRotate.doClick(0);
            editor.addAlpha.doClick(0);
            editor.parallelCheck.doClick(0);
            editor.selectStep(0);
            editor.setSize(editor.getPreferredSize());
            layoutAll(editor);
            BufferedImage img = new BufferedImage(editor.getWidth(), editor.getHeight(), BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = img.createGraphics();
            editor.paint(g);
            g.dispose();
            int visible = 0;
            for (int y = 0; y < img.getHeight(); y += 5)
                for (int x = 0; x < img.getWidth(); x += 5) {
                    int p = img.getRGB(x, y);
                    if ((p >>> 24) == 0xFF && p != 0xFF191F2A) visible++;
                }
            assertTrue("动画面板应绘制出可见控件", visible > 100);
        });
    }

    private static void layoutAll(Component c) {
        if (c instanceof Container) {
            Container p = (Container) c;
            p.doLayout();
            for (Component child : p.getComponents()) layoutAll(child);
        }
    }
}
