package com.kw.gdx.layout.core;
import com.kw.gdx.layout.canvas.PreviewScene;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.LayoutDocument.Node;
import com.kw.gdx.layout.core.Pose;
import com.kw.gdx.layout.core.Prefab;


import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.utils.JsonValue;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * One entry per gesture, including the exact previous JSON fields, even when absent.
 */
public final class History {
    private final Deque<Entry> past = new ArrayDeque<>(), future = new ArrayDeque<>();
    private long revision, sequence, saved;
    private List<Entry> batch;

    private static void apply(Node node, Actor actor, Pose pose, Map<String, JsonValue> fields) {
        fields.forEach((key, value) -> {
            node.data.remove(key);
            if (value != null) node.data.addChild(key, value);
        });
        pose.apply(node, actor);
    }

    public long revision() { return revision; }

    public boolean dirty() {
        return revision != saved;
    }

    public boolean canUndo() {
        return !past.isEmpty();
    }

    public boolean canRedo() {
        return !future.isEmpty();
    }

    public void markSaved() {
        saved = revision;
    }

    /**
     * 登记一次不进入撤销栈的布局修改（例如合图子图被移除后节点引用自动切回单图）：
     * 标记为未保存并丢弃重做栈；已有撤销记录保留，但对它们的撤销 / 重做不会撤回这次修改。
     */
    public void touch() {
        revision = ++sequence;
        saved = -1;
        future.clear();
    }

    public void record(Node node, boolean insertion, Runnable undo, Runnable redo) {
        record(insertion ? node.parent : node, node, undo, redo);
    }

    private void record(Node undoSelection, Node redoSelection, Runnable undo, Runnable redo) {
        Entry e = new Entry();
        e.undoSelection = undoSelection;
        e.redoSelection = redoSelection;
        e.undo = undo;
        e.redo = redo;
        if (batch != null) {
            batch.add(e);
            return;
        }
        e.before = revision;
        e.after = revision = ++sequence;
        past.push(e);
        if (past.size() > 200) past.removeLast();
        future.clear();
    }

    public void together(Node selection, boolean insertion, Runnable action) {
        List<Entry> steps = new ArrayList<>();
        batch = steps;
        try {
            action.run();
        } catch (RuntimeException ex) {
            for (int i = steps.size() - 1; i >= 0; i--) steps.get(i).undo.run();
            throw ex;
        } finally {
            batch = null;
        }
        if (!steps.isEmpty()) record(selection, insertion, () -> {
            for (int i = steps.size() - 1; i >= 0; i--) steps.get(i).undo.run();
        }, () -> steps.forEach(e -> e.redo.run()));
    }

    public void insert(PreviewScene scene, Node n) {
        Actor actor = scene.actors.get(n);
        Group parent = actor.getParent();
        Map<Node, Actor> subtree = new IdentityHashMap<>();
        Prefab.walk(n, child -> subtree.put(child, scene.actors.get(child)));
        record(n, true, () -> {
            actor.remove();
            scene.doc.detach(n);
            subtree.forEach((child, a) -> {
                scene.actors.remove(child);
                scene.nodes.remove(a);
            });
        }, () -> {
            scene.doc.attach(n);
            parent.addActor(actor);
            subtree.forEach((child, a) -> {
                scene.actors.put(child, a);
                scene.nodes.put(a, child);
            });
        });
    }

    public int delete(PreviewScene scene, Node lead, Set<Node> selection) {
        Set<Node> roots = new LinkedHashSet<>(selection);
        roots.remove(scene.doc.root);
        roots.removeIf(n -> n.parent == null || !scene.actors.containsKey(n));
        if (roots.isEmpty()) return 0;
        // When both an ancestor and a descendant are selected, detach only the ancestor.
        Set<Node> selected = new HashSet<>(roots);
        roots.removeIf(n -> {
            for (Node p = n.parent; p != null; p = p.parent) if (selected.contains(p)) return true;
            return false;
        });
        Map<Node, List<Node>> siblings = new IdentityHashMap<>();
        Map<Node, Actor> subtree = new IdentityHashMap<>();
        Map<Actor, Group> parents = new IdentityHashMap<>();
        Map<Actor, Integer> slots = new IdentityHashMap<>();
        for (Node n : roots) {
            siblings.computeIfAbsent(n.parent, p -> new ArrayList<>(p.children));
            Actor actor = scene.actors.get(n);
            parents.put(actor, actor.getParent());
            slots.put(actor, actor.getZIndex());
            Prefab.walk(n, child -> subtree.put(child, scene.actors.get(child)));
        }
        // JSON order and draw order can differ. Restore both independently.
        List<Actor> ordered = new ArrayList<>(parents.keySet());
        ordered.sort(Comparator.comparingInt(slots::get));
        Runnable redo = () -> {
            for (Node n : roots) {
                subtree.get(n).remove();
                scene.doc.detach(n);
            }
            subtree.forEach((n, a) -> {
                scene.actors.remove(n);
                scene.nodes.remove(a);
            });
        };
        Runnable undo = () -> {
            siblings.forEach(LayoutDocument::children);
            for (Actor a : ordered) parents.get(a).addActorAt(slots.get(a), a);
            subtree.forEach((n, a) -> {
                scene.actors.put(n, a);
                scene.nodes.put(a, n);
            });
        };
        redo.run();
        record(subtree.containsKey(lead) ? lead : roots.iterator().next(), scene.doc.root, undo, redo);
        return subtree.size();
    }

    public void edit(Node n, Actor actor, Pose before, Pose after) {
        Map<String, JsonValue> next = after.changes(n.data, before);
        // 根节点没有父容器坐标：改画布尺寸只写 Size，不因锚点比例变化而写 Position
        if (n.parent == null) next.remove("Position");
        if (next.isEmpty()) {
            before.apply(n, actor);
            return;
        }
        Map<String, JsonValue> previous = new LinkedHashMap<>();
        for (String key : next.keySet()) previous.put(key, n.data.get(key));
        Runnable redo = () -> apply(n, actor, after, next);
        redo.run();
        record(n, false, () -> apply(n, actor, before, previous), redo);
    }

    public Node step(boolean redo) {
        Entry entry = (redo ? future : past).pop();
        (redo ? entry.redo : entry.undo).run();
        (redo ? past : future).push(entry);
        revision = redo ? entry.after : entry.before;
        return redo ? entry.redoSelection : entry.undoSelection;
    }

    private static final class Entry {
        public long before, after;
        public Node undoSelection, redoSelection;
        public Runnable undo, redo;
    }
}
