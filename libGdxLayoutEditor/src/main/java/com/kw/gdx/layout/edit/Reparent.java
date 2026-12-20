package com.kw.gdx.layout.edit;
import com.kw.gdx.layout.canvas.PreviewScene;
import com.kw.gdx.layout.core.History;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.LayoutDocument.Node;
import com.kw.gdx.layout.core.Pose;
import com.kw.gdx.layout.edit.LayerOrder;


import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 这段 Reparent 代码是一个 LibGDX 场景编辑器中的节点重新挂载（Reparent）实现。
 * <p>
 * 它的核心作用是：
 * 将一个或多个 Actor 从原来的 Group 移动到另一个 Group 中，同时尽可能保持它们在屏幕上的视觉位置、旋转和缩放不变，并且支持撤销和重做。
 */
public final class Reparent {
    public static boolean allowed(PreviewScene scene, Set<Node> nodes, Node target) {
        if (target == null || nodes.isEmpty() || !(scene.actors.get(target) instanceof Group) ||
                (target.parent != null && !"Group".equals(target.kind()))) return false;
        for (Node n = target; n != null; n = n.parent) if (nodes.contains(n)) return false;
        Node parent = nodes.iterator().next().parent;
        return parent != null && nodes.stream().allMatch(n -> n.parent == parent && scene.actors.containsKey(n));
    }

    public static void move(PreviewScene scene, History history, Node lead, Set<Node> selection, Node target, int gap) {
        if (!allowed(scene, selection, target) || !selection.contains(lead) || target == lead.parent ||
                gap < 0 || gap > target.children.size())
            throw new IllegalArgumentException("请拖到另一个组或画布根节点");
        Node source = lead.parent;
        Group dest = (Group) scene.actors.get(target);
        List<Node> from = new ArrayList<>(source.children), to = new ArrayList<>(target.children);
        List<Node> moving = LayerOrder.displayed(scene, source);
        moving.retainAll(selection);
        List<Node> rest = new ArrayList<>(from), added = new ArrayList<>(to);
        rest.removeAll(moving);
        added.addAll(moving);
        boolean hadChildren = target.data.has("Children");
        Map<Node, Integer> slots = new IdentityHashMap<>();
        Map<Node, Pose> poses = new IdentityHashMap<>();
        Group owner = scene.actors.get(lead).getParent();
        for (Node n : moving) {
            Actor a = scene.actors.get(n);
            if (a.getParent() != owner)
                throw new IllegalArgumentException("请选择同一容器内的节点");
            slots.put(n, a.getZIndex());
            poses.put(n, convert(new Pose(n, a), owner, dest));
        }
        history.together(lead, false, () -> {
            for (Node n : moving) {
                Actor a = scene.actors.get(n);
                history.edit(n, a, new Pose(n, a), poses.get(n));
            }
            Runnable redo = () -> {
                LayoutDocument.children(source, rest);
                LayoutDocument.children(target, added);
                for (Node n : moving) dest.addActor(scene.actors.get(n));
            };
            redo.run();
            history.record(lead, false, () -> {
                LayoutDocument.children(target, to);
                if (!hadChildren) target.data.remove("Children");
                LayoutDocument.children(source, from);
                for (Node n : moving) owner.addActorAt(slots.get(n), scene.actors.get(n));
            }, redo);
            LayerOrder.move(scene, history, lead, selection, LayerOrder.Move.DROP, gap, true);
        });
    }

    // Map the pivot and unit axes through both parent chains. Groups with transform off only translate.
    private static Vector2 map(Vector2 p, Group from, Group to) {
        Deque<Group> chain = new ArrayDeque<>();
        for (Group g = to; g != null; g = g.getParent()) chain.push(g);
        for (Group g = from; g != null; g = g.getParent()) {
            if (g.isTransform()) g.localToParentCoordinates(p);
            else p.add(g.getX(), g.getY());
        }
        for (Group g : chain) {
            if (g.isTransform()) g.parentToLocalCoordinates(p);
            else p.sub(g.getX(), g.getY());
        }
        return p;
    }

    public static Pose convert(Pose old, Group from, Group to) {
        Pose p = new Pose(old);
        float ox = p.ax * p.w, oy = p.ay * p.h;
        Vector2 pivot = map(new Vector2(p.x + ox, p.y + oy), from, to);
        p.x = pivot.x - ox;
        p.y = pivot.y - oy;
        Vector2 zero = map(new Vector2(), from, to);
        float angle = old.transform ? old.rotation : 0;
        Vector2 x = map(new Vector2(1024, 0).rotateDeg(angle), from, to).sub(zero).scl(1f / 1024);
        Vector2 y = map(new Vector2(0, 1024).rotateDeg(angle), from, to).sub(zero).scl(1f / 1024);
        if (x.isZero() || y.isZero() || Math.abs(x.dot(y)) > 0.0001f * x.len() * y.len())
            throw new IllegalArgumentException("父级变换会产生斜切，无法保持外观，请先调整父级缩放");
        float sx = x.len(), sy = Math.copySign(y.len(), x.crs(y));
        float delta = x.angleDeg() - angle;
        delta -= (float) Math.rint(delta / 360) * 360;
        if (Math.abs(delta) > 0.0001f || Math.abs(sx - 1) > 0.00001f || Math.abs(sy - 1) > 0.00001f) {
            if (p.font)
                throw new IllegalArgumentException("文字请先分组，再移入旋转或缩放不同的容器");
            p.transform = true;
            p.rotation = angle + delta;
            p.sx = old.scaleX() * sx;
            p.sy = old.scaleY() * sy;
        }
        if (!p.valid()) throw new IllegalArgumentException("目标组变换无效或数值超出范围");
        return p;
    }
}
