package com.kw.gdx.layout;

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

/** 节点动画模型：JSON 往返、校验、姿态推演、撤销写入与 libGDX Action 代码生成（headless）。 */
public class LayoutAnimTest {

    private static LayoutAnim.Step step(LayoutAnim.Type type) {
        return new LayoutAnim.Step(type);
    }

    @Test
    public void jsonRoundTripPreservesAllStepTypes() {
        List<LayoutAnim.Clip> clips = new ArrayList<>();
        LayoutAnim.Clip clip = new LayoutAnim.Clip("  出场  ");

        LayoutAnim.Step move = step(LayoutAnim.Type.MOVE);
        move.mode = LayoutAnim.Mode.BY;
        move.x = 120;
        move.y = -40;
        move.durationX = 0.35f;
        move.interpolation = "pow2Out";
        move.parallel = true; // 第一步的同步标记应被归一化为 false

        LayoutAnim.Step moveSep = step(LayoutAnim.Type.MOVE);
        moveSep.mode = LayoutAnim.Mode.TO;
        moveSep.separate = true;
        moveSep.parallel = true;
        moveSep.x = 540;
        moveSep.y = 960;
        moveSep.durationX = 0.2f;
        moveSep.durationY = 0.45f;

        LayoutAnim.Step scale = step(LayoutAnim.Type.SCALE);
        scale.separate = true;
        scale.x = 1.2f;
        scale.y = 0.8f;
        scale.durationX = 0.3f;
        scale.durationY = 0.5f;
        scale.interpolation = "linear";

        LayoutAnim.Step rotate = step(LayoutAnim.Type.ROTATE);
        rotate.mode = LayoutAnim.Mode.TO;
        rotate.x = 90;
        rotate.durationX = 0.25f;

        LayoutAnim.Step alpha = step(LayoutAnim.Type.ALPHA);
        alpha.x = 0;
        alpha.durationX = 0.4f;
        alpha.interpolation = "sineInOut";

        clip.steps.addAll(Arrays.asList(move, moveSep, scale, rotate, alpha));
        clips.add(clip);

        JsonValue written = LayoutAnim.write(clips);
        assertNotNull(written);
        assertEquals(1, written.getInt("Version"));
        JsonValue nodeData = new JsonValue(JsonValue.ValueType.object);
        nodeData.addChild(LayoutAnim.KEY, written);

        List<LayoutAnim.Clip> read = LayoutAnim.read(nodeData);
        assertEquals(1, read.size());
        assertEquals("出场", read.get(0).name);
        List<LayoutAnim.Step> steps = read.get(0).steps;
        assertEquals(5, steps.size());

        LayoutAnim.Step rm = steps.get(0);
        assertEquals(LayoutAnim.Type.MOVE, rm.type);
        assertEquals(LayoutAnim.Mode.BY, rm.mode);
        assertFalse("第一步不应保留同步标记", rm.parallel);
        assertFalse(rm.separate);
        assertEquals(120f, rm.x, 1e-4f);
        assertEquals(-40f, rm.y, 1e-4f);
        assertEquals(0.35f, rm.durationX, 1e-4f);
        assertEquals(0.35f, rm.durationY, 1e-4f);
        assertEquals("pow2Out", rm.interpolation);

        LayoutAnim.Step rms = steps.get(1);
        assertEquals(LayoutAnim.Mode.TO, rms.mode);
        assertTrue(rms.separate);
        assertTrue(rms.parallel);
        assertEquals(540f, rms.x, 1e-4f);
        assertEquals(960f, rms.y, 1e-4f);
        assertEquals(0.2f, rms.durationX, 1e-4f);
        assertEquals(0.45f, rms.durationY, 1e-4f);

        LayoutAnim.Step rs = steps.get(2);
        assertEquals(LayoutAnim.Type.SCALE, rs.type);
        assertEquals(LayoutAnim.Mode.TO, rs.mode);
        assertTrue(rs.separate);
        assertEquals(1.2f, rs.x, 1e-4f);
        assertEquals(0.8f, rs.y, 1e-4f);
        assertEquals(0.3f, rs.durationX, 1e-4f);
        assertEquals(0.5f, rs.durationY, 1e-4f);
        assertEquals("linear", rs.interpolation);

        LayoutAnim.Step rr = steps.get(3);
        assertEquals(LayoutAnim.Type.ROTATE, rr.type);
        assertEquals(LayoutAnim.Mode.TO, rr.mode);
        assertEquals(90f, rr.x, 1e-4f);
        assertEquals(0.25f, rr.durationX, 1e-4f);
        assertEquals(0.25f, rr.durationY, 1e-4f);

        LayoutAnim.Step ra = steps.get(4);
        assertEquals(LayoutAnim.Type.ALPHA, ra.type);
        assertEquals(LayoutAnim.Mode.TO, ra.mode);
        assertEquals(0f, ra.x, 1e-4f);
        assertEquals(0.4f, ra.durationX, 1e-4f);
        assertEquals("sineInOut", ra.interpolation);

        // 旧数据 / 缺省字段容错
        JsonValue legacy = new JsonValue(JsonValue.ValueType.object);
        JsonValue legacyRoot = new JsonValue(JsonValue.ValueType.object);
        JsonValue clipsArray = new JsonValue(JsonValue.ValueType.array);
        JsonValue legacyClip = new JsonValue(JsonValue.ValueType.object);
        legacyClip.addChild("Name", new JsonValue("旧"));
        JsonValue stepsArray = new JsonValue(JsonValue.ValueType.array);
        JsonValue item = new JsonValue(JsonValue.ValueType.object);
        item.addChild("Type", new JsonValue("move"));
        item.addChild("X", new JsonValue(10));
        stepsArray.addChild(item);
        legacyClip.addChild("Steps", stepsArray);
        clipsArray.addChild(legacyClip);
        legacyRoot.addChild("Clips", clipsArray);
        legacy.addChild(LayoutAnim.KEY, legacyRoot);
        List<LayoutAnim.Clip> legacyClips = LayoutAnim.read(legacy);
        assertEquals(1, legacyClips.size());
        assertEquals(1, legacyClips.get(0).steps.size());
        LayoutAnim.Step old = legacyClips.get(0).steps.get(0);
        assertEquals(10f, old.x, 1e-4f);
        assertEquals(0f, old.y, 1e-4f);
        assertEquals(0.3f, old.durationX, 1e-4f);
        assertEquals("sineOut", old.interpolation);
    }

    @Test
    public void emptyClipsWriteNullAndReadEmpty() {
        assertNull(LayoutAnim.write(null));
        assertNull(LayoutAnim.write(Collections.<LayoutAnim.Clip>emptyList()));
        assertTrue(LayoutAnim.read(null).isEmpty());
        assertTrue(LayoutAnim.read(new JsonValue(JsonValue.ValueType.object)).isEmpty());
        assertNull(LayoutAnim.validate(null));
        assertNull(LayoutAnim.validate(Collections.<LayoutAnim.Clip>emptyList()));
    }

    @Test
    public void validationRejectsInvalidStepsAndParallelConflicts() {
        // 空名称 / 重名 / 空方案
        LayoutAnim.Clip unnamed = new LayoutAnim.Clip("  ");
        unnamed.steps.add(step(LayoutAnim.Type.MOVE));
        assertTrue(LayoutAnim.validate(Collections.singletonList(unnamed)).contains("名称"));

        LayoutAnim.Clip a = new LayoutAnim.Clip("同名");
        a.steps.add(step(LayoutAnim.Type.MOVE));
        LayoutAnim.Clip b = new LayoutAnim.Clip("同名");
        b.steps.add(step(LayoutAnim.Type.ALPHA));
        assertTrue(LayoutAnim.validate(Arrays.asList(a, b)).contains("重复"));

        LayoutAnim.Clip empty = new LayoutAnim.Clip("空");
        assertTrue(LayoutAnim.validate(Collections.singletonList(empty)).contains("至少需要一个步骤"));

        // 时长与数值范围
        LayoutAnim.Clip bad = new LayoutAnim.Clip("坏");
        LayoutAnim.Step move = step(LayoutAnim.Type.MOVE);
        move.durationX = 0;
        bad.steps.add(move);
        assertTrue(LayoutAnim.validate(Collections.singletonList(bad)).contains("时长"));

        LayoutAnim.Step scale = step(LayoutAnim.Type.SCALE);
        scale.x = 0;
        scale.y = 1;
        assertTrue(LayoutAnim.validate(Collections.singletonList(clip("缩放", scale))).contains("缩放倍率"));

        LayoutAnim.Step alpha = step(LayoutAnim.Type.ALPHA);
        alpha.x = 1.5f;
        assertTrue(LayoutAnim.validate(Collections.singletonList(clip("透明", alpha))).contains("透明度"));

        LayoutAnim.Step sep = step(LayoutAnim.Type.MOVE);
        sep.separate = true;
        sep.durationX = 0.2f;
        sep.durationY = 0f;
        assertTrue(LayoutAnim.validate(Collections.singletonList(clip("分开", sep))).contains("时长"));

        // 同步冲突：同一同步组内两步都修改平移通道
        LayoutAnim.Step first = step(LayoutAnim.Type.MOVE);
        LayoutAnim.Step second = step(LayoutAnim.Type.ALPHA);
        second.parallel = true;
        LayoutAnim.Step third = step(LayoutAnim.Type.MOVE);
        third.parallel = true;
        LayoutAnim.Clip conflict = new LayoutAnim.Clip("冲突");
        conflict.steps.addAll(Arrays.asList(first, second, third));
        assertTrue(LayoutAnim.validate(Collections.singletonList(conflict)).contains("同一属性"));

        // 分开平移的 X 通道被另一步的整平移同步修改也算冲突
        LayoutAnim.Step onlyX = step(LayoutAnim.Type.MOVE);
        onlyX.separate = true;
        LayoutAnim.Step both = step(LayoutAnim.Type.MOVE);
        both.parallel = true;
        LayoutAnim.Clip conflict2 = new LayoutAnim.Clip("冲突2");
        conflict2.steps.addAll(Arrays.asList(onlyX, both));
        assertTrue(LayoutAnim.validate(Collections.singletonList(conflict2)).contains("同一属性"));

        // 不同通道同步合法：平移 + 缩放 + 旋转 + 透明度（各自不冲突）
        LayoutAnim.Step m = step(LayoutAnim.Type.MOVE);
        LayoutAnim.Step s = step(LayoutAnim.Type.SCALE);
        s.parallel = true;
        s.x = 1.5f;
        s.y = 1.5f;
        LayoutAnim.Step r = step(LayoutAnim.Type.ROTATE);
        r.parallel = true;
        LayoutAnim.Step al = step(LayoutAnim.Type.ALPHA);
        al.parallel = true;
        LayoutAnim.Clip ok = new LayoutAnim.Clip("同时");
        ok.steps.addAll(Arrays.asList(m, s, r, al));
        assertNull(LayoutAnim.validate(Collections.singletonList(ok)));
    }

    private static LayoutAnim.Clip clip(String name, LayoutAnim.Step step) {
        LayoutAnim.Clip c = new LayoutAnim.Clip(name);
        c.steps.add(step);
        return c;
    }

    @Test
    public void generatesSequenceParallelAndSingleActionCode() {
        LayoutAnim.Initial init = new LayoutAnim.Initial(0, 0, 1, 1, 0, 1);

        LayoutAnim.Clip clip = new LayoutAnim.Clip("出场");
        LayoutAnim.Step move = step(LayoutAnim.Type.MOVE);
        move.mode = LayoutAnim.Mode.TO;
        move.x = 100;
        move.y = 200;
        move.durationX = 0.4f;
        move.interpolation = "sineOut";

        LayoutAnim.Step alpha = step(LayoutAnim.Type.ALPHA);
        alpha.x = 0;
        alpha.durationX = 0.4f;
        alpha.parallel = true;
        alpha.interpolation = "sineOut";

        LayoutAnim.Step scale = step(LayoutAnim.Type.SCALE);
        scale.x = 1.5f;
        scale.y = 2f;
        scale.durationX = 0.25f;
        scale.interpolation = "pow2Out";

        LayoutAnim.Step rotate = step(LayoutAnim.Type.ROTATE);
        rotate.mode = LayoutAnim.Mode.BY;
        rotate.x = 45;
        rotate.durationX = 0.2f;
        rotate.interpolation = "linear";

        clip.steps.addAll(Arrays.asList(move, alpha, scale, rotate));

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
        // 同步步骤应包进 parallel，后续步骤包进 sequence 的下一项
        assertTrue(code.indexOf("Actions.sequence(") < code.indexOf("Actions.parallel("));
        assertTrue(code.indexOf("Actions.moveTo(") < code.indexOf("Actions.alpha("));

        LayoutAnim.Clip one = new LayoutAnim.Clip("单步");
        LayoutAnim.Step only = step(LayoutAnim.Type.MOVE);
        only.mode = LayoutAnim.Mode.BY;
        only.x = 10;
        only.y = 20;
        only.durationX = 0.5f;
        one.steps.add(only);
        String single = LayoutAnim.code(Collections.singletonList(one), "n", init);
        assertFalse(single.contains("Actions.sequence("));
        assertTrue(single.contains("target.addAction(Actions.moveBy(10f, 20f, 0.5f, Interpolation.sineOut));"));

        // 多个方案各生成一个方法，方法名带序号避免冲突
        String two = LayoutAnim.code(Arrays.asList(one, clip), "节点-A", init);
        assertTrue(two.contains("play_节点_A_1"));
        assertTrue(two.contains("play_节点_A_2"));
        assertTrue(LayoutAnim.code(Collections.<LayoutAnim.Clip>emptyList(), "n", init).startsWith("// 尚未配置"));
    }

    @Test
    public void separateAxesUseSimulatedStateAndRelativeActions() {
        LayoutAnim.Initial init = new LayoutAnim.Initial(10, 20, 1, 2, 0, 1);
        LayoutAnim.Clip clip = new LayoutAnim.Clip("分开");

        LayoutAnim.Step move = step(LayoutAnim.Type.MOVE);
        move.mode = LayoutAnim.Mode.TO;
        move.separate = true;
        move.x = 110;
        move.y = 40;
        move.durationX = 0.2f;
        move.durationY = 0.4f;
        move.interpolation = "linear";

        LayoutAnim.Step move2 = step(LayoutAnim.Type.MOVE);
        move2.mode = LayoutAnim.Mode.BY;
        move2.separate = true;
        move2.x = -10;
        move2.y = 5;
        move2.durationX = 0.1f;
        move2.durationY = 0.1f;
        move2.interpolation = "linear";

        LayoutAnim.Step scale = step(LayoutAnim.Type.SCALE);
        scale.separate = true;
        scale.x = 2;
        scale.y = 1;
        scale.durationX = 0.3f;
        scale.durationY = 0.6f;
        scale.interpolation = "linear";

        clip.steps.addAll(Arrays.asList(move, move2, scale));
        String code = LayoutAnim.code(Collections.singletonList(clip), "panel", init);
        // 第一步：TO 目标换算为相对当前 (10,20) 的 moveBy，X/Y 各自时长
        assertTrue(code.contains("Actions.moveBy(100f, 0f, 0.2f, Interpolation.linear)"));
        assertTrue(code.contains("Actions.moveBy(0f, 20f, 0.4f, Interpolation.linear)"));
        // 第二步起点已变为 (110,40)：BY 偏移按组起始姿态换算（直接位移量）
        assertTrue(code.contains("Actions.moveBy(-10f, 0f, 0.1f, Interpolation.linear)"));
        assertTrue(code.contains("Actions.moveBy(0f, 5f, 0.1f, Interpolation.linear)"));
        // 缩放：X 1 -> 2 增量 1；Y 2 -> 1 增量 -0.5
        assertTrue(code.contains("Actions.scaleBy(1f, 0f, 0.3f, Interpolation.linear)"));
        assertTrue(code.contains("Actions.scaleBy(0f, -0.5f, 0.6f, Interpolation.linear)"));
        // 每个分开设置的步骤自身形成 parallel 组，整体按顺序 sequence
        assertTrue(code.contains("Actions.sequence("));
        assertTrue(code.contains("Actions.parallel("));
        assertEquals(1.1f, LayoutAnim.duration(clip), 0.001f);
    }

    @Test
    public void stateAfterSimulatesSequentialAndParallelGroups() {
        LayoutAnim.Initial init = new LayoutAnim.Initial(0, 0, 1, 1, 0, 1);
        LayoutAnim.Clip clip = new LayoutAnim.Clip("推演");

        LayoutAnim.Step move = step(LayoutAnim.Type.MOVE);
        move.mode = LayoutAnim.Mode.BY;
        move.x = 50;
        move.y = 30;
        move.durationX = 0.2f;

        LayoutAnim.Step fade = step(LayoutAnim.Type.ALPHA);
        fade.x = 0.5f;
        fade.durationX = 0.2f;
        fade.parallel = true;

        LayoutAnim.Step to = step(LayoutAnim.Type.MOVE);
        to.mode = LayoutAnim.Mode.TO;
        to.x = 200;
        to.y = 100;
        to.durationX = 0.3f;

        LayoutAnim.Step scale = step(LayoutAnim.Type.SCALE);
        scale.x = 2;
        scale.y = 3;
        scale.durationX = 0.3f;
        scale.parallel = true;

        LayoutAnim.Step spin = step(LayoutAnim.Type.ROTATE);
        spin.mode = LayoutAnim.Mode.BY;
        spin.x = 90;
        spin.durationX = 0.1f;

        clip.steps.addAll(Arrays.asList(move, fade, to, scale, spin));
        LayoutAnim.State end = LayoutAnim.stateAfter(clip, init);
        assertEquals(200f, end.x, 1e-4f);
        assertEquals(100f, end.y, 1e-4f);
        assertEquals(0.5f, end.alpha, 1e-4f);
        assertEquals(2f, end.scaleX, 1e-4f);
        assertEquals(3f, end.scaleY, 1e-4f);
        assertEquals(90f, end.rotation, 1e-4f);
        // 同步组 0.2 + 同步组 0.3 + 顺序 0.1
        assertEquals(0.6f, LayoutAnim.duration(clip), 1e-4f);

        // 分开设置的平移同时改两个轴
        LayoutAnim.Clip sep = new LayoutAnim.Clip("分轴");
        LayoutAnim.Step s = step(LayoutAnim.Type.MOVE);
        s.mode = LayoutAnim.Mode.TO;
        s.separate = true;
        s.x = 40;
        s.y = -5;
        sep.steps.add(s);
        LayoutAnim.State sepEnd = LayoutAnim.stateAfter(sep, init);
        assertEquals(40f, sepEnd.x, 1e-4f);
        assertEquals(-5f, sepEnd.y, 1e-4f);
    }

    @Test
    public void applyWritesNodeJsonWithUndoRedoAndSurvivesSave() throws Exception {
        LayoutDocument doc = LayoutDocument.blank();
        History history = new History();
        LayoutAnim.Clip clip = new LayoutAnim.Clip("出场");
        LayoutAnim.Step move = step(LayoutAnim.Type.MOVE);
        move.x = 100;
        clip.steps.add(move);
        List<LayoutAnim.Clip> clips = Collections.singletonList(clip);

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
            assertTrue(saved.contains("\"Name\""));
            LayoutDocument reloaded = LayoutDocument.read(target);
            assertEquals(1, LayoutAnim.read(reloaded.root.data).size());
            assertEquals(100f, LayoutAnim.read(reloaded.root.data).get(0).steps.get(0).x, 1e-4f);
        } finally {
            try (java.util.stream.Stream<Path> paths = Files.walk(dir)) {
                paths.sorted(java.util.Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
            }
        }

        // 清空方案：移除字段，撤销可恢复
        history = new History();
        LayoutAnim.apply(doc.root, history, Arrays.asList(clip));
        assertTrue(LayoutAnim.apply(doc.root, history, Collections.<LayoutAnim.Clip>emptyList()));
        assertNull(doc.root.data.get(LayoutAnim.KEY));
        history.step(false);
        assertNotNull(doc.root.data.get(LayoutAnim.KEY));
    }
}
