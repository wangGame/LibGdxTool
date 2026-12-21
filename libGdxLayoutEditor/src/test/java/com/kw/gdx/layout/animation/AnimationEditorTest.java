package com.kw.gdx.layout.animation;
import com.badlogic.gdx.utils.JsonValue;
import com.kw.gdx.layout.core.LayoutAnim.Type;
import com.kw.gdx.layout.core.LayoutAnim.Step;
import com.kw.gdx.layout.core.LayoutAnim.AnimNode;
import com.kw.gdx.layout.core.LayoutAnim.Clip;
import com.kw.gdx.layout.core.LayoutAnim.Initial;
import com.kw.gdx.layout.core.LayoutAnim.AnimNode.Kind;

import com.kw.gdx.layout.animation.AnimationEditor;
import com.kw.gdx.layout.core.LayoutAnim;



import org.junit.Test;

import javax.swing.SwingUtilities;
import javax.swing.tree.DefaultMutableTreeNode;
import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.*;

/** 动画面板：树形分组（线性/并行）、步骤编辑、延迟、插入规则、方案管理、保存回调与代码生成（headless）。 */
public class AnimationEditorTest {

    private static LayoutAnim.Initial initial(float x, float y) {
        return new LayoutAnim.Initial(x, y, 1, 1, 0, 1);
    }

    @Test
    public void movingAcrossGroupsAndSwitchingRootSurviveSaveAndReload() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AnimationEditor editor = new AnimationEditor("panel", initial(0, 0), null);
            Clip clip = editor.clips.get(0);

            editor.addParallel.doClick(0);
            AnimNode parallel = editor.node;
            editor.addMove.doClick(0);
            AnimNode move = editor.node;
            editor.addAlpha.doClick(0);
            AnimNode alpha = editor.node;
            editor.selectNode(null);
            editor.addSequence.doClick(0);
            AnimNode sequence = editor.node;
            editor.addScale.doClick(0);
            AnimNode scale = editor.node;

            assertEquals(javax.swing.DropMode.ON_OR_INSERT, editor.tree.getDropMode());
            assertFalse(editor.moveNodeTo(sequence, scale, 0));
            assertTrue(editor.moveNodeTo(move, sequence, 0));
            assertSame(move, sequence.children.get(0));
            assertSame(scale, sequence.children.get(1));
            assertSame(alpha, parallel.children.get(0));
            assertSame(move, editor.node);

            assertTrue(editor.moveNodeTo(alpha, clip.root, clip.root.children.size()));
            assertEquals(2, clip.root.children.size());
            assertSame(sequence, clip.root.children.get(0));
            assertSame(alpha, clip.root.children.get(1));
            assertEquals(.9f, LayoutAnim.duration(clip), .0001f);

            editor.rootMode.setSelectedIndex(1);
            assertEquals(Kind.PARALLEL, clip.root.kind);
            assertEquals(.6f, LayoutAnim.duration(clip), .0001f);
            assertTrue(editor.code().indexOf("Actions.parallel(") < editor.code().indexOf("Actions.sequence("));
            JsonValue data = new JsonValue(JsonValue.ValueType.object);
            data.addChild(LayoutAnim.KEY, LayoutAnim.write(editor.clips));
            List<Clip> reloaded = LayoutAnim.read(data);
            assertEquals(Kind.PARALLEL, reloaded.get(0).root.kind);
            assertEquals(Kind.SEQUENCE, reloaded.get(0).root.children.get(0).kind);

            AnimationEditor reopened = new AnimationEditor("panel", initial(0, 0), reloaded);
            assertEquals(1, reopened.rootMode.getSelectedIndex());
            reopened.rootMode.setSelectedIndex(0);
            assertEquals(Kind.SEQUENCE, reopened.clips.get(0).root.kind);
            assertEquals(.9f, LayoutAnim.duration(reopened.clips.get(0)), .0001f);
        });
    }

    @Test
    public void editorAddsStepsEditsFieldsAndBuildsParallelGroup() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AtomicReference<List<Clip>> applied = new AtomicReference<>();
            AnimationEditor editor = new AnimationEditor("btnStart", initial(100, 200), null);
            editor.apply = applied::set;
            assertEquals(1, editor.clips.size());
            assertEquals("动画 1", editor.clips.get(0).name);
            assertNull(editor.node);
            assertTrue(editor.typeTitle.getText().contains("根时间线"));
            assertEquals("暂无步骤", editor.total.getText());
            assertEquals(1, editor.tree.getRowCount());

            editor.addMove.doClick(0);
            Clip clip = editor.clips.get(0);
            assertEquals(1, clip.root.children.size());
            AnimNode moveNode = clip.root.children.get(0);
            assertEquals(Type.MOVE, moveNode.step.type);
            assertEquals("100", editor.moveX.getText());
            assertEquals("200", editor.moveY.getText());
            editor.moveX.setText("300");
            editor.moveY.setText("400");
            editor.moveDurX.setText("0.5");
            Step move = moveNode.step;
            assertEquals(300f, move.x, 1e-4f);
            assertEquals(400f, move.y, 1e-4f);
            assertEquals(0.5f, move.durationX, 1e-4f);
            assertEquals(0.5f, move.durationY, 1e-4f);
            assertTrue(editor.typeTitle.getText().contains("平移"));
            assertSame("树选中项应跟随当前节点",
                    moveNode, ((DefaultMutableTreeNode) editor.tree.getSelectionPath().getLastPathComponent()).getUserObject());

            editor.addAlpha.doClick(0);
            assertEquals(2, clip.root.children.size());
            AnimNode alphaNode = clip.root.children.get(1);
            assertEquals(Type.ALPHA, alphaNode.step.type);
            assertEquals("100", editor.alphaPercent.getText());
            editor.alphaPercent.setText("0");
            editor.alphaDur.setText("0.25");
            Step alpha = alphaNode.step;
            assertEquals(0f, alpha.x, 1e-4f);
            assertEquals(0.25f, alpha.durationX, 1e-4f);

            // 选中透明度步骤后新建并行分组：插到它后面并自动选中该分组
            editor.addParallel.doClick(0);
            assertEquals(3, clip.root.children.size());
            AnimNode par = clip.root.children.get(2);
            assertSame("新建分组后应自动选中", par, editor.node);
            assertEquals(AnimNode.Kind.PARALLEL, par.kind);
            assertTrue(editor.typeTitle.getText().contains("并行执行"));
            assertTrue("并行分组位于根末尾，仍可上移", editor.nodeUp.isEnabled());
            assertFalse("并行分组位于根末尾，不能下移", editor.nodeDown.isEnabled());
            assertTrue(editor.nodeRemove.isEnabled());

            // 随后添加的旋转 / 缩放都进入并行分组（子类）
            editor.addRotate.doClick(0);
            editor.addScale.doClick(0);
            assertEquals("并行分组应接收随后添加的步骤", 2, par.children.size());
            assertEquals(Type.ROTATE, par.children.get(0).step.type);
            assertEquals(Type.SCALE, par.children.get(1).step.type);
            assertSame(par.children.get(1), editor.node);
            assertTrue(editor.nodeUp.isEnabled());
            assertTrue(editor.nodeOut.isEnabled());

            // 选择旋转步骤编辑属性
            AnimNode rotateNode = par.children.get(0);
            editor.selectNode(rotateNode);
            assertTrue(editor.typeTitle.getText().contains("旋转"));
            editor.rotateAngle.setText("90");
            editor.rotateDur.setText("0.2");
            Step rotate = rotateNode.step;
            assertEquals(90f, rotate.x, 1e-4f);
            assertEquals(0.2f, rotate.durationX, 1e-4f);

            // 选择缩放步骤编辑属性
            AnimNode scaleNode = par.children.get(1);
            editor.selectNode(scaleNode);
            editor.scaleX.setText("1.5");
            editor.scaleY.setText("2");
            editor.scaleDurX.setText("0.25");
            Step scale = scaleNode.step;
            assertEquals(1.5f, scale.x, 1e-4f);
            assertEquals(2f, scale.y, 1e-4f);
            assertEquals(0.25f, scale.durationX, 1e-4f);

            // 总时长：0.5 + 0.25 + max(0.2, 0.25) = 1.0
            assertEquals("总时长 1s · 4 步", editor.total.getText());

            editor.saveNow();
            assertTrue("保存应通过校验: " + editor.status.getText(), editor.status.getText().trim().isEmpty());
            assertNotNull("保存应回调外部", applied.get());
            Clip saved = applied.get().get(0);
            assertEquals(3, saved.root.children.size());
            assertEquals(AnimNode.Kind.PARALLEL, saved.root.children.get(2).kind);
            assertEquals(2, saved.root.children.get(2).children.size());

            String code = editor.code();
            assertNotNull(code);
            assertTrue(code.contains("play_btnStart_1"));
            assertTrue(code.contains("Actions.sequence("));
            assertTrue(code.contains("Actions.parallel("));
            assertTrue(code.contains("Actions.moveTo(300f, 400f, 0.5f, Interpolation.sineOut)"));
            assertTrue(code.contains("Actions.alpha(0f, 0.25f, Interpolation.sineOut)"));
            assertTrue(code.contains("Actions.rotateTo(90f, 0.2f, Interpolation.sineOut)"));
            assertTrue(code.contains("Actions.scaleTo(1.5f, 2f, 0.25f, Interpolation.sineOut)"));
            assertTrue(code.contains("总时长 1s"));

            // 修改选中步骤字段后代码随之更新
            editor.selectNode(moveNode);
            editor.moveDurX.setText("1");
            assertTrue(editor.code().contains("Actions.moveTo(300f, 400f, 1f, Interpolation.sineOut)"));
            assertEquals("总时长 1.5s · 4 步", editor.total.getText());
        });
    }

    @Test
    public void addsLinearAndParallelGroupsWithContextInsertionAndDelay() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AnimationEditor editor = new AnimationEditor("panel", initial(0, 0), null);
            Clip clip = editor.clips.get(0);

            // 点击「+ 线性」生成线性分组并自动选中
            editor.addSequence.doClick(0);
            assertEquals(1, clip.root.children.size());
            AnimNode seq = clip.root.children.get(0);
            assertEquals(AnimNode.Kind.SEQUENCE, seq.kind);
            assertEquals(0, seq.children.size());
            assertSame(seq, editor.node);
            assertTrue(editor.typeTitle.getText().contains("线性执行"));
            assertFalse(editor.nodeUp.isEnabled());
            assertTrue(editor.nodeRemove.isEnabled());
            assertFalse(editor.nodeOut.isEnabled());

            // 选中线性分组后添加平移：进入该分组，排在同一条线上
            editor.addMove.doClick(0);
            assertEquals(1, seq.children.size());
            assertEquals(Type.MOVE, seq.children.get(0).step.type);
            assertSame(seq.children.get(0), editor.node);
            assertTrue(editor.nodeOut.isEnabled());

            // 选中步骤后添加延迟：插到该步骤后面，仍在同一线性分组
            editor.addDelay.doClick(0);
            assertEquals(2, seq.children.size());
            AnimNode delayNode = seq.children.get(1);
            assertEquals(Type.DELAY, delayNode.step.type);
            assertEquals("0.5", editor.delayDur.getText());
            editor.delayDur.setText("0.25");
            assertEquals(0.25f, delayNode.step.durationX, 1e-4f);
            assertTrue(editor.typeTitle.getText().contains("延迟"));
            assertTrue(editor.hintArea.getText().contains("延迟"));
            assertFalse("延迟步骤不启用缓动选择", editor.interpCombo.isEnabled());
            assertEquals("总时长 0.55s · 2 步", editor.total.getText());

            // 选中延迟步骤后新建并行分组：插到它后面；随后缩放 / 透明度进入并行分组
            editor.addParallel.doClick(0);
            assertEquals(3, seq.children.size());
            AnimNode par = seq.children.get(2);
            assertEquals(AnimNode.Kind.PARALLEL, par.kind);
            assertSame(par, editor.node);
            editor.addScale.doClick(0);
            editor.addAlpha.doClick(0);
            assertEquals(2, par.children.size());
            assertEquals(Type.SCALE, par.children.get(0).step.type);
            assertEquals(Type.ALPHA, par.children.get(1).step.type);
            assertTrue(editor.typeTitle.getText().contains("透明度"));

            // 在并行分组内再建线性子分组：延迟后执行旋转（只延后本分支）
            editor.selectNode(par);
            assertTrue(editor.typeTitle.getText().contains("并行执行"));
            assertTrue(editor.hintArea.getText().contains("延迟"));
            editor.addSequence.doClick(0);
            assertEquals(3, par.children.size());
            AnimNode branch = par.children.get(2);
            assertEquals(AnimNode.Kind.SEQUENCE, branch.kind);
            assertSame(branch, editor.node);
            editor.addDelay.doClick(0);
            editor.addRotate.doClick(0);
            assertEquals(2, branch.children.size());
            assertEquals(Type.DELAY, branch.children.get(0).step.type);
            assertEquals(Type.ROTATE, branch.children.get(1).step.type);
            // 分支内：延迟 0.5 + 旋转 0.3 = 0.8；并行组取最大值 0.8
            assertEquals(0.8f, LayoutAnim.duration(branch), 1e-4f);
            assertEquals(0.8f, LayoutAnim.duration(par), 1e-4f);
            // 整体：平移 0.3 + 延迟 0.25 + 并行 0.8 = 1.35
            assertEquals(1.35f, LayoutAnim.duration(clip), 1e-4f);
            assertEquals("总时长 1.35s · 6 步", editor.total.getText());

            // 保存并生成代码：延迟与旋转包在线性子分组里、位于并行分组内
            String code = editor.code();
            assertNotNull(editor.status.getText(), code);
            assertTrue(editor.status.getText().trim().isEmpty());
            assertTrue(code.contains("Actions.delay(0.25f)"));
            assertTrue(code.contains("Actions.delay(0.5f)"));
            assertTrue(code.contains("Actions.rotateTo(0f, 0.3f, Interpolation.sineOut)"));
            int parallelAt = code.indexOf("Actions.parallel(");
            int innerSeqAt = code.indexOf("Actions.sequence(", parallelAt);
            assertTrue("并行分组内应包含线性子分组: " + code, parallelAt >= 0 && innerSeqAt > parallelAt);
            assertTrue(code.indexOf("Actions.delay(0.5f)") > innerSeqAt);
            assertTrue(code.indexOf("Actions.rotateTo(") > code.indexOf("Actions.delay(0.5f)"));
            assertTrue(code.contains("总时长 1.35s"));

            // 树行数：根、线性、平移、延迟、并行、缩放、透明度、线性分支、延迟、旋转 = 10 行（全部展开）
            assertEquals(10, editor.tree.getRowCount());
            assertSame(branch.children.get(1),
                    ((DefaultMutableTreeNode) editor.tree.getSelectionPath().getLastPathComponent()).getUserObject());

            // 选中根节点后添加的步骤回到根末尾
            editor.selectNode(null);
            assertTrue(editor.typeTitle.getText().contains("根时间线"));
            editor.addMove.doClick(0);
            assertEquals(2, clip.root.children.size());
            assertEquals(Type.MOVE, clip.root.children.get(1).step.type);
            assertSame(clip.root.children.get(1), editor.node);
        });
    }

    @Test
    public void separateMoveUsesTwoDurationsAndRejectsInvalidInput() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AnimationEditor editor = new AnimationEditor("panel", initial(10, 20), null);
            editor.addMove.doClick(0);
            assertFalse("合并模式下隐藏 Y 时长", editor.moveDurY.isVisible());
            Step s = editor.clips.get(0).root.children.get(0).step;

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
            AtomicReference<List<Clip>> applied = new AtomicReference<>();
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
            Step s = editor.clips.get(0).root.children.get(0).step;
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

            // 延迟时长非法同样被拦截
            editor.addDelay.doClick(0);
            editor.delayDur.setText("0");
            assertNull("延迟时长必须大于 0", editor.code());
            assertTrue(editor.status.getText().contains("时长"));
            editor.delayDur.setText("0.75");
            String delayCode = editor.code();
            assertNotNull(delayCode);
            assertTrue(delayCode.contains("Actions.delay(0.75f)"));
        });
    }

    @Test
    public void managesClipsAndTreeOrderWithPromote() throws Exception {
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

            Clip clip = editor.clips.get(1);
            editor.addMove.doClick(0);
            editor.addRotate.doClick(0);
            assertEquals(2, clip.root.children.size());
            assertSame(clip.root.children.get(1), editor.node);
            assertTrue(editor.typeTitle.getText().contains("旋转"));

            // 上移：旋转到第一位
            editor.nodeUp.doClick(0);
            assertEquals(0, clip.root.children.indexOf(editor.node));
            assertEquals(Type.ROTATE, clip.root.children.get(0).step.type);
            assertFalse(editor.nodeUp.isEnabled());
            assertTrue(editor.nodeDown.isEnabled());

            // 在旋转后新建线性分组并加入平移
            editor.addSequence.doClick(0);
            assertEquals(3, clip.root.children.size());
            AnimNode seq = clip.root.children.get(1);
            assertEquals(AnimNode.Kind.SEQUENCE, seq.kind);
            assertSame(seq, editor.node);
            editor.addMove.doClick(0);
            assertEquals(1, seq.children.size());
            AnimNode newMove = seq.children.get(0);
            assertSame(newMove, editor.node);
            assertTrue(editor.nodeOut.isEnabled());

            // 移出分组：空分组自动清理，步骤回到上一级
            editor.nodeOut.doClick(0);
            assertEquals(3, clip.root.children.size());
            assertEquals(Type.ROTATE, clip.root.children.get(0).step.type);
            assertSame(newMove, clip.root.children.get(1));
            assertEquals(Type.MOVE, clip.root.children.get(2).step.type);
            assertSame(newMove, editor.node);
            assertFalse("已位于根下，不能再移出", editor.nodeOut.isEnabled());

            // 下移再删除
            editor.nodeDown.doClick(0);
            assertEquals(2, clip.root.children.indexOf(newMove));
            assertFalse(editor.nodeDown.isEnabled());
            editor.nodeRemove.doClick(0);
            assertEquals(2, clip.root.children.size());
            assertSame(clip.root.children.get(1), editor.node);
            assertEquals(Type.MOVE, editor.node.step.type);
            assertTrue(editor.typeTitle.getText().contains("平移"));

            // 切换方案
            editor.clipCombo.setSelectedIndex(0);
            assertSame(editor.clips.get(0), editor.clip);
            assertEquals(0, editor.clip.root.children.size());
            assertNull(editor.node);
            assertFalse(editor.nodeRemove.isEnabled());
            assertTrue(editor.addMove.isEnabled());

            // 删除全部方案后仍可新建
            assertTrue(editor.removeClip());
            assertEquals(1, editor.clips.size());
            assertSame(editor.clips.get(0), editor.clip);
            assertTrue(editor.removeClip());
            assertEquals(0, editor.clips.size());
            assertNull(editor.clip);
            assertEquals(0, editor.clipCombo.getItemCount());
            assertFalse(editor.addMove.isEnabled());
            assertFalse(editor.addSequence.isEnabled());
            assertTrue(editor.addClip());
            assertEquals(1, editor.clips.size());
            assertEquals("动画 1", editor.clip.name);
            assertTrue(editor.addMove.isEnabled());
            assertTrue(editor.addParallel.isEnabled());
        });
    }

    @Test
    public void editorPanelRendersWithTreeSteps() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AnimationEditor editor = new AnimationEditor("hero", initial(100, 200), null);
            editor.addMove.doClick(0);
            editor.moveSeparate.doClick(0);
            editor.addScale.doClick(0);
            editor.addRotate.doClick(0);
            editor.addAlpha.doClick(0);
            editor.addDelay.doClick(0);
            editor.addParallel.doClick(0);
            editor.addScale.doClick(0);
            editor.selectNode(editor.clips.get(0).root.children.get(0));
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
            // 树渲染器返回深色主题文本
            assertNotNull(editor.tree.getCellRenderer().getTreeCellRendererComponent(
                    editor.tree, editor.tree.getPathForRow(0).getLastPathComponent(), false, true, false, 0, false));
        });
    }

    @Test
    public void separateAxesAllowIndependentCurveSelection() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            AnimationEditor editor = new AnimationEditor("panel", initial(0, 0), null);
            editor.addMove.doClick(0);
            Step s = editor.clips.get(0).root.children.get(0).step;
            assertFalse("未分开设置时不显示/不启用 Y 缓动", editor.interpYCombo.isEnabled());
            assertEquals("未分开时缓动标签为通用文案", "缓动", labelText(editor.interpCombo));

            editor.moveSeparate.doClick(0);
            assertTrue("分开设置后应启用 Y 缓动", editor.interpYCombo.isEnabled());
            assertEquals("未单独设置时 Y 默认跟随 X", s.interpolation, s.curveY());

            // 先改 X：Y 仍跟随 X，界面同步
            editor.interpCombo.setSelectedIndex(5); // pow2Out
            assertEquals("pow2Out", s.interpolation);
            assertNull("未单独设置 Y 时保持跟随", s.interpolationY);
            assertEquals("pow2Out", s.curveY());

            // 再单独设置 Y：变为独立曲线，改 X 不再影响 Y
            editor.interpYCombo.setSelectedIndex(9); // bounceOut
            assertEquals("bounceOut", s.interpolationY);
            assertEquals("bounceOut", s.curveY());
            editor.interpCombo.setSelectedIndex(0); // linear
            assertEquals("linear", s.interpolation);
            assertEquals("bounceOut", s.curveY());

            editor.moveX.setText("120");
            editor.moveY.setText("60");
            editor.moveDurX.setText("0.2");
            editor.moveDurY.setText("0.5");
            String code = editor.code();
            assertNotNull(code);
            assertTrue("X 应使用独立曲线: " + code, code.contains("Actions.moveBy(120f, 0f, 0.2f, Interpolation.linear)"));
            assertTrue("Y 应使用独立曲线: " + code, code.contains("Actions.moveBy(0f, 60f, 0.5f, Interpolation.bounceOut)"));
            assertTrue("步骤摘要应包含两条曲线", LayoutAnim.summary(s).contains("linear")
                    && LayoutAnim.summary(s).contains("bounceOut"));

            // 关闭分开设置：恢复单曲线，Y 跟随 X
            editor.moveSeparate.doClick(0);
            assertNull(s.interpolationY);
            assertEquals("linear", s.curveY());
            assertFalse(editor.interpYCombo.isEnabled());
            String merged = editor.code();
            assertNotNull(merged);
            assertTrue(merged.contains("Actions.moveTo(120f, 60f, 0.2f, Interpolation.linear)"));
            assertFalse("合并后不再使用 Y 独立曲线", merged.contains("bounceOut"));

            // 缩放同样支持 X / Y 独立曲线
            editor.addScale.doClick(0);
            editor.scaleSeparate.doClick(0);
            Step scale = editor.clips.get(0).root.children.get(1).step;
            assertTrue(editor.interpYCombo.isEnabled());
            editor.scaleX.setText("2");
            editor.scaleY.setText("1.5");
            editor.scaleDurX.setText("0.3");
            editor.scaleDurY.setText("0.5");
            editor.interpYCombo.setSelectedIndex(2); // smooth
            assertEquals("smooth", scale.interpolationY);
            assertEquals("sineOut", scale.interpolation);
            String scaleCode = editor.code();
            assertNotNull(scaleCode);
            assertTrue(scaleCode.contains("Actions.scaleBy(1f, 0f, 0.3f, Interpolation.sineOut)"));
            assertTrue(scaleCode.contains("Actions.scaleBy(0f, 0.5f, 0.5f, Interpolation.smooth)"));
            assertTrue("合法配置不应有错误提示", editor.status.getText().trim().isEmpty());
        });
    }

    private static String labelText(javax.swing.JComboBox<?> combo) {
        Component parent = combo.getParent();
        if (parent instanceof Container) for (Component child : ((Container) parent).getComponents())
            if (child instanceof javax.swing.JLabel) return ((javax.swing.JLabel) child).getText();
        return null;
    }

    private static void layoutAll(Component c) {
        if (c instanceof Container) {
            Container p = (Container) c;
            p.doLayout();
            for (Component child : p.getComponents()) layoutAll(child);
        }
    }
}
