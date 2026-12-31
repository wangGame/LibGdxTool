package com.kw.gdx.layout.core;
import com.kw.gdx.layout.core.History;
import com.kw.gdx.layout.core.LayoutDocument.Node;
import com.kw.gdx.layout.core.Pose;


import com.badlogic.gdx.math.Interpolation;
import com.badlogic.gdx.scenes.scene2d.Action;
import com.badlogic.gdx.scenes.scene2d.actions.Actions;
import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.badlogic.gdx.utils.JsonWriter.OutputType;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * 节点动画配置：树形时间线数据模型、JSON 读写、校验与 libGDX Action Java 代码生成。
 * <p>
 * 每个节点把动画方案保存在自身 JSON 的 {@code LayoutAnimations} 字段中：
 * <pre>
 * "LayoutAnimations": {
 *   "Version": 2,
 *   "Clips": [
 *     {"Name": "出场", "Tree": {"Type": "sequence", "Children": [
 *       {"Type": "move", "Mode": "by", "X": 120, "Y": 0, "Duration": 0.3, "Interpolation": "sineOut"},
 *       {"Type": "parallel", "Children": [
 *         {"Type": "delay", "Duration": 0.2},
 *         {"Type": "alpha", "Alpha": 1, "Duration": 0.3, "Interpolation": "sineOut"}
 *       ]}
 *     ]}}
 *   ]
 * }
 * </pre>
 * 树节点分三种：{@code sequence}（线性执行，子项从上到下依次播放）、{@code parallel}
 * （并行执行，子项同时开始，整体以最久的一项结束）以及步骤叶子（平移 / 缩放 / 旋转 /
 * 透明度 / 延迟）。线性分组内放「延迟」即可实现「延迟 N 秒后继续」，并行分组内的线性
 * 子分组可让某个分支延后开始。旧版 {@code Steps} + {@code Parallel} 数据读取时自动转为树。
 * 平移 / 缩放可开启 {@code Separate} 把 X、Y 分成两个独立动作（各自数值、时长与缓动曲线）
 * 并同步执行；Y 未单独设置曲线时跟随 X（JSON 仅在单独设置时写出 {@code InterpolationY}）。
 * 生成的 Java 代码以节点的初始姿态（位置、缩放、旋转、透明度）换算相对量，可直接粘贴使用。
 */
public final class LayoutAnim {
    public static final String KEY = "LayoutAnimations";
    public static final int VERSION = 2;
    public static final String DEFAULT_INTERPOLATION = "sineOut";
    public static final String[] INTERPOLATIONS = {
            "linear", "fade", "smooth", "sineOut", "sineInOut",
            "pow2Out", "pow2In", "pow3Out", "swingOut", "bounceOut"
    };
    public static final String[] INTERPOLATION_LABELS = {
            "线性 linear", "淡入淡出 fade", "平滑 smooth", "缓出 sineOut", "缓入缓出 sineInOut",
            "缓出 pow2Out", "缓入 pow2In", "缓出 pow3Out", "回摆 swingOut", "弹跳 bounceOut"
    };

    private LayoutAnim() {
    }

    public enum Type {
        MOVE("平移"), SCALE("缩放"), ROTATE("旋转"), ALPHA("透明度"), DELAY("延迟");

        public final String label;

        Type(String label) {
            this.label = label;
        }

        public static Type from(String value) {
            if (value != null) {
                String v = value.trim().toLowerCase(Locale.ROOT);
                for (Type t : values())
                    if (t.name().toLowerCase(Locale.ROOT).equals(v) || t.label.equals(value.trim())) return t;
            }
            return MOVE;
        }
    }

    public enum Mode {
        TO("到目标值"), BY("相对变化");

        public final String label;

        Mode(String label) {
            this.label = label;
        }

        public static Mode from(String value) {
            if (value != null) {
                String v = value.trim().toLowerCase(Locale.ROOT);
                if ("by".equals(v) || "相对".equals(value.trim()) || "相对变化".equals(value.trim())) return BY;
            }
            return TO;
        }
    }

    /** 一个动画步骤（树叶子）；字段含义随 {@link #type} 变化。 */
    public static final class Step {
        public Type type = Type.MOVE;
        public Mode mode = Mode.TO;
        /** 平移 / 缩放时 X、Y 分开设置并同步执行。 */
        public boolean separate;
        /**
         * 平移：X / Y 目标值或偏移；缩放：目标倍率 X / Y；
         * 旋转：角度；透明度：0–1 目标值；延迟：仅使用时长（秒）。
         */
        public float x, y;
        public float durationX = .3f, durationY = .3f;
        public String interpolation = DEFAULT_INTERPOLATION;
        /** 平移 / 缩放分开设置时 Y 轴单独使用的缓动；null 表示跟随 X（{@link #interpolation}）。 */
        public String interpolationY;

        public Step() {
        }

        public Step(Type type) {
            this.type = type;
        }

        public boolean supportsSeparate() {
            return type == Type.MOVE || type == Type.SCALE;
        }

        public boolean supportsMode() {
            return type == Type.MOVE || type == Type.ROTATE;
        }

        public float duration() {
            return supportsSeparate() && separate ? Math.max(durationX, durationY) : durationX;
        }

        /** 实际作用于 Y 轴的缓动曲线：分开设置时可与 X 不同，未单独指定时跟随 X。 */
        public String curveY() {
            return interpolationY == null ? interpolation : validInterpolation(interpolationY);
        }

        /** 同步冲突检测用的通道位：平移 X/Y、缩放 X/Y、旋转、透明度；延迟不修改属性。 */
        public int channels() {
            switch (type) {
                case MOVE:
                    return separate ? 1 : 3;
                case SCALE:
                    return separate ? 4 : 12;
                case ROTATE:
                    return 16;
                case DELAY:
                    return 0;
                default:
                    return 32;
            }
        }

        public Step copy() {
            Step s = new Step(type);
            s.mode = mode;
            s.separate = separate;
            s.x = x;
            s.y = y;
            s.durationX = durationX;
            s.durationY = durationY;
            s.interpolation = interpolation;
            s.interpolationY = interpolationY;
            return s;
        }
    }

    /** 动画树节点：线性分组、并行分组或步骤叶子。 */
    public static final class AnimNode {
        public enum Kind {
            SEQUENCE("线性执行"), PARALLEL("并行执行"), STEP("步骤");

            public final String label;

            Kind(String label) {
                this.label = label;
            }
        }

        public final Kind kind;
        /** 仅 {@link Kind#STEP} 时非空。 */
        public final Step step;
        /** 仅分组（{@link Kind#SEQUENCE} / {@link Kind#PARALLEL}）时非空。 */
        public final List<AnimNode> children;

        private AnimNode(Kind kind, Step step, List<AnimNode> children) {
            this.kind = kind;
            this.step = step;
            this.children = children;
        }

        public static AnimNode sequence() {
            return new AnimNode(Kind.SEQUENCE, null, new ArrayList<>());
        }

        public static AnimNode sequence(AnimNode... children) {
            AnimNode n = sequence();
            if (children != null) for (AnimNode c : children) if (c != null) n.children.add(c);
            return n;
        }

        public static AnimNode parallel() {
            return new AnimNode(Kind.PARALLEL, null, new ArrayList<>());
        }

        public static AnimNode parallel(AnimNode... children) {
            AnimNode n = parallel();
            if (children != null) for (AnimNode c : children) if (c != null) n.children.add(c);
            return n;
        }

        public static AnimNode leaf(Step step) {
            if (step == null) throw new IllegalArgumentException("步骤不能为空");
            return new AnimNode(Kind.STEP, step, null);
        }

        public boolean isStep() {
            return kind == Kind.STEP;
        }

        public boolean isGroup() {
            return kind != Kind.STEP;
        }

        public AnimNode copy() {
            if (isStep()) return new AnimNode(Kind.STEP, step.copy(), null);
            AnimNode n = new AnimNode(kind, null, new ArrayList<>());
            for (AnimNode c : children) n.children.add(c.copy());
            return n;
        }
    }

    /** 一组动画方案（一个可触发的动作序列），根节点可按线性或并行执行。 */
    public static final class Clip {
        public String name;
        public AnimNode root = AnimNode.sequence();

        public Clip(String name) {
            this.name = name;
        }

        public Clip copy() {
            Clip c = new Clip(name);
            c.root = root.copy();
            return c;
        }
    }

    /** 节点初始姿态，用于把「到目标值 / 相对值」换算成代码里的精确 Action 参数。 */
    public static final class Initial {
        public float x, y, scaleX = 1, scaleY = 1, rotation, alpha = 1;

        public Initial() {
        }

        public Initial(float x, float y, float scaleX, float scaleY, float rotation, float alpha) {
            this.x = x;
            this.y = y;
            this.scaleX = scaleX;
            this.scaleY = scaleY;
            this.rotation = rotation;
            this.alpha = alpha;
        }

        public Initial(Pose p) {
            x = p.x;
            y = p.y;
            scaleX = p.sx;
            scaleY = p.sy;
            rotation = p.rotation;
            alpha = 1f;
            try {
                if (p.rgba != null && p.rgba.length() == 8)
                    alpha = Integer.parseInt(p.rgba.substring(6), 16) / 255f;
            } catch (NumberFormatException ignored) {
                alpha = 1f;
            }
        }

        public Initial copy() {
            return new Initial(x, y, scaleX, scaleY, rotation, alpha);
        }
    }

    /** 代码生成时的虚拟姿态。 */
    public static final class State {
        public float x, y, scaleX, scaleY, rotation, alpha;

        public State(Initial i) {
            x = i.x;
            y = i.y;
            scaleX = i.scaleX;
            scaleY = i.scaleY;
            rotation = i.rotation;
            alpha = i.alpha;
        }

        public State copy() {
            return new State(new Initial(x, y, scaleX, scaleY, rotation, alpha));
        }
    }

    // ───────────────────────────── 树辅助 ─────────────────────────────

    public static AnimNode parentOf(AnimNode root, AnimNode target) {
        if (root == null || target == null || root == target || root.isStep()) return null;
        for (AnimNode c : root.children) {
            if (c == target) return root;
            AnimNode p = parentOf(c, target);
            if (p != null) return p;
        }
        return null;
    }

    public static int leaves(AnimNode node) {
        if (node == null) return 0;
        if (node.isStep()) return 1;
        int n = 0;
        for (AnimNode c : node.children) n += leaves(c);
        return n;
    }

    /** 分组子树会修改的属性通道并集。 */
    public static int channels(AnimNode node) {
        if (node == null) return 0;
        if (node.isStep()) return node.step.channels();
        int mask = 0;
        for (AnimNode c : node.children) mask |= channels(c);
        return mask;
    }

    private static String validInterpolation(String value) {
        if (curvePoints(value) != null) return value;
        if (value != null) for (String s : INTERPOLATIONS) if (s.equals(value)) return s;
        return DEFAULT_INTERPOLATION;
    }

    public static float[] curvePoints(String value) {
        if (value == null || !value.startsWith("bezier:")) return null;
        String[] parts = value.substring(7).split(",", -1);
        if (parts.length != 4) return null;
        float[] points = new float[4];
        try {
            for (int i = 0; i < points.length; i++) {
                points[i] = Float.parseFloat(parts[i]);
                if (!Float.isFinite(points[i]) || points[i] < 0 || points[i] > 1) return null;
            }
        } catch (NumberFormatException invalid) {
            return null;
        }
        return points;
    }

    private static String interpolationCode(String value) {
        float[] p = curvePoints(value);
        if (p == null) return "Interpolation." + ("sineInOut".equals(value) ? "sine" : validInterpolation(value));
        return "new com.kw.gdx.besier.BseInterpolation(" + plain(p[0]) + "f, " + plain(p[1])
                + "f, " + plain(p[2]) + "f, " + plain(p[3]) + "f)";
    }

    private static JsonValue num(float v) {
        if (!Float.isFinite(v)) v = 0f;
        return new JsonValue(Double.parseDouble(Float.toString(v)));
    }

    // ───────────────────────────── JSON 读写 ─────────────────────────────

    public static List<Clip> read(JsonValue nodeData) {
        List<Clip> clips = new ArrayList<>();
        JsonValue root = nodeData == null ? null : nodeData.get(KEY);
        if (root == null) return clips;
        JsonValue list = root.isArray() ? root : root.get("Clips");
        if (list == null) return clips;
        for (JsonValue item : list) {
            Clip clip = new Clip(item.getString("Name", "动画"));
            JsonValue tree = item.get("Tree");
            if (tree != null) {
                AnimNode parsed = readNode(tree);
                if (parsed != null) {
                    if (parsed.isGroup()) clip.root = parsed;
                    else clip.root.children.add(parsed);
                }
            } else {
                JsonValue steps = item.get("Steps");
                if (steps != null) readLegacySteps(steps, clip.root);
            }
            clips.add(clip);
        }
        return clips;
    }

    /** 旧版扁平 Steps：非 Parallel 步骤另起一组，紧随其后的 Parallel 步骤并入同一并行分组。 */
    private static void readLegacySteps(JsonValue steps, AnimNode root) {
        int i = 0;
        for (JsonValue value : steps) {
            Step s = readStep(value);
            boolean parallel = i > 0 && value.getBoolean("Parallel", false);
            if (parallel && !root.children.isEmpty()) {
                AnimNode last = root.children.get(root.children.size() - 1);
                if (last.kind == AnimNode.Kind.PARALLEL) {
                    last.children.add(AnimNode.leaf(s));
                } else {
                    AnimNode group = AnimNode.parallel();
                    root.children.set(root.children.size() - 1, group);
                    group.children.add(last);
                    group.children.add(AnimNode.leaf(s));
                }
            } else {
                root.children.add(AnimNode.leaf(s));
            }
            i++;
        }
    }

    private static AnimNode readNode(JsonValue value) {
        if (value == null) return null;
        String raw = value.getString("Type", "").trim();
        String type = raw.toLowerCase(Locale.ROOT);
        if ("sequence".equals(type) || "seq".equals(type) || "linear".equals(type) || "线性".equals(raw)) {
            AnimNode node = AnimNode.sequence();
            readChildren(value, node);
            return node;
        }
        if ("parallel".equals(type) || "par".equals(type) || "并行".equals(raw)) {
            AnimNode node = AnimNode.parallel();
            readChildren(value, node);
            return node;
        }
        return AnimNode.leaf(readStep(value));
    }

    private static void readChildren(JsonValue value, AnimNode node) {
        JsonValue children = value.get("Children");
        if (children == null) children = value.get("Nodes");
        if (children != null) for (JsonValue child : children) {
            AnimNode parsed = readNode(child);
            if (parsed != null) node.children.add(parsed);
        }
    }

    private static Step readStep(JsonValue value) {
        Type type = Type.from(value.getString("Type", "move"));
        Step s = new Step(type);
        s.separate = (type == Type.MOVE || type == Type.SCALE) && value.getBoolean("Separate", false);
        s.mode = type == Type.MOVE || type == Type.ROTATE ? Mode.from(value.getString("Mode", "to")) : Mode.TO;
        float fallback = type == Type.DELAY ? .5f : .3f;
        float duration = value.has("Duration") ? value.getFloat("Duration", fallback) : value.getFloat("DurationX", fallback);
        s.durationX = duration;
        s.durationY = s.separate ? value.getFloat("DurationY", duration) : duration;
        switch (type) {
            case MOVE:
            case SCALE:
                s.x = value.getFloat("X", 0);
                s.y = value.getFloat("Y", 0);
                break;
            case ROTATE:
                s.x = value.getFloat("Angle", value.getFloat("X", 0));
                break;
            case DELAY:
                s.x = 0f;
                s.y = 0f;
                break;
            default:
                s.x = value.getFloat("Alpha", value.getFloat("X", 1));
                break;
        }
        s.interpolation = type == Type.DELAY ? DEFAULT_INTERPOLATION
                : validInterpolation(value.getString("Interpolation", DEFAULT_INTERPOLATION));
        s.interpolationY = type != Type.DELAY && s.supportsSeparate() && s.separate && value.has("InterpolationY")
                ? validInterpolation(value.getString("InterpolationY", s.interpolation)) : null;
        return s;
    }

    /** 生成写入节点 JSON 的值；没有任何方案时返回 null（调用方移除该字段）。 */
    public static JsonValue write(List<Clip> clips) {
        if (clips == null || clips.isEmpty()) return null;
        JsonValue root = new JsonValue(JsonValue.ValueType.object);
        root.addChild("Version", new JsonValue(VERSION));
        JsonValue list = new JsonValue(JsonValue.ValueType.array);
        for (Clip clip : clips) {
            JsonValue c = new JsonValue(JsonValue.ValueType.object);
            c.addChild("Name", new JsonValue(clip.name == null ? "" : clip.name.trim()));
            c.addChild("Tree", writeNode(clip.root));
            list.addChild(c);
        }
        root.addChild("Clips", list);
        return root;
    }

    private static JsonValue writeNode(AnimNode node) {
        if (node.isStep()) return writeStep(node.step);
        JsonValue v = new JsonValue(JsonValue.ValueType.object);
        v.addChild("Type", new JsonValue(node.kind == AnimNode.Kind.SEQUENCE ? "sequence" : "parallel"));
        JsonValue children = new JsonValue(JsonValue.ValueType.array);
        for (AnimNode child : node.children) children.addChild(writeNode(child));
        v.addChild("Children", children);
        return v;
    }

    private static JsonValue writeStep(Step s) {
        JsonValue v = new JsonValue(JsonValue.ValueType.object);
        v.addChild("Type", new JsonValue(s.type.name().toLowerCase(Locale.ROOT)));
        if (s.type == Type.MOVE || s.type == Type.ROTATE)
            v.addChild("Mode", new JsonValue(s.mode == Mode.BY ? "by" : "to"));
        if (s.supportsSeparate() && s.separate) v.addChild("Separate", new JsonValue(true));
        switch (s.type) {
            case MOVE:
            case SCALE:
                v.addChild("X", num(s.x));
                v.addChild("Y", num(s.y));
                break;
            case ROTATE:
                v.addChild("Angle", num(s.x));
                break;
            case DELAY:
                break;
            default:
                v.addChild("Alpha", num(s.x));
                break;
        }
        if (s.supportsSeparate() && s.separate) {
            v.addChild("DurationX", num(s.durationX));
            v.addChild("DurationY", num(s.durationY));
        } else {
            v.addChild("Duration", num(s.durationX));
        }
        if (s.type != Type.DELAY) {
            v.addChild("Interpolation", new JsonValue(validInterpolation(s.interpolation)));
            if (s.supportsSeparate() && s.separate && s.interpolationY != null)
                v.addChild("InterpolationY", new JsonValue(validInterpolation(s.interpolationY)));
        }
        return v;
    }

    // ───────────────────────────── 校验 ─────────────────────────────

    /** 校验全部方案；返回可读错误信息，全部合法返回 null（允许空列表 = 清空动画）。 */
    public static String validate(List<Clip> clips) {
        if (clips == null || clips.isEmpty()) return null;
        Set<String> names = new LinkedHashSet<>();
        for (Clip clip : clips) {
            String name = clip.name == null ? "" : clip.name.trim();
            if (name.isEmpty()) return "动画方案名称不能为空";
            if (!names.add(name)) return "动画方案名称重复：" + name;
            if (leaves(clip.root) == 0) return "动画方案「" + name + "」至少需要一个步骤，或删除该方案";
            String error = validateNode(clip.root, "方案「" + name + "」");
            if (error != null) return error;
        }
        return null;
    }

    private static String validateNode(AnimNode node, String where) {
        if (node.isStep()) {
            Step s = node.step;
            String at = where + "「" + s.type.label + "」：";
            if (!Float.isFinite(s.durationX) || s.durationX <= 0
                    || (s.supportsSeparate() && s.separate && (!Float.isFinite(s.durationY) || s.durationY <= 0)))
                return at + "时长必须大于 0";
            if (!Float.isFinite(s.x) || !Float.isFinite(s.y)) return at + "数值无效";
            switch (s.type) {
                case SCALE:
                    if (!(s.x > 0) || !(s.y > 0)) return at + "缩放倍率必须大于 0";
                    break;
                case ALPHA:
                    if (s.x < 0 || s.x > 1) return at + "透明度需在 0% 至 100% 之间";
                    break;
                default:
                    break;
            }
            if (s.type != Type.DELAY && !Objects.equals(validInterpolation(s.interpolation), s.interpolation))
                return at + "缓动类型无效";
            if (s.supportsSeparate() && s.separate && s.interpolationY != null
                    && !Objects.equals(validInterpolation(s.interpolationY), s.interpolationY))
                return at + "Y 缓动类型无效";
            return null;
        }
        if (node.children.isEmpty()) return where + "存在空的分组，请添加步骤或删除该分组";
        if (node.kind == AnimNode.Kind.PARALLEL) {
            int mask = 0;
            for (AnimNode child : node.children) {
                int m = channels(child);
                if ((mask & m) != 0)
                    return where + "的并行步骤同时修改了同一属性，请拆成先后步骤或改用线性分组";
                mask |= m;
            }
        }
        for (int i = 0; i < node.children.size(); i++) {
            String error = validateNode(node.children.get(i), where + "第 " + (i + 1) + " 项");
            if (error != null) return error;
        }
        return null;
    }

    /** 方案总时长（秒）：线性求和，并行取最大值，延迟计自身时长。 */
    public static float duration(Clip clip) {
        return clip == null ? 0f : duration(clip.root);
    }

    public static float duration(AnimNode node) {
        if (node == null) return 0f;
        if (node.isStep()) return node.step.duration();
        if (node.kind == AnimNode.Kind.SEQUENCE) {
            float total = 0f;
            for (AnimNode c : node.children) total += duration(c);
            return total;
        }
        float max = 0f;
        for (AnimNode c : node.children) max = Math.max(max, duration(c));
        return max;
    }

    // ───────────────────────────── 写入节点并接入撤销 ─────────────────────────────

    /**
     * 把方案写入节点 JSON 的 {@code LayoutAnimations} 字段并记入撤销栈；
     * 无变化返回 false。
     */
    public static boolean apply(Node node, History history, List<Clip> clips) {
        if (node == null || history == null) return false;
        JsonValue root = write(clips);
        String before = snapshot(node);
        String after = root == null ? null : root.toJson(OutputType.json);
        if (Objects.equals(before, after)) return false;
        Runnable redo = () -> put(node, after);
        Runnable undo = () -> put(node, before);
        redo.run();
        history.record(node, false, undo, redo);
        return true;
    }

    public static String snapshot(Node node) {
        JsonValue value = node == null ? null : node.data.get(KEY);
        return value == null ? null : value.toJson(OutputType.json);
    }

    private static void put(Node node, String json) {
        node.data.remove(KEY);
        if (json != null) node.data.addChild(KEY, new JsonReader().parse(json));
    }

    // ───────────────────────────── 数值与摘要 ─────────────────────────────

    public static String plain(float value) {
        if (!Float.isFinite(value)) return "0";
        if (value == 0f) return "0";
        return new BigDecimal(Float.toString(value)).stripTrailingZeros().toPlainString();
    }

    public static String seconds(float value) {
        return new BigDecimal(Float.toString(Math.max(0f, value)))
                .setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }

    private static String sign(float v) {
        float n = v == 0f ? 0f : v;
        return (n > 0 ? "+" : "") + plain(n);
    }

    /** 步骤叶子的摘要文字。 */
    public static String summary(Step s) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder();
        if (s.type == Type.DELAY) return "延迟 " + plain(s.durationX) + "s";
        boolean separate = s.supportsSeparate() && s.separate;
        switch (s.type) {
            case MOVE:
                if (separate) {
                    b.append("平移 X ").append(s.mode == Mode.TO ? "→ " + plain(s.x) : sign(s.x))
                            .append(" / ").append(plain(s.durationX)).append("s · ").append(s.interpolation)
                            .append(" · Y ").append(s.mode == Mode.TO ? "→ " + plain(s.y) : sign(s.y))
                            .append(" / ").append(plain(s.durationY)).append("s · ").append(s.curveY());
                } else {
                    b.append("平移 ").append(s.mode == Mode.TO
                                    ? "→ (" + plain(s.x) + ", " + plain(s.y) + ")"
                                    : sign(s.x) + " / " + sign(s.y))
                            .append(" · ").append(plain(s.durationX)).append("s");
                }
                break;
            case SCALE:
                if (separate) {
                    b.append("缩放 X → ").append(plain(s.x)).append(" / ").append(plain(s.durationX))
                            .append("s · ").append(s.interpolation)
                            .append(" · Y → ").append(plain(s.y)).append(" / ").append(plain(s.durationY))
                            .append("s · ").append(s.curveY());
                } else {
                    b.append("缩放 → (").append(plain(s.x)).append(", ").append(plain(s.y)).append(") · ")
                            .append(plain(s.durationX)).append("s");
                }
                break;
            case ROTATE:
                b.append("旋转 ").append(s.mode == Mode.TO ? "→ " + plain(s.x) : sign(s.x)).append("° · ")
                        .append(plain(s.durationX)).append("s");
                break;
            default:
                b.append("透明度 → ").append(plain(s.x * 100f)).append("% · ")
                        .append(plain(s.durationX)).append("s");
                break;
        }
        if (!separate) b.append(" · ").append(s.interpolation);
        return b.toString();
    }

    /** 树节点摘要：分组显示类型，叶子显示步骤摘要。 */
    public static String summary(AnimNode node) {
        if (node == null) return "";
        if (node.isStep()) return summary(node.step);
        StringBuilder b = new StringBuilder(node.kind.label);
        b.append(" · ").append(leaves(node)).append(" 步 · ").append(seconds(duration(node))).append("s");
        return b.toString();
    }

    // ───────────────────────────── 姿态推演 ─────────────────────────────

    /** 预览用：按当前方案推演结束姿态（新增步骤默认取该姿态，避免一开始就跳变）。 */
    public static State stateAfter(Clip clip, Initial initial) {
        State state = new State(initial == null ? new Initial() : initial);
        if (clip == null) return state;
        return advance(clip.root, state);
    }

    private static State advance(AnimNode node, State start) {
        if (node.isStep()) {
            State combined = start.copy();
            stepState(node.step, start, combined);
            return combined;
        }
        if (node.kind == AnimNode.Kind.SEQUENCE) {
            State state = start.copy();
            for (AnimNode child : node.children) state = advance(child, state);
            return state;
        }
        State merged = start.copy();
        for (AnimNode child : node.children) {
            State branch = advance(child, start);
            merged = merge(merged, branch, channels(child));
        }
        return merged;
    }

    private static State merge(State base, State branch, int mask) {
        State out = base.copy();
        if ((mask & 1) != 0) out.x = branch.x;
        if ((mask & 2) != 0) out.y = branch.y;
        if ((mask & 4) != 0) out.scaleX = branch.scaleX;
        if ((mask & 8) != 0) out.scaleY = branch.scaleY;
        if ((mask & 16) != 0) out.rotation = branch.rotation;
        if ((mask & 32) != 0) out.alpha = branch.alpha;
        return out;
    }

    private static void stepState(Step s, State start, State combined) {
        switch (s.type) {
            case MOVE:
                if (s.separate) {
                    combined.x = s.mode == Mode.TO ? s.x : start.x + s.x;
                    combined.y = s.mode == Mode.TO ? s.y : start.y + s.y;
                } else if (s.mode == Mode.TO) {
                    combined.x = s.x;
                    combined.y = s.y;
                } else {
                    combined.x = start.x + s.x;
                    combined.y = start.y + s.y;
                }
                break;
            case SCALE:
                combined.scaleX = s.x;
                combined.scaleY = s.y;
                break;
            case ROTATE:
                combined.rotation = s.mode == Mode.TO ? s.x : start.rotation + s.x;
                break;
            case DELAY:
                break;
            default:
                combined.alpha = s.x;
                break;
        }
    }

    // ───────────────────────────── Java 代码生成 ─────────────────────────────

    /** 预览与 Java 输出共享动作树，包括分轴换算和并行分支的起始状态。 */
    private static final class Act {
        final String name, curve;
        final float x, y, seconds;
        final List<Act> children;

        Act(String name, float x, float y, float seconds, String curve, List<Act> children) {
            this.name = name;
            this.x = x;
            this.y = y;
            this.seconds = seconds;
            this.curve = curve;
            this.children = children;
        }

        Action create() {
            if (children != null) {
                Action[] actions = new Action[children.size()];
                for (int i = 0; i < actions.length; i++) actions[i] = children.get(i).create();
                return "parallel".equals(name) ? Actions.parallel(actions) : Actions.sequence(actions);
            }
            if ("delay".equals(name)) return Actions.delay(seconds);
            Interpolation easing = interpolation(curve);
            switch (name) {
                case "moveBy": return Actions.moveBy(x, y, seconds, easing);
                case "moveTo": return Actions.moveTo(x, y, seconds, easing);
                case "scaleBy": return Actions.scaleBy(x, y, seconds, easing);
                case "scaleTo": return Actions.scaleTo(x, y, seconds, easing);
                case "rotateBy": return Actions.rotateBy(x, seconds, easing);
                case "rotateTo": return Actions.rotateTo(x, seconds, easing);
                case "alpha": return Actions.alpha(x, seconds, easing);
                default: throw new IllegalStateException(name);
            }
        }
    }

    private static Interpolation interpolation(String value) {
        float[] p = curvePoints(value);
        if (p != null) return new com.kw.gdx.besier.BseInterpolation(p[0], p[1], p[2], p[3]);
        switch (validInterpolation(value)) {
            case "linear": return Interpolation.linear;
            case "fade": return Interpolation.fade;
            case "smooth": return Interpolation.smooth;
            case "sineInOut": return Interpolation.sine;
            case "pow2Out": return Interpolation.pow2Out;
            case "pow2In": return Interpolation.pow2In;
            case "pow3Out": return Interpolation.pow3Out;
            case "swingOut": return Interpolation.swingOut;
            case "bounceOut": return Interpolation.bounceOut;
            default: return Interpolation.sineOut;
        }
    }

    private static final class Emit {
        public final Act act;
        public final State end;
        public final int mask;

        public Emit(Act act, State end, int mask) {
            this.act = act;
            this.end = end;
            this.mask = mask;
        }
    }

    private static Act leaf(String method, float x, float y, float seconds, String curve) {
        return new Act(method, x, y, seconds, curve, null);
    }

    private static Act leaf(String method, float x, float seconds, String curve) {
        return leaf(method, x, Float.NaN, seconds, curve);
    }

    private static Act group(String name, List<Act> children) {
        return children.size() == 1 ? children.get(0) : new Act(name, 0, 0, 0, null, children);
    }

    private static String pad(int level) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < level; i++) b.append("    ");
        return b.toString();
    }

    private static String render(Act act, int indent) {
        if (act == null) return null;
        if (act.children == null) {
            if ("delay".equals(act.name)) return "Actions.delay(" + plain(act.seconds) + "f)";
            return "Actions." + (Float.isNaN(act.y) ? call(act.name, act.x, act.seconds, act.curve)
                    : call(act.name, act.x, act.y, act.seconds, act.curve));
        }
        StringBuilder b = new StringBuilder("Actions.").append(act.name).append('(');
        for (int i = 0; i < act.children.size(); i++) {
            b.append('\n').append(pad(indent + 1)).append(render(act.children.get(i), indent + 1));
            if (i + 1 < act.children.size()) b.append(',');
        }
        return b.append(')').toString();
    }

    private static String call(String method, float a, float b, float duration, String interpolation) {
        return method + "(" + plain(a) + "f, " + plain(b) + "f, " + plain(duration)
                + "f, " + interpolationCode(interpolation) + ")";
    }

    private static String call(String method, float value, float duration, String interpolation) {
        return method + "(" + plain(value) + "f, " + plain(duration)
                + "f, " + interpolationCode(interpolation) + ")";
    }

    private static List<Act> stepActions(Step s, State start, State combined) {
        List<Act> actions = new ArrayList<>(2);
        switch (s.type) {
            case MOVE:
                if (s.separate) {
                    float dx = s.mode == Mode.TO ? s.x - start.x : s.x;
                    float dy = s.mode == Mode.TO ? s.y - start.y : s.y;
                    actions.add(leaf("moveBy", dx, 0f, s.durationX, s.interpolation));
                    actions.add(leaf("moveBy", 0f, dy, s.durationY, s.curveY()));
                    combined.x = start.x + dx;
                    combined.y = start.y + dy;
                } else if (s.mode == Mode.TO) {
                    actions.add(leaf("moveTo", s.x, s.y, s.durationX, s.interpolation));
                    combined.x = s.x;
                    combined.y = s.y;
                } else {
                    actions.add(leaf("moveBy", s.x, s.y, s.durationX, s.interpolation));
                    combined.x = start.x + s.x;
                    combined.y = start.y + s.y;
                }
                break;
            case SCALE:
                if (s.separate) {
                    // Actor.scaleBy 累加两个轴的差值。
                    float ax = s.x - start.scaleX;
                    float ay = s.y - start.scaleY;
                    actions.add(leaf("scaleBy", ax, 0f, s.durationX, s.interpolation));
                    actions.add(leaf("scaleBy", 0f, ay, s.durationY, s.curveY()));
                } else {
                    actions.add(leaf("scaleTo", s.x, s.y, s.durationX, s.interpolation));
                }
                combined.scaleX = s.x;
                combined.scaleY = s.y;
                break;
            case ROTATE:
                if (s.mode == Mode.TO) {
                    actions.add(leaf("rotateTo", s.x, s.durationX, s.interpolation));
                    combined.rotation = s.x;
                } else {
                    actions.add(leaf("rotateBy", s.x, s.durationX, s.interpolation));
                    combined.rotation = start.rotation + s.x;
                }
                break;
            case DELAY:
                actions.add(leaf("delay", 0, s.durationX, null));
                break;
            default:
                actions.add(leaf("alpha", s.x, s.durationX, s.interpolation));
                combined.alpha = s.x;
                break;
        }
        return actions;
    }

    private static Emit emit(AnimNode node, State start) {
        if (node.isStep()) {
            State end = start.copy();
            List<Act> actions = stepActions(node.step, start, end);
            Act act = actions.size() == 1 ? actions.get(0) : group("parallel", actions);
            return new Emit(act, end, node.step.channels());
        }
        if (node.kind == AnimNode.Kind.SEQUENCE) {
            State state = start.copy();
            List<Act> acts = new ArrayList<>();
            int mask = 0;
            for (AnimNode child : node.children) {
                Emit e = emit(child, state);
                acts.add(e.act);
                state = e.end;
                mask |= e.mask;
            }
            return new Emit(group("sequence", acts), state, mask);
        }
        State merged = start.copy();
        List<Act> acts = new ArrayList<>();
        int mask = 0;
        for (AnimNode child : node.children) {
            Emit e = emit(child, start);
            acts.add(e.act);
            merged = merge(merged, e.end, e.mask);
            mask |= e.mask;
        }
        return new Emit(group("parallel", acts), merged, mask);
    }

    private static Act clipTree(Clip clip, Initial initial) {
        State start = new State(initial == null ? new Initial() : initial);
        return emit(clip.root, start).act;
    }

    private static String identifier(String name) {
        StringBuilder b = new StringBuilder();
        if (name != null) for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            // Java 标识符允许 Unicode 字母，中文节点名可直接保留
            if (Character.isLetterOrDigit(c) || c == '_') b.append(c);
            else if (b.length() > 0 && b.charAt(b.length() - 1) != '_') b.append('_');
        }
        while (b.length() > 0 && b.charAt(b.length() - 1) == '_') b.setLength(b.length() - 1);
        String out = b.toString();
        if (out.isEmpty()) return "node";
        if (!Character.isJavaIdentifierStart(out.charAt(0))) return "_" + out;
        return out;
    }

    private static String escape(String text) {
        if (text == null) return "";
        return text.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ").replace("\r", " ");
    }

    /**
     * 生成可嵌入现有 Actor 变量的 addAction 表达式（形如 {@code Actions.sequence(...)}），
     * 供 Dialog 的 {@code initView()} 里 {@code 变量.addAction(...)} 使用。多个方案合并为一个
     * sequence。节点没有有效动画（全部空方案）时返回 null，调用方据此输出 TODO 占位。
     */
    public static String actionExpr(List<Clip> clips, Initial initial, int indent) {
        return render(actionTree(clips, initial), indent);
    }

    /** 每次触发都返回新的 Action，不在多个 Actor 之间复用池化动作。 */
    public static Action previewAction(List<Clip> clips, Initial initial) {
        Act tree = actionTree(clips, initial);
        return tree == null ? null : tree.create();
    }

    private static Act actionTree(List<Clip> clips, Initial initial) {
        if (clips == null || clips.isEmpty()) return null;
        List<Act> acts = new ArrayList<>();
        for (Clip clip : clips) {
            if (leaves(clip.root) == 0) continue;
            acts.add(clipTree(clip, initial));
        }
        if (acts.isEmpty()) return null;
        return group("sequence", acts);
    }

    /**
     * 生成可直接粘贴到 libGDX 项目的 Java 方法：每个方案一个 {@code play_节点_序号(Stage)} 方法，
     * 思路是 {@code stage.getRoot().findActor("节点名")} 后 {@code addAction(...)}。
     */
    public static String code(List<Clip> clips, String nodeName, Initial initial) {
        if (clips == null || clips.isEmpty()) return "// 尚未配置动画\n";
        String name = nodeName == null || nodeName.isEmpty() ? "Actor" : nodeName;
        StringBuilder out = new StringBuilder();
        int count = 0;
        for (Clip clip : clips) {
            if (leaves(clip.root) == 0) continue;
            count++;
            String method = "play_" + identifier(name) + "_" + count;
            out.append("\n");
            out.append("/** 节点「").append(name).append("」· 动画「").append(clip.name == null ? "动画" : clip.name)
                    .append("」· 总时长 ").append(seconds(duration(clip))).append("s */\n");
            out.append("static void ").append(method).append("(Stage stage) {\n");
            out.append("    Actor target = stage.getRoot().findActor(\"").append(escape(name)).append("\");\n");
            out.append("    if (target == null) return;\n");
            out.append("    target.addAction(").append(render(clipTree(clip, initial), 1)).append(");\n");
            out.append("}\n");
        }
        if (count == 0) return "// 尚未配置动画\n";
        return "// Layout Studio 生成 · libGDX Scene2D Actions（粘贴到任意类中）\n"
                + "// import com.badlogic.gdx.math.Interpolation;\n"
                + "// import com.badlogic.gdx.scenes.scene2d.Actor;\n"
                + "// import com.badlogic.gdx.scenes.scene2d.Stage;\n"
                + "// import com.badlogic.gdx.scenes.scene2d.actions.Actions;\n"
                + out;
    }
}
