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
        together(insertion ? selection.parent : selection, () -> selection, action);
    }

    private void together(Node undoSelection, java.util.function.Supplier<Node> redoSelection, Runnable action) {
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
        if (!steps.isEmpty()) record(undoSelection, redoSelection.get(), () -> {
            for (int i = steps.size() - 1; i >= 0; i--) steps.get(i).undo.run();
        }, () -> steps.forEach(e -> e.redo.run()));
    }

    /** 按当前绘制顺序复制，整组插入和偏移一起撤销；只复制子树的最外层选中节点。 */
    public List<Node> duplicate(PreviewScene scene, Set<Node> selection, float dx, float dy) {
        List<Node> sources = new ArrayList<>(selection);
        sources.removeIf(n -> {
            if (n.parent == null || !scene.actors.containsKey(n)) return true;
            for (Node p = n.parent; p.parent != null; p = p.parent)
                if (selection.contains(p)) return true;
            return false;
        });
        List<Node> copies = new ArrayList<>();
        if (sources.isEmpty()) return copies;
        sources.sort(Comparator.comparingInt(n -> scene.actors.get(n).getZIndex()));
        together(sources.get(0), () -> copies.get(0), () -> {
            for (Node source : sources) {
                Node copy = scene.duplicate(source);
                insert(scene, copy);
                copies.add(copy);
                Actor actor = scene.actors.get(copy);
                Pose before = new Pose(copy, actor), after = new Pose(before);
                after.x = Pose.hundredths(before.x + dx).floatValue();
                after.y = Pose.hundredths(before.y + dy).floatValue();
                if (!after.valid()) throw new IllegalArgumentException("副本超出可保存范围");
                edit(copy, actor, before, after);
            }
        });
        return copies;
    }

    public List<Node> paste(PreviewScene scene, Prefab.Clipboard clipboard, Node parent) {
        List<Node> result = new ArrayList<>();
        together(parent, () -> result.get(0), () -> {
            for (int i = 0; i < clipboard.size(); i++) {
                Node copy = scene.paste(clipboard, i, parent);
                insert(scene, copy);
                result.add(copy);
            }
        });
        return result;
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
        edit(n, actor, before, after, null);
    }

    /** 连续编辑同一组字段时保留最早的 undo 和最后的 redo。每次变化仍有独立版本供草稿检测。 */
    public void edit(Node n, Actor actor, Pose before, Pose after, Object gesture) {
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
        Entry last = past.peek();
        if (gesture != null && batch == null && future.isEmpty() && last != null &&
                last.gesture == gesture && last.redoSelection == n && last.after == revision &&
                revision != saved && next.keySet().equals(last.fields)) {
            last.redo = redo;
            last.after = revision = ++sequence;
            return;
        }
        record(n, false, () -> apply(n, actor, before, previous), redo);
        if (gesture != null && batch == null) {
            past.peek().gesture = gesture;
            past.peek().fields = previous.keySet();
        }
    }

    /** 旧操作可能恢复移动前的合图路径。仅对已有记录执行修正，之后可复用旧文件名。 */
    public void afterExistingSteps(Runnable fix) {
        for (Entry entry : past) entry.addFix(fix);
        for (Entry entry : future) entry.addFix(fix);
    }

    public Node step(boolean redo) {
        if (!past.isEmpty()) past.peek().gesture = null;
        Entry entry = (redo ? future : past).pop();
        entry.gesture = null;
        (redo ? entry.redo : entry.undo).run();
        if (entry.fixes != null) entry.fixes.forEach(Runnable::run);
        (redo ? past : future).push(entry);
        revision = redo ? entry.after : entry.before;
        return redo ? entry.redoSelection : entry.undoSelection;
    }

    private static final class Entry {
        List<Runnable> fixes;
        void addFix(Runnable fix) {
            if (fixes == null) fixes = new ArrayList<>();
            fixes.add(fix);
        }
        Object gesture;
        Set<String> fields;
        public long before, after;
        public Node undoSelection, redoSelection;
        public Runnable undo, redo;
    }
}
