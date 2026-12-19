package com.kw.gdx.layout;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.badlogic.gdx.utils.JsonWriter.OutputType;
import com.kw.gdx.layout.LayoutDocument.Node;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * 节点动画配置：数据模型、JSON 读写、校验与 libGDX Action Java 代码生成。
 * <p>
 * 每个节点把动画方案保存在自身 JSON 的 {@code LayoutAnimations} 字段中：
 * <pre>
 * "LayoutAnimations": {
 *   "Version": 1,
 *   "Clips": [
 *     {"Name": "出场", "Steps": [
 *       {"Type": "move", "Mode": "by", "X": 120, "Y": 0, "Duration": 0.3, "Interpolation": "sineOut", "Parallel": false},
 *       {"Type": "alpha", "Alpha": 1, "Duration": 0.3, "Interpolation": "sineOut", "Parallel": true}
 *     ]}
 *   ]
 * }
 * </pre>
 * 同一方案内步骤按顺序执行；某一步 {@code Parallel=true} 时与上一步同时播放（可连续多个）。
 * 平移 / 缩放可开启 {@code Separate} 把 X、Y 分成两个独立动作（各自数值与时长）并同步执行。
 * 生成的 Java 代码以节点的初始姿态（位置、缩放、旋转、透明度）换算相对量，可直接粘贴使用。
 */
final class LayoutAnim {
    static final String KEY = "LayoutAnimations";
    static final int VERSION = 1;
    static final String DEFAULT_INTERPOLATION = "sineOut";
    static final String[] INTERPOLATIONS = {
            "linear", "fade", "smooth", "sineOut", "sineInOut",
            "pow2Out", "pow2In", "pow3Out", "swingOut", "bounceOut"
    };
    static final String[] INTERPOLATION_LABELS = {
            "线性 linear", "淡入淡出 fade", "平滑 smooth", "缓出 sineOut", "缓入缓出 sineInOut",
            "缓出 pow2Out", "缓入 pow2In", "缓出 pow3Out", "回摆 swingOut", "弹跳 bounceOut"
    };

    private LayoutAnim() {
    }

    enum Type {
        MOVE("平移"), SCALE("缩放"), ROTATE("旋转"), ALPHA("透明度");

        final String label;

        Type(String label) {
            this.label = label;
        }

        static Type from(String value) {
            if (value != null) {
                String v = value.trim().toLowerCase(Locale.ROOT);
                for (Type t : values())
                    if (t.name().toLowerCase(Locale.ROOT).equals(v) || t.label.equals(value.trim())) return t;
            }
            return MOVE;
        }
    }

    enum Mode {
        TO("到目标值"), BY("相对变化");

        final String label;

        Mode(String label) {
            this.label = label;
        }

        static Mode from(String value) {
            if (value != null) {
                String v = value.trim().toLowerCase(Locale.ROOT);
                if ("by".equals(v) || "相对".equals(value.trim()) || "相对变化".equals(value.trim())) return BY;
            }
            return TO;
        }
    }

    /** 一个动画步骤；字段含义随 {@link #type} 变化。 */
    static final class Step {
        Type type = Type.MOVE;
        Mode mode = Mode.TO;
        /** 与上一步同时开始播放（第一步忽略）。 */
        boolean parallel;
        /** 平移 / 缩放时 X、Y 分开设置并同步执行。 */
        boolean separate;
        /**
         * 平移：X / Y 目标值或偏移；缩放：目标倍率 X / Y；
         * 旋转：角度；透明度：0–1 目标值。
         */
        float x, y;
        float durationX = .3f, durationY = .3f;
        String interpolation = DEFAULT_INTERPOLATION;

        Step() {
        }

        Step(Type type) {
            this.type = type;
        }

        boolean supportsSeparate() {
            return type == Type.MOVE || type == Type.SCALE;
        }

        boolean supportsMode() {
            return type == Type.MOVE || type == Type.ROTATE;
        }

        float duration() {
            return supportsSeparate() && separate ? Math.max(durationX, durationY) : durationX;
        }

        /** 同步冲突检测用的通道位：平移 X/Y、缩放 X/Y、旋转、透明度。 */
        int channels() {
            switch (type) {
                case MOVE:
                    return separate ? 1 : 3;
                case SCALE:
                    return separate ? 4 : 12;
                case ROTATE:
                    return 16;
                default:
                    return 32;
            }
        }

        Step copy() {
            Step s = new Step(type);
            s.mode = mode;
            s.parallel = parallel;
            s.separate = separate;
            s.x = x;
            s.y = y;
            s.durationX = durationX;
            s.durationY = durationY;
            s.interpolation = interpolation;
            return s;
        }
    }

    /** 一组动画方案（一个可触发的动作序列）。 */
    static final class Clip {
        String name;
        final List<Step> steps = new ArrayList<>();

        Clip(String name) {
            this.name = name;
        }

        Clip copy() {
            Clip c = new Clip(name);
            for (Step s : steps) c.steps.add(s.copy());
            return c;
        }
    }

    /** 节点初始姿态，用于把「到目标值 / 相对值」换算成代码里的精确 Action 参数。 */
    static final class Initial {
        float x, y, scaleX = 1, scaleY = 1, rotation, alpha = 1;

        Initial() {
        }

        Initial(float x, float y, float scaleX, float scaleY, float rotation, float alpha) {
            this.x = x;
            this.y = y;
            this.scaleX = scaleX;
            this.scaleY = scaleY;
            this.rotation = rotation;
            this.alpha = alpha;
        }

        Initial(Pose p) {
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

        Initial copy() {
            return new Initial(x, y, scaleX, scaleY, rotation, alpha);
        }
    }

    /** 代码生成时的虚拟姿态。 */
    static final class State {
        float x, y, scaleX, scaleY, rotation, alpha;

        State(Initial i) {
            x = i.x;
            y = i.y;
            scaleX = i.scaleX;
            scaleY = i.scaleY;
            rotation = i.rotation;
            alpha = i.alpha;
        }

        State copy() {
            State s = new State(new Initial(x, y, scaleX, scaleY, rotation, alpha));
            return s;
        }
    }

    static void normalizeClip(Clip clip) {
        if (clip != null && !clip.steps.isEmpty()) clip.steps.get(0).parallel = false;
    }

    private static String validInterpolation(String value) {
        if (value != null) for (String s : INTERPOLATIONS) if (s.equals(value)) return s;
        return DEFAULT_INTERPOLATION;
    }

    private static JsonValue num(float v) {
        if (!Float.isFinite(v)) v = 0f;
        return new JsonValue(Double.parseDouble(Float.toString(v)));
    }

    // ───────────────────────────── JSON 读写 ─────────────────────────────

    static List<Clip> read(JsonValue nodeData) {
        List<Clip> clips = new ArrayList<>();
        JsonValue root = nodeData == null ? null : nodeData.get(KEY);
        if (root == null) return clips;
        JsonValue list = root.isArray() ? root : root.get("Clips");
        if (list == null) return clips;
        for (JsonValue item : list) {
            Clip clip = new Clip(item.getString("Name", "动画"));
            JsonValue steps = item.get("Steps");
            if (steps != null) for (JsonValue value : steps) clip.steps.add(readStep(value));
            normalizeClip(clip);
            clips.add(clip);
        }
        return clips;
    }

    private static Step readStep(JsonValue value) {
        Type type = Type.from(value.getString("Type", "move"));
        Step s = new Step(type);
        s.parallel = value.getBoolean("Parallel", false);
        s.separate = (type == Type.MOVE || type == Type.SCALE) && value.getBoolean("Separate", false);
        s.mode = type == Type.MOVE || type == Type.ROTATE ? Mode.from(value.getString("Mode", "to")) : Mode.TO;
        float duration = value.has("Duration") ? value.getFloat("Duration", .3f) : value.getFloat("DurationX", .3f);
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
            default:
                s.x = value.getFloat("Alpha", value.getFloat("X", 1));
                break;
        }
        s.interpolation = validInterpolation(value.getString("Interpolation", DEFAULT_INTERPOLATION));
        return s;
    }

    /** 生成写入节点 JSON 的值；没有任何方案时返回 null（调用方移除该字段）。 */
    static JsonValue write(List<Clip> clips) {
        if (clips == null || clips.isEmpty()) return null;
        JsonValue root = new JsonValue(JsonValue.ValueType.object);
        root.addChild("Version", new JsonValue(VERSION));
        JsonValue list = new JsonValue(JsonValue.ValueType.array);
        for (Clip clip : clips) {
            JsonValue c = new JsonValue(JsonValue.ValueType.object);
            c.addChild("Name", new JsonValue(clip.name == null ? "" : clip.name.trim()));
            JsonValue steps = new JsonValue(JsonValue.ValueType.array);
            for (int i = 0; i < clip.steps.size(); i++) {
                Step s = clip.steps.get(i);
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
                    default:
                        v.addChild("Alpha", num(s.x));
                        break;
                }
                v.addChild("Parallel", new JsonValue(i > 0 && s.parallel));
                if (s.supportsSeparate() && s.separate) {
                    v.addChild("DurationX", num(s.durationX));
                    v.addChild("DurationY", num(s.durationY));
                } else {
                    v.addChild("Duration", num(s.durationX));
                }
                v.addChild("Interpolation", new JsonValue(validInterpolation(s.interpolation)));
                steps.addChild(v);
            }
            c.addChild("Steps", steps);
            list.addChild(c);
        }
        root.addChild("Clips", list);
        return root;
    }

    // ───────────────────────────── 校验 ─────────────────────────────

    /** 校验全部方案；返回可读错误信息，全部合法返回 null（允许空列表 = 清空动画）。 */
    static String validate(List<Clip> clips) {
        if (clips == null || clips.isEmpty()) return null;
        Set<String> names = new LinkedHashSet<>();
        for (Clip clip : clips) {
            String name = clip.name == null ? "" : clip.name.trim();
            if (name.isEmpty()) return "动画方案名称不能为空";
            if (!names.add(name)) return "动画方案名称重复：" + name;
            if (clip.steps.isEmpty()) return "动画方案「" + name + "」至少需要一个步骤，或删除该方案";
            int groupMask = 0;
            for (int i = 0; i < clip.steps.size(); i++) {
                Step s = clip.steps.get(i);
                String at = "方案「" + name + "」第 " + (i + 1) + " 步：";
                boolean parallel = i > 0 && s.parallel;
                if (!parallel) groupMask = 0;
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
                if (!Arrays.asList(INTERPOLATIONS).contains(s.interpolation)) return at + "缓动类型无效";
                if (parallel && (groupMask & s.channels()) != 0)
                    return at + "与同步的步骤同时修改了同一属性，请取消同步或拆成先后步骤";
                groupMask |= s.channels();
            }
        }
        return null;
    }

    /** 方案总时长（秒）：顺序段累加，同步段取最大值。 */
    static float duration(Clip clip) {
        if (clip == null || clip.steps.isEmpty()) return 0f;
        float total = 0f, group = 0f;
        for (int i = 0; i < clip.steps.size(); i++) {
            Step s = clip.steps.get(i);
            if (i > 0 && !s.parallel) {
                total += group;
                group = 0f;
            }
            group = Math.max(group, s.duration());
        }
        return total + group;
    }

    // ───────────────────────────── 写入节点并接入撤销 ─────────────────────────────

    /**
     * 把方案写入节点 JSON 的 {@code LayoutAnimations} 字段并记入撤销栈；
     * 无变化返回 false。
     */
    static boolean apply(Node node, History history, List<Clip> clips) {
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

    static String snapshot(Node node) {
        JsonValue value = node == null ? null : node.data.get(KEY);
        return value == null ? null : value.toJson(OutputType.json);
    }

    private static void put(Node node, String json) {
        node.data.remove(KEY);
        if (json != null) node.data.addChild(KEY, new JsonReader().parse(json));
    }

    // ───────────────────────────── 数值与摘要 ─────────────────────────────

    static String plain(float value) {
        if (!Float.isFinite(value)) return "0";
        if (value == 0f) return "0";
        return new BigDecimal(Float.toString(value)).stripTrailingZeros().toPlainString();
    }

    private static String seconds(float value) {
        return new BigDecimal(Float.toString(Math.max(0f, value)))
                .setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }

    private static String sign(float v) {
        float n = v == 0f ? 0f : v;
        return (n > 0 ? "+" : "") + plain(n);
    }

    /** 步骤在列表里的摘要文字。 */
    static String summary(Step s) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder();
        if (s.parallel) b.append("同步 · ");
        boolean separate = s.supportsSeparate() && s.separate;
        switch (s.type) {
            case MOVE:
                if (separate) {
                    b.append("平移 X ").append(s.mode == Mode.TO ? "→ " + plain(s.x) : sign(s.x))
                            .append(" / ").append(plain(s.durationX)).append("s · Y ")
                            .append(s.mode == Mode.TO ? "→ " + plain(s.y) : sign(s.y))
                            .append(" / ").append(plain(s.durationY)).append("s");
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
                            .append("s · Y → ").append(plain(s.y)).append(" / ").append(plain(s.durationY)).append("s");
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
        b.append(" · ").append(s.interpolation);
        return b.toString();
    }

    /** 预览用：按当前方案推演结束姿态（新增步骤默认取该姿态，避免一开始就跳变）。 */
    static State stateAfter(Clip clip, Initial initial) {
        State state = new State(initial == null ? new Initial() : initial);
        if (clip == null) return state;
        int i = 0;
        while (i < clip.steps.size()) {
            int j = i + 1;
            while (j < clip.steps.size() && clip.steps.get(j).parallel) j++;
            State start = state.copy(), combined = state.copy();
            for (int k = i; k < j; k++) stepState(clip.steps.get(k), start, combined);
            state = combined;
            i = j;
        }
        return state;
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
            default:
                combined.alpha = s.x;
                break;
        }
    }

    // ───────────────────────────── Java 代码生成 ─────────────────────────────

    private static final class Act {
        final String name, leaf;
        final List<Act> children;

        private Act(String name, String leaf, List<Act> children) {
            this.name = name;
            this.leaf = leaf;
            this.children = children;
        }
    }

    private static Act leaf(String call) {
        return new Act(null, call, null);
    }

    private static Act group(String name, List<Act> children) {
        return children.size() == 1 ? children.get(0) : new Act(name, null, children);
    }

    private static String pad(int level) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < level; i++) b.append("    ");
        return b.toString();
    }

    private static String render(Act act, int indent) {
        if (act.leaf != null) return "Actions." + act.leaf;
        StringBuilder b = new StringBuilder("Actions.").append(act.name).append('(');
        for (int i = 0; i < act.children.size(); i++) {
            b.append('\n').append(pad(indent + 1)).append(render(act.children.get(i), indent + 1));
            if (i + 1 < act.children.size()) b.append(',');
        }
        return b.append(')').toString();
    }

    private static String call(String method, float a, float b, float duration, String interpolation) {
        return method + "(" + plain(a) + "f, " + plain(b) + "f, " + plain(duration)
                + "f, Interpolation." + interpolation + ")";
    }

    private static String call(String method, float value, float duration, String interpolation) {
        return method + "(" + plain(value) + "f, " + plain(duration)
                + "f, Interpolation." + interpolation + ")";
    }

    private static List<Act> stepActions(Step s, State start, State combined) {
        List<Act> actions = new ArrayList<>(2);
        switch (s.type) {
            case MOVE:
                if (s.separate) {
                    float dx = s.mode == Mode.TO ? s.x - start.x : s.x;
                    float dy = s.mode == Mode.TO ? s.y - start.y : s.y;
                    actions.add(leaf(call("moveBy", dx, 0f, s.durationX, s.interpolation)));
                    actions.add(leaf(call("moveBy", 0f, dy, s.durationY, s.interpolation)));
                    combined.x = start.x + dx;
                    combined.y = start.y + dy;
                } else if (s.mode == Mode.TO) {
                    actions.add(leaf(call("moveTo", s.x, s.y, s.durationX, s.interpolation)));
                    combined.x = s.x;
                    combined.y = s.y;
                } else {
                    actions.add(leaf(call("moveBy", s.x, s.y, s.durationX, s.interpolation)));
                    combined.x = start.x + s.x;
                    combined.y = start.y + s.y;
                }
                break;
            case SCALE:
                if (s.separate) {
                    // scaleBy 的参数是相对倍率增量：最终值 = 当前值 × (1 + amount)
                    float ax = start.scaleX == 0f ? s.x - 1f : s.x / start.scaleX - 1f;
                    float ay = start.scaleY == 0f ? s.y - 1f : s.y / start.scaleY - 1f;
                    actions.add(leaf(call("scaleBy", ax, 0f, s.durationX, s.interpolation)));
                    actions.add(leaf(call("scaleBy", 0f, ay, s.durationY, s.interpolation)));
                } else {
                    actions.add(leaf(call("scaleTo", s.x, s.y, s.durationX, s.interpolation)));
                }
                combined.scaleX = s.x;
                combined.scaleY = s.y;
                break;
            case ROTATE:
                if (s.mode == Mode.TO) {
                    actions.add(leaf(call("rotateTo", s.x, s.durationX, s.interpolation)));
                    combined.rotation = s.x;
                } else {
                    actions.add(leaf(call("rotateBy", s.x, s.durationX, s.interpolation)));
                    combined.rotation = start.rotation + s.x;
                }
                break;
            default:
                actions.add(leaf(call("alpha", s.x, s.durationX, s.interpolation)));
                combined.alpha = s.x;
                break;
        }
        return actions;
    }

    private static Act clipTree(Clip clip, Initial initial) {
        State state = new State(initial == null ? new Initial() : initial);
        List<Act> timeline = new ArrayList<>();
        int i = 0;
        while (i < clip.steps.size()) {
            int j = i + 1;
            while (j < clip.steps.size() && clip.steps.get(j).parallel) j++;
            State start = state.copy(), combined = state.copy();
            List<Act> actions = new ArrayList<>();
            for (int k = i; k < j; k++) actions.addAll(stepActions(clip.steps.get(k), start, combined));
            state = combined;
            timeline.add(group("parallel", actions));
            i = j;
        }
        return group("sequence", timeline);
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
     * 生成可直接粘贴到 libGDX 项目的 Java 方法：每个方案一个 {@code play_节点_序号(Stage)} 方法，
     * 思路是 {@code stage.getRoot().findActor("节点名")} 后 {@code addAction(Actions.sequence(...))}。
     */
    static String code(List<Clip> clips, String nodeName, Initial initial) {
        if (clips == null || clips.isEmpty()) return "// 尚未配置动画\n";
        String name = nodeName == null || nodeName.isEmpty() ? "Actor" : nodeName;
        StringBuilder out = new StringBuilder();
        int count = 0;
        for (Clip clip : clips) {
            if (clip.steps.isEmpty()) continue;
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
