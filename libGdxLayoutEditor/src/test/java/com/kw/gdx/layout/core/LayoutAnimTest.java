package com.kw.gdx.layout.core;
import com.kw.gdx.layout.core.LayoutAnim.Type;
import com.kw.gdx.layout.core.LayoutAnim.Mode;
import com.kw.gdx.layout.core.LayoutAnim.Step;
import com.kw.gdx.layout.core.LayoutAnim.AnimNode;
import com.kw.gdx.layout.core.LayoutAnim.Clip;
import com.kw.gdx.layout.core.LayoutAnim.Initial;
import com.kw.gdx.layout.core.LayoutAnim.AnimNode.Kind;

import com.kw.gdx.layout.core.History;
import com.kw.gdx.layout.core.LayoutAnim;
import com.kw.gdx.layout.core.LayoutDocument;



import com.badlogic.gdx.utils.JsonValue;
import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.*;

/** 节点动画树模型：JSON 往返、旧数据兼容、校验、姿态推演、撤销写入与 libGDX Action 代码生成（headless）。 */
public class LayoutAnimTest {

    private static Step step(Type type) {
        return new Step(type);
    }

    private static AnimNode leaf(Type type) {
        return AnimNode.leaf(step(type));
    }

    private static Clip single(String name, AnimNode... children) {
        Clip c = new Clip(name);
        c.root.children.addAll(Arrays.asList(children));
        return c;
    }

    @Test
    public void jsonRoundTripPreservesTreeDelayAndAllStepTypes() {
        Clip clip = new Clip("  出场  ");

        Step move = step(Type.MOVE);
        move.mode = Mode.BY;
        move.x = 120;
        move.y = -40;
        move.durationX = 0.35f;
        move.interpolation = "pow2Out";

        Step moveSep = step(Type.MOVE);
        moveSep.mode = Mode.TO;
        moveSep.separate = true;
        moveSep.x = 540;
        moveSep.y = 960;
        moveSep.durationX = 0.2f;
        moveSep.durationY = 0.45f;

        Step scale = step(Type.SCALE);
        scale.separate = true;
        scale.x = 1.2f;
        scale.y = 0.8f;
        scale.durationX = 0.3f;
        scale.durationY = 0.5f;
        scale.interpolation = "linear";

        Step delay = step(Type.DELAY);
        delay.durationX = 0.25f;
        delay.durationY = 0.25f;

        Step rotate = step(Type.ROTATE);
        rotate.mode = Mode.TO;
        rotate.x = 90;
        rotate.durationX = 0.25f;

        Step alpha = step(Type.ALPHA);
        alpha.x = 0;
        alpha.durationX = 0.4f;
        alpha.interpolation = "sineInOut";

        // 根线性：[平移, 并行( 平移分轴, 缩放分轴, 线性(延迟, 旋转) ), 透明度]
        clip.root.children.add(AnimNode.leaf(move));
        clip.root.children.add(AnimNode.parallel(
                AnimNode.leaf(moveSep),
                AnimNode.leaf(scale),
                AnimNode.sequence(AnimNode.leaf(delay), AnimNode.leaf(rotate))));
        clip.root.children.add(AnimNode.leaf(alpha));
        List<Clip> clips = Collections.singletonList(clip);

        JsonValue written = LayoutAnim.write(clips);
        assertNotNull(written);
        assertEquals(2, written.getInt("Version"));
        JsonValue tree = written.get("Clips").get(0).get("Tree");
        assertEquals("sequence", tree.getString("Type"));
        assertEquals(3, tree.get("Children").size);
        JsonValue parallel = tree.get("Children").get(1);
        assertEquals("parallel", parallel.getString("Type"));
        assertEquals(3, parallel.get("Children").size);
        JsonValue nested = parallel.get("Children").get(2);
        assertEquals("sequence", nested.getString("Type"));
        assertEquals("delay", nested.get("Children").get(0).getString("Type"));
        assertEquals(0.25f, nested.get("Children").get(0).getFloat("Duration"), 1e-6f);

        JsonValue nodeData = new JsonValue(JsonValue.ValueType.object);
        nodeData.addChild(LayoutAnim.KEY, written);
        List<Clip> read = LayoutAnim.read(nodeData);
        assertEquals(1, read.size());
        Clip re = read.get(0);
        assertEquals("出场", re.name);
        assertEquals(3, re.root.children.size());

        AnimNode rm = re.root.children.get(0);
        assertEquals(Type.MOVE, rm.step.type);
        assertEquals(Mode.BY, rm.step.mode);
        assertFalse(rm.step.separate);
        assertEquals(120f, rm.step.x, 1e-4f);
        assertEquals(-40f, rm.step.y, 1e-4f);
        assertEquals(0.35f, rm.step.durationX, 1e-4f);
        assertEquals(0.35f, rm.step.durationY, 1e-4f);
        assertEquals("pow2Out", rm.step.interpolation);

        AnimNode rp = re.root.children.get(1);
        assertEquals(AnimNode.Kind.PARALLEL, rp.kind);
        assertEquals(3, rp.children.size());
        Step rms = rp.children.get(0).step;
        assertEquals(Type.MOVE, rms.type);
        assertEquals(Mode.TO, rms.mode);
        assertTrue(rms.separate);
        assertEquals(540f, rms.x, 1e-4f);
        assertEquals(960f, rms.y, 1e-4f);
        assertEquals(0.2f, rms.durationX, 1e-4f);
        assertEquals(0.45f, rms.durationY, 1e-4f);

        Step rs = rp.children.get(1).step;
        assertEquals(Type.SCALE, rs.type);
        assertTrue(rs.separate);
        assertEquals(1.2f, rs.x, 1e-4f);
        assertEquals(0.8f, rs.y, 1e-4f);
        assertEquals(0.3f, rs.durationX, 1e-4f);
        assertEquals(0.5f, rs.durationY, 1e-4f);
        assertEquals("linear", rs.interpolation);

        AnimNode rn = rp.children.get(2);
        assertEquals(AnimNode.Kind.SEQUENCE, rn.kind);
        assertEquals(2, rn.children.size());
        Step rd = rn.children.get(0).step;
        assertEquals(Type.DELAY, rd.type);
        assertEquals(0.25f, rd.durationX, 1e-4f);
        Step rr = rn.children.get(1).step;
        assertEquals(Type.ROTATE, rr.type);
        assertEquals(Mode.TO, rr.mode);
        assertEquals(90f, rr.x, 1e-4f);
        assertEquals(0.25f, rr.durationX, 1e-4f);

        Step ra = re.root.children.get(2).step;
        assertEquals(Type.ALPHA, ra.type);
        assertEquals(0f, ra.x, 1e-4f);
        assertEquals(0.4f, ra.durationX, 1e-4f);
        assertEquals("sineInOut", ra.interpolation);
        assertNull("往返后的树应通过校验", LayoutAnim.validate(read));
    }

    @Test
    public void legacyFlatStepsConvertToSequenceAndParallelTree() {
        JsonValue nodeData = new JsonValue(JsonValue.ValueType.object);
        JsonValue root = new JsonValue(JsonValue.ValueType.object);
        JsonValue clips = new JsonValue(JsonValue.ValueType.array);
        JsonValue clip = new JsonValue(JsonValue.ValueType.object);
        clip.addChild("Name", new JsonValue("旧方案"));
        JsonValue steps = new JsonValue(JsonValue.ValueType.array);

        // 第一步误带 Parallel 应忽略；随后 alpha 并行 => 并行组( move, alpha )
        JsonValue a = new JsonValue(JsonValue.ValueType.object);
        a.addChild("Type", new JsonValue("move"));
        a.addChild("X", new JsonValue(10));
        a.addChild("Parallel", new JsonValue(true));
        steps.addChild(a);

        JsonValue b = new JsonValue(JsonValue.ValueType.object);
        b.addChild("Type", new JsonValue("alpha"));
        b.addChild("Alpha", new JsonValue(0));
        b.addChild("Duration", new JsonValue(0.2));
        b.addChild("Parallel", new JsonValue(true));
        steps.addChild(b);

        // 新的顺序段：scale 单独一步，再跟同步 rotate => 并行组( scale, rotate )
        JsonValue c = new JsonValue(JsonValue.ValueType.object);
        c.addChild("Type", new JsonValue("scale"));
        c.addChild("X", new JsonValue(2));
        c.addChild("Y", new JsonValue(2));
        steps.addChild(c);

        JsonValue d = new JsonValue(JsonValue.ValueType.object);
        d.addChild("Type", new JsonValue("rotate"));
        d.addChild("Angle", new JsonValue(90));
        d.addChild("Parallel", new JsonValue(true));
        steps.addChild(d);

        clip.addChild("Steps", steps);
        clips.addChild(clip);
        root.addChild("Clips", clips);
        root.addChild("Version", new JsonValue(1));
        nodeData.addChild(LayoutAnim.KEY, root);

        List<Clip> read = LayoutAnim.read(nodeData);
        assertEquals(1, read.size());
        Clip re = read.get(0);
        assertEquals("旧方案", re.name);
        assertEquals(2, re.root.children.size());
        assertEquals(AnimNode.Kind.PARALLEL, re.root.children.get(0).kind);
        assertEquals(2, re.root.children.get(0).children.size());
        assertEquals(Type.MOVE, re.root.children.get(0).children.get(0).step.type);
        assertEquals(Type.ALPHA, re.root.children.get(0).children.get(1).step.type);
        assertEquals(AnimNode.Kind.PARALLEL, re.root.children.get(1).kind);
        assertEquals(2, re.root.children.get(1).children.size());
        assertEquals(Type.SCALE, re.root.children.get(1).children.get(0).step.type);
        assertEquals(Type.ROTATE, re.root.children.get(1).children.get(1).step.type);
        // 旧数据缺省字段容错
        Step first = re.root.children.get(0).children.get(0).step;
        assertEquals(0f, first.y, 1e-4f);
        assertEquals(0.3f, first.durationX, 1e-4f);
        assertEquals("sineOut", first.interpolation);
        assertNull(LayoutAnim.validate(read));
        // 时长：并行(0.3, 0.2)=0.3 + 并行(0.3, 0.3)=0.3
        assertEquals(0.6f, LayoutAnim.duration(re), 1e-4f);
    }

    @Test
    public void emptyClipsWriteNullAndReadEmpty() {
        assertNull(LayoutAnim.write(null));
        assertNull(LayoutAnim.write(Collections.<Clip>emptyList()));
        assertTrue(LayoutAnim.read(null).isEmpty());
        assertTrue(LayoutAnim.read(new JsonValue(JsonValue.ValueType.object)).isEmpty());
        assertNull(LayoutAnim.validate(null));
        assertNull(LayoutAnim.validate(Collections.<Clip>emptyList()));
    }

    @Test
    public void validationRejectsInvalidStepsEmptyGroupsAndParallelConflicts() {
        // 空名称 / 重名 / 空方案
        Clip unnamed = single("  ", leaf(Type.MOVE));
        assertTrue(LayoutAnim.validate(Collections.singletonList(unnamed)).contains("名称"));

        Clip a = single("同名", leaf(Type.MOVE));
        Clip b = single("同名", leaf(Type.ALPHA));
        assertTrue(LayoutAnim.validate(Arrays.asList(a, b)).contains("重复"));

        Clip empty = new Clip("空");
        assertTrue(LayoutAnim.validate(Collections.singletonList(empty)).contains("至少需要一个步骤"));

        Clip emptyGroup = single("空组", leaf(Type.MOVE), AnimNode.sequence());
        assertTrue(LayoutAnim.validate(Collections.singletonList(emptyGroup)).contains("空的分组"));

        // 时长与数值范围
        Step badMove = step(Type.MOVE);
        badMove.durationX = 0;
        assertTrue(LayoutAnim.validate(Collections.singletonList(single("坏", AnimNode.leaf(badMove)))).contains("时长"));

        Step badDelay = step(Type.DELAY);
        badDelay.durationX = 0;
        assertTrue(LayoutAnim.validate(Collections.singletonList(single("延迟坏", AnimNode.leaf(badDelay)))).contains("时长"));

        Step badScale = step(Type.SCALE);
        badScale.x = 0;
        badScale.y = 1;
        assertTrue(LayoutAnim.validate(Collections.singletonList(single("缩放", AnimNode.leaf(badScale)))).contains("缩放倍率"));

        Step badAlpha = step(Type.ALPHA);
        badAlpha.x = 1.5f;
        assertTrue(LayoutAnim.validate(Collections.singletonList(single("透明", AnimNode.leaf(badAlpha)))).contains("透明度"));

        Step sep = step(Type.MOVE);
        sep.separate = true;
        sep.durationX = 0.2f;
        sep.durationY = 0f;
        assertTrue(LayoutAnim.validate(Collections.singletonList(single("分开", AnimNode.leaf(sep)))).contains("时长"));

        // 并行冲突：同一并行组内两步都修改平移通道
        Clip conflict = single("冲突", AnimNode.parallel(leaf(Type.MOVE), leaf(Type.ALPHA), leaf(Type.MOVE)));
        assertTrue(LayoutAnim.validate(Collections.singletonList(conflict)).contains("同一属性"));

        // 嵌套分支冲突：并行组内一条线性分支再次修改平移
        Clip nestedConflict = single("嵌套冲突", AnimNode.parallel(
                leaf(Type.MOVE),
                AnimNode.sequence(leaf(Type.DELAY), leaf(Type.MOVE))));
        assertTrue(LayoutAnim.validate(Collections.singletonList(nestedConflict)).contains("同一属性"));

        // 分开平移只改 X 通道，仍与另一条整平移分支冲突
        Step onlyX = step(Type.MOVE);
        onlyX.separate = true;
        Clip conflict2 = single("冲突2", AnimNode.parallel(AnimNode.leaf(onlyX), leaf(Type.MOVE)));
        assertTrue(LayoutAnim.validate(Collections.singletonList(conflict2)).contains("同一属性"));

        // 不同通道并行 + 延迟不修改属性：合法
        Step okScale = step(Type.SCALE);
        okScale.x = 1.2f;
        okScale.y = 0.8f;
        Clip ok = single("同时", AnimNode.sequence(
                leaf(Type.MOVE),
                AnimNode.parallel(
                        AnimNode.leaf(okScale),
                        leaf(Type.ALPHA),
                        AnimNode.sequence(AnimNode.leaf(step(Type.DELAY)), leaf(Type.ROTATE)))));
        assertNull(LayoutAnim.validate(Collections.singletonList(ok)));
    }

    @Test
    public void generatesSequenceParallelDelayAndSingleActionCode() {
        Initial init = new Initial(0, 0, 1, 1, 0, 1);

        Step move = step(Type.MOVE);
        move.mode = Mode.TO;
        move.x = 100;
        move.y = 200;
        move.durationX = 0.4f;
        move.interpolation = "sineOut";

        Step alpha = step(Type.ALPHA);
        alpha.x = 0;
        alpha.durationX = 0.4f;
        alpha.interpolation = "sineOut";

        Step scale = step(Type.SCALE);
        scale.x = 1.5f;
        scale.y = 2f;
        scale.durationX = 0.25f;
        scale.interpolation = "pow2Out";

        Step rotate = step(Type.ROTATE);
        rotate.mode = Mode.BY;
        rotate.x = 45;
        rotate.durationX = 0.2f;
        rotate.interpolation = "linear";

        // 根线性：[ 并行(平移, 透明度) .4s, 缩放 .25s, 旋转 .2s ] => 总时长 0.85s
        Clip clip = single("出场",
                AnimNode.parallel(AnimNode.leaf(move), AnimNode.leaf(alpha)),
                AnimNode.leaf(scale),
                AnimNode.leaf(rotate));
        String code = LayoutAnim.code(Collections.singletonList(clip), "btnStart", init);
        assertTrue(code.contains("static void play_btnStart_1(Stage stage)"));
        assertTrue(code.contains("findActor(\"btnStart\")"));
        assertTrue(code.contains("Actions.sequence("));
        assertTrue(code.contains("Actions.parallel("));
        assertTrue(code.contains("Actions.moveTo(100f, 200f, 0.4f, Interpolation.sineOut)"));
        assertTrue(code.contains("Actions.alpha(0f, 0.4f, Interpolation.sineOut)"));
        assertTrue(code.contains("Actions.scaleTo(1.5f, 2f, 0.25f, Interpolation.pow2Out)"));
        assertTrue(code.contains("Actions.rotateBy(45f, 0.2f, Interpolation.linear)"));
        assertTrue(code.contains("import com.badlogic.gdx.scenes.scene2d.actions.Actions"));
        assertTrue(code.contains("动画「出场」"));
        assertTrue(code.contains("总时长 0.85s"));
        // sequence 包住 parallel，后续步骤在 sequence 中位于 parallel 之后
        assertTrue(code.indexOf("Actions.sequence(") < code.indexOf("Actions.parallel("));
        assertTrue(code.indexOf("Actions.moveTo(") < code.indexOf("Actions.alpha("));
        assertTrue(code.indexOf("Actions.alpha(") < code.indexOf("Actions.scaleTo("));
        assertEquals(0.85f, LayoutAnim.duration(clip), 1e-4f);

        // 单步方案不包多余 sequence
        Clip one = single("单步", leaf(Type.MOVE));
        one.root.children.get(0).step.mode = Mode.BY;
        one.root.children.get(0).step.x = 10;
        one.root.children.get(0).step.y = 20;
        one.root.children.get(0).step.durationX = 0.5f;
        String single = LayoutAnim.code(Collections.singletonList(one), "n", init);
        assertFalse(single.contains("Actions.sequence("));
        assertTrue(single.contains("target.addAction(Actions.moveBy(10f, 20f, 0.5f, Interpolation.sineOut));"));

        // 多个方案各生成一个方法，方法名带序号避免冲突
        String two = LayoutAnim.code(Arrays.asList(one, clip), "节点-A", init);
        assertTrue(two.contains("play_节点_A_1"));
        assertTrue(two.contains("play_节点_A_2"));
        assertTrue(LayoutAnim.code(Collections.<Clip>emptyList(), "n", init).startsWith("// 尚未配置"));
    }

    @Test
    public void delayAndNestedGroupsGenerateActionsAndAffectDurationAndState() {
        Initial init = new Initial(0, 0, 1, 1, 0, 1);
        Step delay = step(Type.DELAY);
        delay.durationX = 0.5f;

        Step move = step(Type.MOVE);
        move.mode = Mode.BY;
        move.x = 10;
        move.y = 20;
        move.durationX = 0.3f;

        Step innerDelay = step(Type.DELAY);
        innerDelay.durationX = 0.2f;

        Step alpha = step(Type.ALPHA);
        alpha.x = 0;
        alpha.durationX = 0.4f;

        Step rotate = step(Type.ROTATE);
        rotate.mode = Mode.TO;
        rotate.x = 90;
        rotate.durationX = 0.2f;

        // 根线性：[ 延迟 0.5, 并行( 平移, 线性(延迟 0.2, 透明度) ), 旋转 ]
        Clip clip = single("嵌套",
                AnimNode.leaf(delay),
                AnimNode.parallel(
                        AnimNode.leaf(move),
                        AnimNode.sequence(AnimNode.leaf(innerDelay), AnimNode.leaf(alpha))),
                AnimNode.leaf(rotate));
        assertNull(LayoutAnim.validate(Collections.singletonList(clip)));
        // 0.5 + max(0.3, 0.6) + 0.2 = 1.3
        assertEquals(1.3f, LayoutAnim.duration(clip), 1e-4f);

        String code = LayoutAnim.code(Collections.singletonList(clip), "hero", init);
        assertTrue(code.contains("Actions.delay(0.5f)"));
        assertTrue(code.contains("Actions.delay(0.2f)"));
        assertTrue(code.contains("Actions.moveBy(10f, 20f, 0.3f, Interpolation.sineOut)"));
        assertTrue(code.contains("Actions.alpha(0f, 0.4f, Interpolation.sineOut)"));
        assertTrue(code.contains("Actions.rotateTo(90f, 0.2f, Interpolation.sineOut)"));
        assertTrue(code.contains("Actions.parallel("));
        // 延迟必须排在其后的透明度之前，并且内层线性包在 parallel 中
        assertTrue(code.indexOf("Actions.delay(0.2f)") < code.indexOf("Actions.alpha("));
        assertTrue(code.indexOf("Actions.delay(0.5f)") < code.indexOf("Actions.parallel("));
        assertTrue(code.contains("总时长 1.3s"));

        LayoutAnim.State end = LayoutAnim.stateAfter(clip, init);
        assertEquals(10f, end.x, 1e-4f);
        assertEquals(20f, end.y, 1e-4f);
        assertEquals(0f, end.alpha, 1e-4f);
        assertEquals(90f, end.rotation, 1e-4f);
        assertEquals(1f, end.scaleX, 1e-4f);
        assertTrue("摘要应显示延迟", LayoutAnim.summary(delay).equals("延迟 0.5s"));
        assertTrue("树节点摘要应包含步数与时长", LayoutAnim.summary(clip.root.children.get(1)).contains("并行执行")
                && LayoutAnim.summary(clip.root.children.get(1)).contains("0.6s"));
    }

    @Test
    public void separateAxesUseSimulatedStateAndRelativeActions() {
        Initial init = new Initial(10, 20, 1, 2, 0, 1);
        Clip clip = new Clip("分开");

        Step move = step(Type.MOVE);
        move.mode = Mode.TO;
        move.separate = true;
        move.x = 110;
        move.y = 40;
        move.durationX = 0.2f;
        move.durationY = 0.4f;
        move.interpolation = "linear";

        Step move2 = step(Type.MOVE);
        move2.mode = Mode.BY;
        move2.separate = true;
        move2.x = -10;
        move2.y = 5;
        move2.durationX = 0.1f;
        move2.durationY = 0.1f;
        move2.interpolation = "linear";

        Step scale = step(Type.SCALE);
        scale.separate = true;
        scale.x = 2;
        scale.y = 1;
        scale.durationX = 0.3f;
        scale.durationY = 0.6f;
        scale.interpolation = "linear";

        clip.root.children.addAll(Arrays.asList(AnimNode.leaf(move), AnimNode.leaf(move2), AnimNode.leaf(scale)));
        String code = LayoutAnim.code(Collections.singletonList(clip), "panel", init);
        // 第一步：TO 目标换算为相对当前 (10,20) 的 moveBy，X/Y 各自时长
        assertTrue(code.contains("Actions.moveBy(100f, 0f, 0.2f, Interpolation.linear)"));
        assertTrue(code.contains("Actions.moveBy(0f, 20f, 0.4f, Interpolation.linear)"));
        // 第二步起点已变为 (110,40)：BY 偏移按组起始姿态换算（直接位移量）
        assertTrue(code.contains("Actions.moveBy(-10f, 0f, 0.1f, Interpolation.linear)"));
        assertTrue(code.contains("Actions.moveBy(0f, 5f, 0.1f, Interpolation.linear)"));
        // scaleBy 采用加法，Y 2 -> 1 需要 -1。
        assertTrue(code.contains("Actions.scaleBy(1f, 0f, 0.3f, Interpolation.linear)"));
        assertTrue(code.contains("Actions.scaleBy(0f, -1f, 0.6f, Interpolation.linear)"));
        com.badlogic.gdx.scenes.scene2d.Actor actor = new com.badlogic.gdx.scenes.scene2d.Actor();
        actor.setPosition(10, 20);
        actor.setScale(1, 2);
        actor.addAction(LayoutAnim.previewAction(Collections.singletonList(clip), init));
        for (int i = 0; i < 200; i++) actor.act(1f / 60);
        assertEquals(100, actor.getX(), .001f);
        assertEquals(45, actor.getY(), .001f);
        assertEquals(2, actor.getScaleX(), .001f);
        assertEquals(1, actor.getScaleY(), .001f);
        // 每个分开设置的步骤自身形成 parallel 组，整体按顺序 sequence
        assertTrue(code.contains("Actions.sequence("));
        assertTrue(code.contains("Actions.parallel("));
        assertEquals(1.1f, LayoutAnim.duration(clip), 0.001f);
    }

    @Test
    public void stateAfterSimulatesTreeSequenceParallelAndDelay() {
        Initial init = new Initial(0, 0, 1, 1, 0, 1);
        Clip clip = new Clip("推演");

        Step move = step(Type.MOVE);
        move.mode = Mode.BY;
        move.x = 50;
        move.y = 30;
        move.durationX = 0.2f;

        Step fade = step(Type.ALPHA);
        fade.x = 0.5f;
        fade.durationX = 0.2f;

        Step to = step(Type.MOVE);
        to.mode = Mode.TO;
        to.x = 200;
        to.y = 100;
        to.durationX = 0.3f;

        Step scale = step(Type.SCALE);
        scale.x = 2;
        scale.y = 3;
        scale.durationX = 0.3f;

        Step spin = step(Type.ROTATE);
        spin.mode = Mode.BY;
        spin.x = 90;
        spin.durationX = 0.1f;

        // 根线性：[ 并行(平移, 透明度) 0.2, 并行(到目标平移, 缩放) 0.3, 旋转 0.1 ]
        clip.root.children.addAll(Arrays.asList(
                AnimNode.parallel(AnimNode.leaf(move), AnimNode.leaf(fade)),
                AnimNode.parallel(AnimNode.leaf(to), AnimNode.leaf(scale)),
                AnimNode.leaf(spin)));
        LayoutAnim.State end = LayoutAnim.stateAfter(clip, init);
        assertEquals(200f, end.x, 1e-4f);
        assertEquals(100f, end.y, 1e-4f);
        assertEquals(0.5f, end.alpha, 1e-4f);
        assertEquals(2f, end.scaleX, 1e-4f);
        assertEquals(3f, end.scaleY, 1e-4f);
        assertEquals(90f, end.rotation, 1e-4f);
        assertEquals(0.6f, LayoutAnim.duration(clip), 1e-4f);

        // 分开设置的平移同时改两个轴
        Clip sep = new Clip("分轴");
        Step s = step(Type.MOVE);
        s.mode = Mode.TO;
        s.separate = true;
        s.x = 40;
        s.y = -5;
        sep.root.children.add(AnimNode.leaf(s));
        LayoutAnim.State sepEnd = LayoutAnim.stateAfter(sep, init);
        assertEquals(40f, sepEnd.x, 1e-4f);
        assertEquals(-5f, sepEnd.y, 1e-4f);

        // 延迟不改变姿态，但计入总时长
        Clip waiting = new Clip("延迟");
        Step d = step(Type.DELAY);
        d.durationX = 0.4f;
        waiting.root.children.addAll(Arrays.asList(AnimNode.leaf(d), AnimNode.leaf(move)));
        LayoutAnim.State waitEnd = LayoutAnim.stateAfter(waiting, init);
        assertEquals(50f, waitEnd.x, 1e-4f);
        assertEquals(30f, waitEnd.y, 1e-4f);
        assertEquals(0.6f, LayoutAnim.duration(waiting), 1e-4f);
    }

    @Test
    public void applyWritesNodeJsonWithUndoRedoAndSurvivesSave() throws Exception {
        LayoutDocument doc = LayoutDocument.blank();
        History history = new History();
        Clip clip = single("出场", leaf(Type.MOVE));
        clip.root.children.get(0).step.x = 100;
        List<Clip> clips = Collections.singletonList(clip);

        assertTrue(LayoutAnim.apply(doc.root, history, clips));
        assertNotNull(doc.root.data.get(LayoutAnim.KEY));
        assertEquals(1, LayoutAnim.read(doc.root.data).size());
        assertEquals("出场", LayoutAnim.read(doc.root.data).get(0).name);
        assertTrue(history.dirty());

        // 相同内容再次保存不产生新历史
        assertFalse(LayoutAnim.apply(doc.root, history, clips));

        history.step(false);
        assertNull("撤销后应移除节点动画字段", doc.root.data.get(LayoutAnim.KEY));
        assertFalse(history.canUndo());
        history.step(true);
        assertNotNull("重做后应恢复动画字段", doc.root.data.get(LayoutAnim.KEY));
        assertEquals(1, LayoutAnim.read(doc.root.data).size());

        // 保存为布局 JSON 后字段保留，并可被重新读取
        Path dir = Files.createTempDirectory("layout-anim-test");
        try {
            Path target = dir.resolve("test.json");
            new LayoutFile(doc, dir).save(target, false);
            String saved = new String(Files.readAllBytes(target), StandardCharsets.UTF_8);
            assertTrue(saved.contains("\"LayoutAnimations\""));
            assertTrue(saved.contains("\"Tree\""));
            assertTrue(saved.contains("\"sequence\""));
            LayoutDocument reloaded = LayoutDocument.read(target);
            assertEquals(1, LayoutAnim.read(reloaded.root.data).size());
            assertEquals(100f, LayoutAnim.read(reloaded.root.data).get(0).root.children.get(0).step.x, 1e-4f);
        } finally {
            try (java.util.stream.Stream<Path> paths = Files.walk(dir)) {
                paths.sorted(java.util.Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
            }
        }

        // 清空方案：移除字段，撤销可恢复
        history = new History();
        LayoutAnim.apply(doc.root, history, Arrays.asList(clip));
        assertTrue(LayoutAnim.apply(doc.root, history, new ArrayList<Clip>()));
        assertNull(doc.root.data.get(LayoutAnim.KEY));
        history.step(false);
        assertNotNull(doc.root.data.get(LayoutAnim.KEY));
    }

    @Test
    public void separateAxesSupportIndependentInterpolationCurves() {
        Initial init = new Initial(0, 0, 1, 1, 0, 1);
        Clip clip = new Clip("分曲线");

        Step move = step(Type.MOVE);
        move.mode = Mode.TO;
        move.separate = true;
        move.x = 100;
        move.y = 50;
        move.durationX = 0.2f;
        move.durationY = 0.4f;
        move.interpolation = "linear";
        move.interpolationY = "bounceOut";

        Step scale = step(Type.SCALE);
        scale.separate = true;
        scale.x = 2;
        scale.y = 1.5f;
        scale.durationX = 0.3f;
        scale.durationY = 0.5f;
        scale.interpolation = "sineOut";
        scale.interpolationY = "pow2Out";

        clip.root.children.add(AnimNode.leaf(move));
        clip.root.children.add(AnimNode.leaf(scale));
        List<Clip> clips = Collections.singletonList(clip);
        assertNull("不同轴各自的缓动应通过校验", LayoutAnim.validate(clips));

        String code = LayoutAnim.code(clips, "panel", init);
        // 平移：X 用 linear，Y 用 bounceOut，各自时长
        assertTrue(code.contains("Actions.moveBy(100f, 0f, 0.2f, Interpolation.linear)"));
        assertTrue(code.contains("Actions.moveBy(0f, 50f, 0.4f, Interpolation.bounceOut)"));
        // 缩放：X 用 sineOut，Y 用 pow2Out，各自时长
        assertTrue(code.contains("Actions.scaleBy(1f, 0f, 0.3f, Interpolation.sineOut)"));
        assertTrue(code.contains("Actions.scaleBy(0f, 0.5f, 0.5f, Interpolation.pow2Out)"));

        // 摘要同时展示 X / Y 各自曲线
        String moveSummary = LayoutAnim.summary(move);
        assertTrue("平移摘要应含 X 曲线与 Y 曲线: " + moveSummary,
                moveSummary.contains("linear") && moveSummary.contains("bounceOut") && moveSummary.contains("Y"));
        String scaleSummary = LayoutAnim.summary(scale);
        assertTrue("缩放摘要应含 X 曲线与 Y 曲线: " + scaleSummary,
                scaleSummary.contains("sineOut") && scaleSummary.contains("pow2Out"));

        // JSON 往返保留 Y 独立曲线；未设置 Y 时保持跟随 X
        JsonValue nodeData = new JsonValue(JsonValue.ValueType.object);
        nodeData.addChild(LayoutAnim.KEY, LayoutAnim.write(clips));
        JsonValue moveJson = nodeData.get(LayoutAnim.KEY).get("Clips").get(0).get("Tree").get("Children").get(0);
        assertEquals("linear", moveJson.getString("Interpolation"));
        assertEquals("bounceOut", moveJson.getString("InterpolationY"));
        List<Clip> read = LayoutAnim.read(nodeData);
        Step rm = read.get(0).root.children.get(0).step;
        assertEquals("linear", rm.interpolation);
        assertEquals("bounceOut", rm.interpolationY);
        assertEquals("bounceOut", rm.curveY());
        Step rs = read.get(0).root.children.get(1).step;
        assertEquals("sineOut", rs.interpolation);
        assertEquals("pow2Out", rs.curveY());

        Step follow = step(Type.MOVE);
        follow.separate = true;
        follow.interpolation = "pow3Out";
        assertNull("未单独设置时 Y 跟随 X", follow.interpolationY);
        assertEquals("pow3Out", follow.curveY());
        JsonValue followJson = LayoutAnim.write(Collections.singletonList(single("跟随", AnimNode.leaf(follow))));
        JsonValue followStep = followJson.get("Clips").get(0).get("Tree").get("Children").get(0);
        assertNull("跟随 X 时不写出 InterpolationY", followStep.get("InterpolationY"));
        Step refollow = LayoutAnim.read(wrap(followJson)).get(0).root.children.get(0).step;
        assertNull(refollow.interpolationY);
        assertEquals("pow3Out", refollow.curveY());

        // 非法 Y 曲线校验报错
        Step broken = step(Type.SCALE);
        broken.separate = true;
        broken.x = 1;
        broken.y = 1;
        broken.durationX = 0.2f;
        broken.durationY = 0.2f;
        broken.interpolationY = "nope";
        String error = LayoutAnim.validate(Collections.singletonList(single("坏曲线", AnimNode.leaf(broken))));
        assertNotNull(error);
        assertTrue("错误信息应指出 Y 缓动无效: " + error, error.contains("Y 缓动"));
    }

    private static JsonValue wrap(JsonValue animations) {
        JsonValue nodeData = new JsonValue(JsonValue.ValueType.object);
        nodeData.addChild(LayoutAnim.KEY, animations);
        return nodeData;
    }
}
