package com.kw.gdx.layout.canvas;

import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.LayoutDocument.Node;
import com.kw.gdx.layout.edit.PropertyClipboard;
import org.junit.Test;

import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;

import static org.junit.Assert.*;

public class CanvasEditingTest {
    private final Board board = new Board(n -> {}, s -> fail(s), s -> {});
    private final PreviewScene scene = new PreviewScene(LayoutDocument.blank(), Paths.get("."));
    private final Node root = scene.doc.root;

    public CanvasEditingTest() {
        scene.create();
        board.scene = scene;
    }

    @Test public void hitsAndMarqueeRespectDrawOrderVisibilityLocksAndWholeGroups() {
        Node back = scene.insert(root, null, 300f, 200f);
        Node front = scene.insert(root, null, 300f, 200f);
        Node child = scene.insert(front, null, null, null);
        Actor actor = scene.actors.get(child);
        actor.setBounds(100, 60, 40, 40);
        actor.setOrigin(20, 20);
        Vector2 center = new Vector2(300, 200);
        assertEquals(Arrays.asList(child, front, back), board.hits(center));
        assertEquals(Arrays.asList(back, front), board.enclosed(new Rectangle(100, 100, 400, 200)));
        Rectangle small = new Rectangle(279, 179, 42, 42);
        assertEquals(Collections.singletonList(child), board.enclosed(small));
        actor.setRotation(45);
        assertTrue(board.enclosed(small).isEmpty());
        board.locked = n -> n == front;
        assertEquals(Arrays.asList(child, back), board.hits(center));
        assertEquals(Arrays.asList(back, child), board.enclosed(new Rectangle(100, 100, 400, 200)));
        scene.actors.get(front).setVisible(false);
        assertEquals(Collections.singletonList(back), board.hits(center));
        assertEquals(Collections.singletonList(back), board.enclosed(new Rectangle(100, 100, 400, 200)));
    }

    @Test public void pastePreservesAnchorAndUsesOneUndoForSeveralTargets() {
        Node src = scene.insert(root, null, 200f, 300f);
        Node a = scene.insert(root, null, 500f, 400f);
        Node b = scene.insert(root, null, 700f, 500f);
        Actor source = scene.actors.get(src);
        Actor first = scene.actors.get(a);
        Actor second = scene.actors.get(b);
        source.setBounds(10, 30, 60, 90);
        source.setOrigin(15, 45);
        source.setRotation(45);
        source.setColor(1, 0, 0, 1);
        PropertyClipboard clipboard = new PropertyClipboard();
        clipboard.copy(src, source);
        source.setWidth(999);
        clipboard.paste(scene, board.history, new LinkedHashSet<>(Arrays.asList(a, b)), PropertyClipboard.Field.SIZE);
        assertEquals(60, first.getWidth(), 0);
        assertEquals(90, second.getHeight(), 0);
        assertEquals(500, first.getX() + first.getOriginX(), .001f);
        assertEquals(500, second.getY() + second.getOriginY(), .001f);
        assertEquals(0, first.getRotation(), 0);
        board.history.step(false);
        assertFalse(board.history.canUndo());
        assertEquals(240, first.getWidth(), 0);
        assertEquals(160, second.getHeight(), 0);
        String name = a.name;
        clipboard.paste(scene, board.history, Collections.singleton(a), PropertyClipboard.Field.ALL);
        assertEquals(name, a.name);
        assertEquals(10, first.getX(), 0);
        assertEquals(45, first.getRotation(), 0);
        assertEquals(15, first.getOriginX(), 0);
        assertEquals(0, first.getColor().g, 0);
        assertEquals(25, a.data.get("Position").getFloat("X"), 0);
    }
}
