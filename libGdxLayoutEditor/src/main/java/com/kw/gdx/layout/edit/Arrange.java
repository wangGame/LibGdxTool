package com.kw.gdx.layout.edit;
import com.kw.gdx.layout.canvas.PreviewScene;
import com.kw.gdx.layout.core.History;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.LayoutDocument.Node;
import com.kw.gdx.layout.core.Pose;


import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.ui.Label;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/**
 * 节点排布工具：基于当前选中节点在 PreviewScene 中的边界做左/中/右对齐、底/中/顶对齐和水平/垂直等间距，并负责把选中的节点包进新的 Group。纯计算与 JSON
 * 写入，不依赖 Swing 控件。
 */
public final class Arrange {
    public static final String[] commands = {"左对齐", "水平居中", "右对齐", "底对齐", "垂直居中", "顶对齐", "水平等间距", "垂直等间距"};
    //	当前预览场景
    public final PreviewScene scene;
    // 当前选中的节点
    public final List<Node> nodes;
    //对应的边界距离    比较是否同对象
    public final Map<Node, Box> bounds = new IdentityHashMap<>();
    //总包围
    public final Box total = new Box();
    //共同父节点
    public final Node parent;

    public Arrange(PreviewScene scene, Collection<Node> selection) {
        this.scene = scene;
        nodes = new ArrayList<>(selection);
        if (nodes.isEmpty()) {
            throw new IllegalArgumentException("请先选择要操作的节点");
        }
        parent = nodes.get(0).parent;
        for (Node n : nodes) {
            //检测同父类
            if (parent == null || parent != n.parent) {
                throw new IllegalArgumentException("请选择同一容器下的节点");
            }
            Box box = new Box(new Pose(n, scene.actors.get(n)));
            bounds.put(n, box);
            //计算包围盒
            total.include(box.l, box.b);
            total.include(box.r, box.t);
        }
    }

    /**
     * 修改完成存历史
     *
     * @param h
     * @param n
     * @param dx
     * @param dy
     */
    private void move(History h, Node n, float dx, float dy) {
        Actor a = scene.actors.get(n);
        Pose old = new Pose(n, a);
        Pose next = new Pose(old);
        next.x += dx;
        next.y += dy;
        h.edit(n, a, old, next);
    }

    /**
     * 对其方式
     * <p>
     * 0	左对齐	0
     * 1	水平居中	1
     * 2	右对齐	2
     * 3	底对齐	3
     * 4	垂直居中	4
     * 5	顶对齐	5
     * 6	水平等间距	0、2
     * 7	垂直等间距	3、5
     *
     * @param h
     * @param mode
     */
    public void align(History h, int mode) {
        if (nodes.size() < 2) {
            throw new IllegalArgumentException("对齐至少需要两个节点，单个节点可以直接分组");
        }
        if (mode >= 6 && nodes.size() < 3) {
            throw new IllegalArgumentException("等间距至少需要三个节点");
        }
        h.together(nodes.get(0), false, () -> {
            if (mode < 6) {
                for (Node n : nodes) {
                    //根据模式，。得到左右上下中。
                    float delta = total.at(mode) - bounds.get(n).at(mode);
                    move(h, n, mode < 3 ? delta : 0, mode < 3 ? 0 : delta);
                }
            } else {
                //相同间隔的摆放
                int axis = mode == 6 ? 0 : 3;
                nodes.sort(Comparator.comparingDouble(n -> bounds.get(n).at(axis)));
                float free = total.at(axis + 2) - total.at(axis);
                for (Box box : bounds.values()) free -= box.at(axis + 2) - box.at(axis);
                float pos = total.at(axis), gap = free / (nodes.size() - 1);
                for (Node n : nodes) {
                    Box box = bounds.get(n);
                    float delta = pos - box.at(axis);
                    move(h, n, axis == 0 ? delta : 0, axis == 3 ? delta : 0);
                    pos += box.at(axis + 2) - box.at(axis) + gap;
                }
            }
        });
    }

    /** 把选中节点（单个也可以）包进一个新的 Group，原节点在画布上的位置保持不变。 */
    public Node group(History h) {
        if (!parent.kind().equals("Group"))
            throw new IllegalArgumentException("请在 Group 容器内分组");
        Group holder = (Group) scene.actors.get(parent);
        nodes.sort(Comparator.comparingInt(n -> scene.actors.get(n).getZIndex()));
        List<Node> old = new ArrayList<>(parent.children);
        Map<Node, Integer> indices = new IdentityHashMap<>();
        for (Node n : nodes) indices.put(n, scene.actors.get(n).getZIndex());
        Node last = nodes.get(nodes.size() - 1);
        Node group = scene.insert(parent, null, null, null);
        Group container = (Group) scene.actors.get(group);
        group.data.get("ZOrder").set(last.data.getInt("ZOrder", 0), null);
        List<Node> next = new ArrayList<>(old);
        next.set(next.indexOf(last), group);
        next.removeAll(nodes);
        h.together(group, true, () -> {
            h.insert(scene, group);
            Pose start = new Pose(group, container), end = new Pose(start);
            end.x = total.l;
            end.y = total.b;
            end.w = total.r - total.l;
            end.h = total.t - total.b;
            h.edit(group, container, start, end);
            for (Node n : nodes) move(h, n, -total.l, -total.b);
            Runnable redo = () -> {
                LayoutDocument.children(parent, next);
                LayoutDocument.children(group, nodes);
                for (Node n : nodes) container.addActor(scene.actors.get(n));
                container.setZIndex(indices.get(last) - nodes.size() + 1);
            };
            redo.run();
            h.record(group, false, () -> {
                LayoutDocument.children(group, Collections.emptyList());
                List<Node> restored = new ArrayList<>(old);
                restored.add(group);
                LayoutDocument.children(parent, restored);
                container.toFront();
                for (Node n : nodes) holder.addActorAt(indices.get(n), scene.actors.get(n));
            }, redo);
        });
        return group;
    }

    /**
     * 让选中的分组重新包裹其全部子节点：收紧分组的位置与尺寸到子节点所占范围，子节点在画布上的位置保持不变。
     * 选中的文本节点（TTF 文本 / 位图字体文本）则收紧自身尺寸，使其贴合文字实际渲染大小，锚点位置保持不变。
     * <p>
     * 仅处理 Group 与文本类型的选中节点（根节点、图片等忽略）；可见=false 的节点（包含其整棵子树）不参与包裹。
     * 嵌套分组从最深层开始包裹（若同时选中分组与其中的文本，文本先贴合再参与外层分组包裹），全部调整合并为一次撤销步骤；
     * 已经紧贴的节点不会产生历史记录。
     *
     * @return 实际发生调整的节点（按包裹顺序）
     */
    public static List<Node> wrap(PreviewScene scene, History h, Collection<Node> selection, Node lead) {
        LinkedHashSet<Node> targets = new LinkedHashSet<>();
        for (Node n : selection) {
            if (n == null || n.parent == null) continue;
            Actor actor = scene.actors.get(n);
            if (actor == null || !actor.isVisible()) continue; // 隐藏节点取消包裹
            if ("Group".equals(n.kind()) || isText(n, actor)) targets.add(n);
        }
        if (targets.isEmpty()) throw new IllegalArgumentException("请先选中要包裹的分组或文本节点");
        for (Node n : targets) {
            if ("Group".equals(n.kind()) && n.children.isEmpty()) throw new IllegalArgumentException("分组 " + n + " 没有子节点，无法包裹");
            if (isText(n, scene.actors.get(n))) {
                Label label = (Label) scene.actors.get(n);
                if (label.getText().length() == 0) throw new IllegalArgumentException("文本 " + n + " 没有文字，无法包裹");
            }
        }
        List<Node> ordered = new ArrayList<>(targets);
        ordered.sort((a, b) -> depth(b) - depth(a));
        List<Node> changed = new ArrayList<>();
        Node undoSelection = targets.contains(lead) ? lead : ordered.get(0);
        h.together(undoSelection, false, () -> {
            for (Node n : ordered) {
                boolean done = "Group".equals(n.kind()) ? wrapOne(scene, h, n) : wrapText(scene, h, n);
                if (done) changed.add(n);
            }
        });
        return changed;
    }

    /** 文本节点判定：TTF 文本 / 位图字体文本，且预览 actor 为 Label。 */
    public static boolean isText(Node node, Actor actor) {
        if (node == null || !(actor instanceof Label)) return false;
        String kind = node.kind();
        return "Text".equals(kind) || "BitmapFont".equals(kind);
    }

    private static int depth(Node n) {
        int depth = 0;
        for (Node p = n.parent; p != null; p = p.parent) depth++;
        return depth;
    }

    private static float round(float value) {
        float rounded = Pose.hundredths(value).floatValue();
        return rounded == 0f ? 0f : rounded;
    }

    /** 节点自身或其任一祖先（到 stop 为止）隐藏时，整棵子树都不参与包裹边界。 */
    private static boolean visibleIn(Node node, Node stop, PreviewScene scene) {
        for (Node n = node; n != null && n != stop; n = n.parent) {
            Actor a = scene.actors.get(n);
            if (a == null || !a.isVisible()) return false;
        }
        return true;
    }

    private static boolean wrapOne(PreviewScene scene, History h, Node group) {
        Actor actor = scene.actors.get(group);
        if (!(actor instanceof Group)) return false;
        Box local = new Box();
        boolean any = false;
        for (Node child : group.children) {
            if (!visibleIn(child, group, scene)) continue; // 隐藏的子树不撑大分组
            Actor a = scene.actors.get(child);
            if (a == null) continue;
            Pose pose = new Pose(child, a);
            for (int i = 0; i < 4; i++) {
                Vector2 q = pose.point(i % 2, i / 2);
                local.include(q.x, q.y);
            }
            any = true;
        }
        if (!any) {
            if (group.children.isEmpty()) throw new IllegalArgumentException("分组 " + group + " 没有子节点，无法包裹");
            return false; // 子节点全部隐藏：取消本次包裹
        }
        // 按编辑器保存精度（两位小数）规整边界，避免浮点噪声让「包裹」反复产生细碎改动。
        float l = round(local.l), b = round(local.b), r = round(local.r), t = round(local.t);
        if (!(Float.isFinite(l) && Float.isFinite(b) && Float.isFinite(r) && Float.isFinite(t)))
            throw new IllegalArgumentException("分组 " + group + " 的子节点范围无效，无法包裹");
        float w = Math.max(0f, r - l), hgt = Math.max(0f, t - b);

        Pose before = new Pose(group, actor);
        Pose after = new Pose(before);
        after.w = w;
        after.h = hgt;
        // 分组的旋转、缩放、锚点比例保持不变。记 G 为分组的局部→父级映射，pivot 为锚点偏移：
        // 新分组要满足 G'(q) = G(q + (l, b))，这样子节点整体平移后仍停在原来的画布位置，
        // 由此解出 T' = T + (pivot - pivot') + R*S*((l, b) + pivot' - pivot)。
        float pivotX0 = before.ax * before.w, pivotY0 = before.ay * before.h;
        float pivotX = before.ax * w, pivotY = before.ay * hgt;
        float sx = before.scaleX(), sy = before.scaleY();
        Vector2 shift = new Vector2((l + pivotX - pivotX0) * sx, (b + pivotY - pivotY0) * sy);
        if (before.transform && before.rotation != 0) shift.rotateDeg(before.rotation);
        after.x = round(before.x + (pivotX0 - pivotX) + shift.x);
        after.y = round(before.y + (pivotY0 - pivotY) + shift.y);
        if (!after.valid()) throw new IllegalArgumentException("分组 " + group + " 包裹后的范围超出可保存范围");

        boolean changed = false;
        if (!after.changes(group.data, before).isEmpty()) {
            h.edit(group, actor, before, after);
            changed = true;
        }
        if (l != 0f || b != 0f) {
            for (Node child : group.children) {
                Actor a = scene.actors.get(child);
                if (a == null) continue;
                Pose old = new Pose(child, a);
                Pose next = new Pose(old);
                next.x = round(old.x - l);
                next.y = round(old.y - b);
                if (next.changes(child.data, old).isEmpty()) continue;
                h.edit(child, a, old, next);
                changed = true;
            }
        }
        return changed;
    }

    /** 文本节点包裹：把 Size 收紧到文字当前字体 / 字号缩放下的实际渲染宽高，锚点（Position）在画布上保持不动。 */
    private static boolean wrapText(PreviewScene scene, History h, Node node) {
        Actor actor = scene.actors.get(node);
        if (!(actor instanceof Label) || !actor.isVisible()) return false; // 隐藏文本不包裹
        Label label = (Label) actor;
        if (label.getText().length() == 0) throw new IllegalArgumentException("文本 " + node + " 没有文字，无法包裹");
        // 自动换行的标签按当前宽度折行，包裹只收紧高度；普通标签宽高都收紧到文字首选尺寸。
        float rawW = label.getWrap() ? label.getWidth() : label.getPrefWidth();
        float rawH = label.getPrefHeight();
        if (!(Float.isFinite(rawW) && Float.isFinite(rawH)) || !(rawW > 0f) || !(rawH > 0f))
            throw new IllegalArgumentException("文本 " + node + " 无法计算文字尺寸，不能包裹");
        float w = round(rawW), hgt = round(rawH);
        if (!(w > 0f) || !(hgt > 0f)) throw new IllegalArgumentException("文本 " + node + " 无法计算文字尺寸，不能包裹");

        Pose before = new Pose(node, actor);
        Pose after = new Pose(before);
        after.w = w;
        after.h = hgt;
        // 保持锚点（Position）不动：新左下角 = 旧左下角 + 锚点比例 × 尺寸差
        after.x = before.x + before.ax * (before.w - w);
        after.y = before.y + before.ay * (before.h - hgt);
        if (!after.valid()) throw new IllegalArgumentException("文本 " + node + " 包裹后的范围超出可保存范围");
        if (after.changes(node.data, before).isEmpty()) return false;
        h.edit(node, actor, before, after);
        return true;
    }

    /**
     * 计算控件的边界矩形
     */
    public static final class Box {
        public Box() {
        }
        public float l = Float.POSITIVE_INFINITY, b = l, r = -l, t = -l;

        //计算边界  四个角
        public Box(Pose p) {
            for (int i = 0; i < 4; i++) {
                Vector2 q = p.point(i % 2, i / 2);
                include(q.x, q.y);
            }
        }

        /**
         * 左更左  右更右
         *
         * @param x
         * @param y
         */
        public void include(float x, float y) {
            l = Math.min(l, x);
            b = Math.min(b, y);
            r = Math.max(r, x);
            t = Math.max(t, y);
        }

        /**
         * 0 = 左边
         * 1 = 水平中心
         * 2 = 右边
         * <p>
         * 3 = 底边
         * 4 = 垂直中心
         * 5 = 顶边
         *
         * @param i
         * @return
         */
        public float at(int i) {
            switch (i) {
                case 0:
                    return l;
                case 1:
                    return (l + r) / 2;
                case 2:
                    return r;
                case 3:
                    return b;
                case 4:
                    return (b + t) / 2;
                default:
                    return t;
            }
        }


    }

    /**
     * 拖动自动吸附
     */
    public static final class Snap {
        public float x = Float.NaN, y = Float.NaN;
        /** 命中参考线时记录其在 vGuides / hGuides 里的索引；-1 表示吸附到的是节点或容器。 */
        public int xGuide = -1, yGuide = -1;
        public Gap gapX, gapY;

        public void clear() {
            x = y = Float.NaN;
            xGuide = yGuide = -1;
            gapX = gapY = null;
        }

        /** 两段等长的间隔，均为父级坐标。cross 是三个外框共有区间的中线。 */
        public static final class Gap {
            public final float first, second, length, cross;
            private final float delta;

            private Gap(float first, float second, float length, float cross, float delta) {
                this.first = first;
                this.second = second;
                this.length = length;
                this.cross = cross;
                this.delta = delta;
            }
        }

        // axis=0 表示左右，axis=3 表示上下。跳过 boxes[0] 的父容器，不把容器边缘当成兄弟节点。
        private static Box neighbor(List<Box> boxes, int axis, Box from, Box row, boolean before) {
            int cross = 3 - axis;
            float min = Math.max(from.at(cross), row.at(cross));
            float max = Math.min(from.at(cross + 2), row.at(cross + 2));
            Box nearest = null;
            for (int i = 1; i < boxes.size(); i++) {
                Box b = boxes.get(i);
                if (b == from || b.at(axis + 2) <= b.at(axis) || b.at(cross) >= max || b.at(cross + 2) <= min) continue;
                if (before) {
                    if (b.at(axis + 2) <= from.at(axis) && (nearest == null || b.at(axis + 2) > nearest.at(axis + 2)))
                        nearest = b;
                } else if (b.at(axis) >= from.at(axis + 2) && (nearest == null || b.at(axis) < nearest.at(axis)))
                    nearest = b;
            }
            return nearest;
        }

        private static Gap spacing(List<Box> boxes, Box moving, int axis, float offset, boolean aligned) {
            if (boxes.size() < 3) return null;
            float limit = Math.abs(offset);
            int far = axis + 2, cross = 3 - axis;
            Box left = neighbor(boxes, axis, moving, moving, true);
            Box right = neighbor(boxes, axis, moving, moving, false);
            if (left == null && right == null) return null;
            Gap best = null;
            // 三种顺序：移动项在中间、最右或最左。仅在共同行 / 列内比较。
            for (int order = 0; order < 3; order++) {
                Box a = left, b = moving, c = right;
                if (order == 1 && left != null) {
                    a = neighbor(boxes, axis, left, moving, true);
                    b = left;
                    c = moving;
                } else if (order == 2 && right != null) {
                    a = moving;
                    b = right;
                    c = neighbor(boxes, axis, right, moving, false);
                }
                if (a == null || c == null) continue;
                float lo = Math.max(a.at(cross), Math.max(b.at(cross), c.at(cross)));
                float hi = Math.min(a.at(cross + 2), Math.min(b.at(cross + 2), c.at(cross + 2)));
                if (hi <= lo) continue;
                float g1 = b.at(axis) - a.at(far), g2 = c.at(axis) - b.at(far);
                float delta = b == moving ? (g2 - g1) / 2 : g1 - g2;
                float gap = b == moving ? (g1 + g2) / 2 : a == moving ? g2 : g1;
                // 容器中线与等间距指向同一位置时，同时显示两种提示。
                if (gap <= 0 || (Math.abs(delta) >= limit && !(best == null && aligned && delta == offset))) continue;
                if ((left != null && moving.at(axis) + delta < left.at(far)) ||
                        (right != null && moving.at(far) + delta > right.at(axis))) continue;
                best = new Gap(a.at(far) + (a == moving ? delta : 0),
                        b.at(far) + (b == moving ? delta : 0), gap, (lo + hi) / 2, delta);
                limit = Math.abs(delta);
            }
            return best;
        }

        /** 把标量吸附到阈值内最近的候选值；没有更近的候选则保持原值。 */
        public static float snapValue(float value, List<Float> candidates, float threshold) {
            float best = threshold, result = value;
            for (float c : candidates) {
                float d = Math.abs(c - value);
                if (d < best) {
                    best = d;
                    result = c;
                }
            }
            return result;
        }

        public void move(PreviewScene scene, Node n, Pose pose, float pixels) {
            move(scene, n, pose, pixels, Collections.<Float>emptyList(), Collections.<Float>emptyList());
        }

        /**
         * @param vertical   垂直参考线的世界 x 坐标
         * @param horizontal 水平参考线的世界 y 坐标
         */
        public void move(PreviewScene scene, Node n, Pose pose, float pixels, List<Float> vertical, List<Float> horizontal) {
            move(new Targets(scene, n), pose, pixels, vertical, horizontal);
        }

        /** 单次拖动期间，同级节点不移动，复用其变换后的边界。 */
        public static final class Targets {
            private final Actor parent;
            private final List<Box> boxes = new ArrayList<>();
            private final Box selection;
            private final float originX, originY;
            private float lastX = Float.NaN, lastY = Float.NaN;
            private float lineX, lineY;
            private int guideX, guideY;

            public Targets(PreviewScene scene, Node moving) {
                this(scene, moving, null, Collections.emptyMap());
            }

            /** 多选使用按下时的整体外框，排除随动节点，避免吸附到自己。 */
            public Targets(PreviewScene scene, Node moving, Pose start, Map<Node, Pose> companions) {
                parent = scene.actors.get(moving.parent);
                originX = start == null ? 0 : start.x;
                originY = start == null ? 0 : start.y;
                selection = companions.isEmpty() ? null : new Box(start);
                for (Pose pose : companions.values()) {
                    Box b = new Box(pose);
                    selection.include(b.l, b.b);
                    selection.include(b.r, b.t);
                }
                Box container = new Box();
                container.include(0, 0);
                container.include(parent.getWidth(), parent.getHeight());
                boxes.add(container);
                for (Node sibling : moving.parent.children) {
                    Actor a = scene.actors.get(sibling);
                    if (sibling != moving && !companions.containsKey(sibling) && a != null && a.isVisible())
                        boxes.add(new Box(new Pose(sibling, a)));
                }
            }

            private Box bounds(Pose pose) {
                if (selection == null) return new Box(pose);
                Box translated = new Box();
                float dx = pose.x - originX, dy = pose.y - originY;
                translated.include(selection.l + dx, selection.b + dy);
                translated.include(selection.r + dx, selection.t + dy);
                return translated;
            }
        }

        public void move(Targets targets, Pose pose, float pixels, List<Float> vertical, List<Float> horizontal) {
            move(targets, pose, pixels, vertical, horizontal, true, true);
        }

        public void move(Targets targets, Pose pose, float pixels, List<Float> vertical, List<Float> horizontal,
                         boolean allowX, boolean allowY) {
            clear();
            Actor parent = targets.parent;
            // 把吸附距离从 Stage 坐标换算成父容器局部坐标。
            // 这样即使画布进行了缩放，鼠标吸附距离仍然可以保持相对稳定的屏幕距离。
            Vector2 o = parent.localToStageCoordinates(new Vector2());
            Vector2 ex = parent.localToStageCoordinates(new Vector2(1, 0)).sub(o);
            Vector2 ey = parent.localToStageCoordinates(new Vector2(0, 1)).sub(o);
            float kx = ex.len();
            float ky = ey.len();
            float limitX = allowX ? pixels / Math.max(.001f, kx) : 0;
            float limitY = allowY ? pixels / Math.max(.001f, ky) : 0;
            float dx = limitX, dy = limitY;
            Box self = targets.bounds(pose);
            for (Box other : targets.boxes) {
                for (int i = 0; i < 3; i++)
                    for (int j = 0; j < 3; j++) {
                        float a = other.at(j) - self.at(i), b = other.at(j + 3) - self.at(i + 3);
                        if (Math.abs(a) < Math.abs(dx)) {
                            dx = a;
                            x = other.at(j);
                            xGuide = -1;
                        }
                        if (Math.abs(b) < Math.abs(dy)) {
                            dy = b;
                            y = other.at(j + 3);
                            yGuide = -1;
                        }
                    }
            }
            // 参考线是舞台/世界坐标；只有父容器与舞台同向（未发生旋转）时，世界里的竖线/横线
            // 才等价于父容器局部里的 x=常数 / y=常数，此时把参考线换算到父容器局部再吸附。
            if (Math.abs(ex.y) <= Math.abs(ex.x) * 1e-4f && Math.abs(ey.x) <= Math.abs(ey.y) * 1e-4f
                    && Math.abs(ex.x) > 1e-6f && Math.abs(ey.y) > 1e-6f) {
                for (int g = 0; g < vertical.size(); g++) {
                    float local = (vertical.get(g) - o.x) / ex.x;
                    for (int i = 0; i < 3; i++) {
                        float a = local - self.at(i);
                        if (Math.abs(a) < Math.abs(dx) || (a == dx && !Float.isNaN(x))) {
                            dx = a;
                            x = local;
                            xGuide = g;
                        }
                    }
                }
                for (int g = 0; g < horizontal.size(); g++) {
                    float local = (horizontal.get(g) - o.y) / ey.y;
                    for (int i = 3; i < 6; i++) {
                        float a = local - self.at(i);
                        if (Math.abs(a) < Math.abs(dy) || (a == dy && !Float.isNaN(y))) {
                            dy = a;
                            y = local;
                            yGuide = g;
                        }
                    }
                }
            }
            // 两条线接近时，指针越过中点约一个屏幕像素才切换，避免微小抖动反复换线。
            float oldX = targets.lastX - pose.x, oldY = targets.lastY - pose.y;
            if (dx != 0 && Math.abs(oldX) < limitX && Math.abs(oldX) < Math.abs(dx) + .28f * limitX
                    && (targets.guideX < 0 || targets.guideX < vertical.size())) {
                dx = oldX;
                x = targets.lineX;
                xGuide = targets.guideX;
            }
            if (dy != 0 && Math.abs(oldY) < limitY && Math.abs(oldY) < Math.abs(dy) + .28f * limitY
                    && (targets.guideY < 0 || targets.guideY < horizontal.size())) {
                dy = oldY;
                y = targets.lineY;
                yGuide = targets.guideY;
            }
            // 同等距离优先保留已有对齐，手工参考线命中后不改为间距吸附。
            if (xGuide < 0) gapX = spacing(targets.boxes, self, 0, dx, !Float.isNaN(x));
            if (yGuide < 0) gapY = spacing(targets.boxes, self, 3, dy, !Float.isNaN(y));
            if (gapX != null) {
                if (gapX.delta != dx) x = Float.NaN;
                pose.x += gapX.delta;
            } else if (!Float.isNaN(x)) pose.x += dx;
            if (gapY != null) {
                if (gapY.delta != dy) y = Float.NaN;
                pose.y += gapY.delta;
            } else if (!Float.isNaN(y)) pose.y += dy;
            targets.lastX = Float.isNaN(x) ? Float.NaN : pose.x;
            targets.lastY = Float.isNaN(y) ? Float.NaN : pose.y;
            targets.lineX = x;
            targets.lineY = y;
            targets.guideX = xGuide;
            targets.guideY = yGuide;
        }
    }
}
