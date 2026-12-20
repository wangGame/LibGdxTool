package com.kw.gdx.layout.edit;
import com.kw.gdx.layout.canvas.PreviewScene;
import com.kw.gdx.layout.core.History;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.LayoutDocument.Node;


import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.utils.JsonValue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 场景树层级调整：把选中节点在兄弟节点中上移 / 下移 / 置于最前 / 置于最后，同步更新 LayoutDocument 的 children 顺序，操作走 History 可撤销
 * 。
 */
public final class LayerOrder {
    // 排序
    public static List<Node> displayed(PreviewScene scene, Node parent) {
        List<Node> order = new ArrayList<>(parent.children);
        order.sort(Comparator.comparingInt(n -> scene.actors.get(n).getZIndex()));
        return order;
    }

    public static boolean move(PreviewScene scene, History history, Node lead, Set<Node> selected, Move move, int gap) {
        return move(scene, history, lead, selected, move, gap, false);
    }

    public static boolean move(PreviewScene scene, History history, Node lead, Set<Node> selected, Move move, int gap, boolean normalize) {
        //画布跟不可以调整层级
        if (lead == null || lead.parent == null) {
            throw new IllegalArgumentException("画布根节点不能调整层级");
        }
        //移动的
        Node parent = lead.parent;
        //不同父节点是不可以调整层级的
        if (!selected.contains(lead) || selected.stream().anyMatch(n -> n.parent != parent)) {
            throw new IllegalArgumentException("请选择同一个父节点下的节点");
        }
        List<Node> original = new ArrayList<>(parent.children);
        List<Node> before = displayed(scene, parent);
        List<Node> after = new ArrayList<>(before);
        if (move == Move.UP || move == Move.DOWN) {
            int direction = move == Move.UP ? -1 : 1;
            for (int i = direction < 0 ? 1 : after.size() - 2; i >= 0 && i < after.size(); i -= direction) {
                if (selected.contains(after.get(i)) && !selected.contains(after.get(i + direction)))
                    Collections.swap(after, i, i + direction);
            }
        } else {
            if (move == Move.BACK) gap = 0;
            if (move == Move.FRONT) gap = before.size();
            if (gap < 0 || gap > before.size())
                throw new IllegalArgumentException("请拖到同级节点之间");
            List<Node> moving = new ArrayList<>();
            int index = 0;
            for (int i = 0; i < before.size(); i++) {
                Node n = before.get(i);
                if (selected.contains(n)) moving.add(n);
                else if (i < gap) index++;
            }
            after.removeAll(selected);
            after.addAll(index, moving);
        }
        if (!normalize && after.equals(before)) return false;

        Group holder = scene.actors.get(lead).getParent();
        List<Integer> slots = new ArrayList<>();
        Map<Node, JsonValue> oldZ = new IdentityHashMap<>(), newZ = new IdentityHashMap<>();
        for (Node n : before) {
            Actor a = scene.actors.get(n);
            if (holder == null || a.getParent() != holder)
                throw new IllegalArgumentException("该容器中的节点不在同一绘制层，无法排序");
            slots.add(a.getZIndex());
            oldZ.put(n, n.data.get("ZOrder"));
        }
        int[] levels = before.stream().mapToInt(n -> n.data.getInt("ZOrder", 0)).sorted().toArray();
        // The loader looks up Z by name. Only tie the span between duplicate names;
        // a nameless Actor can resolve to zero, so keep that span at zero.
        Map<String, Integer> last = new HashMap<>();
        for (int i = 0; i < after.size(); i++) last.put(after.get(i).name, i);
        for (int start = 0, end; start < after.size(); start = end + 1) {
            end = start;
            boolean unnamed = false;
            for (int i = start; i <= end; i++) {
                String name = after.get(i).name;
                end = Math.max(end, last.get(name));
                if (name.isEmpty()) unnamed = true;
            }
            if (unnamed) {
                for (int i = start - 1; i >= 0 && levels[i] > 0; i--) levels[i] = 0;
                for (int i = end + 1; i < levels.length && levels[i] < 0; i++) levels[i] = 0;
            }
            Arrays.fill(levels, start, end + 1, unnamed ? 0 : levels[start]);
        }
        for (int i = 0; i < after.size(); i++) {
            Node n = after.get(i);
            int level = levels[i];
            newZ.put(n, n.data.getInt("ZOrder", 0) == level ? oldZ.get(n) : new JsonValue(level));
        }
        Runnable redo = () -> apply(scene, parent, holder, slots, after, after, newZ);
        redo.run();
        history.record(lead, false, () -> apply(scene, parent, holder, slots, original, before, oldZ), redo);
        return true;
    }

    private static void apply(PreviewScene scene, Node parent, Group holder, List<Integer> slots,
                              List<Node> json, List<Node> visual, Map<Node, JsonValue> levels) {
        LayoutDocument.children(parent, json);
        for (int i = 0; i < visual.size(); i++) {
            Node n = visual.get(i);
            JsonValue z = levels.get(n);
            if (n.data.get("ZOrder") != z) {
                n.data.remove("ZOrder");
                if (z != null) n.data.addChild("ZOrder", z);
            }
            // Preserve private children such as the image at index 0 of a widget wrapper.
            int index = scene.actors.get(n).getZIndex();
            if (index != slots.get(i)) holder.swapActor(index, slots.get(i));
        }
    }

    public enum Move {BACK, UP, DOWN, FRONT, DROP}
}
