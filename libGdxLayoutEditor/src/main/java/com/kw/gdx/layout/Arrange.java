package com.kw.gdx.layout;

import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.kw.gdx.layout.LayoutDocument.Node;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

final class Arrange {
    static final String[] commands = {"左对齐", "水平居中", "右对齐", "底对齐", "垂直居中", "顶对齐", "水平等间距", "垂直等间距"};
    //	当前预览场景
    final PreviewScene scene;
    // 当前选中的节点
    final List<Node> nodes;
    //对应的边界距离    比较是否同对象
    final Map<Node, Box> bounds = new IdentityHashMap<>();
    //总包围
    final Box total = new Box();
    //共同父节点
    final Node parent;

    Arrange(PreviewScene scene, Collection<Node> selection) {
        this.scene = scene;
        nodes = new ArrayList<>(selection);
        if (nodes.size() < 2) {
            throw new IllegalArgumentException("请先选择两个或更多同级节点");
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
    void align(History h, int mode) {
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

    Node group(History h) {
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
     * 计算控件的边界矩形
     */
    static final class Box {
        Box() {
        }        float l = Float.POSITIVE_INFINITY, b = l, r = -l, t = -l;

        //计算边界  四个角
        Box(Pose p) {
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
        void include(float x, float y) {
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
        float at(int i) {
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
    static final class Snap {
        float x = Float.NaN, y = Float.NaN;

        void clear() {
            x = y = Float.NaN;
        }

        void move(PreviewScene scene, Node n, Pose pose, float pixels) {
            clear();
            //得到拖动节点的父类
            Actor parent = scene.actors.get(n.parent);
            //0，0转换到stage左边
            // 把吸附距离从 Stage 坐标换算成父容器局部坐标。
            // 这样即使画布进行了缩放，鼠标吸附距离仍然可以保持相对稳定的屏幕距离。
            Vector2 o = parent.localToStageCoordinates(new Vector2());
            float kx = parent.localToStageCoordinates(new Vector2(1, 0)).dst(o);
            float ky = parent.localToStageCoordinates(new Vector2(0, 1)).dst(o);
            float dx = pixels / Math.max(.001f, kx), dy = pixels / Math.max(.001f, ky);
            Box self = new Box(pose);
            for (int index = -1; index < n.parent.children.size(); index++) {
                Box other;
                if (index < 0) {
                    other = new Box();
                    other.include(0, 0);
                    other.include(parent.getWidth(), parent.getHeight());
                } else {
                    Node sibling = n.parent.children.get(index);
                    Actor a = scene.actors.get(sibling);
                    if (sibling == n || !a.isVisible()) continue;
                    other = new Box(new Pose(sibling, a));
                }
                for (int i = 0; i < 3; i++)
                    for (int j = 0; j < 3; j++) {
                        float a = other.at(j) - self.at(i), b = other.at(j + 3) - self.at(i + 3);
                        if (Math.abs(a) < Math.abs(dx)) {
                            dx = a;
                            x = other.at(j);
                        }
                        if (Math.abs(b) < Math.abs(dy)) {
                            dy = b;
                            y = other.at(j + 3);
                        }
                    }
            }
            if (!Float.isNaN(x)) pose.x += dx;
            if (!Float.isNaN(y)) pose.y += dy;
        }
    }
}
