package com.kw.gdx.layout.canvas;

import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.kw.gdx.layout.core.LayoutDocument.Node;
import java.util.ArrayList;
import java.util.List;

/** 保留原父子关系和舞台变换。只在一次 draw 调用内屏蔽沿途的兄弟节点。 */
final class GroupScope {
    final Node root;
    final Group actor;
    private final List<Actor> hidden = new ArrayList<>();
    private final List<Actor> revealed = new ArrayList<>();

    GroupScope(Node root, Group actor) {
        this.root = root;
        this.actor = actor;
    }

    boolean contains(Node node) {
        for (; node != null; node = node.parent) if (node == root) return true;
        return false;
    }

    void draw(Group document, Runnable draw) {
        try {
            for (Actor current = actor; current != document; current = current.getParent()) {
                Group parent = current.getParent();
                if (parent == null) return;
                if (!current.isVisible()) {
                    revealed.add(current);
                    current.setVisible(true);
                }
                for (int i = 0; i < parent.getChildren().size; i++) {
                    Actor other = parent.getChild(i);
                    if (other == current || !other.isVisible()) continue;
                    hidden.add(other);
                    other.setVisible(false);
                }
            }
            draw.run();
        } finally {
            for (int i = 0; i < hidden.size(); i++) hidden.get(i).setVisible(true);
            for (int i = 0; i < revealed.size(); i++) revealed.get(i).setVisible(false);
            hidden.clear();
            revealed.clear();
        }
    }

    Rectangle bounds() {
        Vector2 point = actor.localToStageCoordinates(new Vector2());
        Rectangle rect = new Rectangle(point.x, point.y, 0, 0);
        include(actor, rect, point);
        return rect;
    }

    private void include(Actor a, Rectangle rect, Vector2 point) {
        if (!a.isVisible() && a != actor) return;
        for (int i = 0; i < 4; i++) {
            a.localToStageCoordinates(point.set((i & 1) * a.getWidth(), (i >> 1) * a.getHeight()));
            rect.merge(point.x, point.y);
        }
        if (a instanceof Group) {
            Group g = (Group)a;
            for (int i = 0; i < g.getChildren().size; i++) include(g.getChild(i), rect, point);
        }
    }
}
