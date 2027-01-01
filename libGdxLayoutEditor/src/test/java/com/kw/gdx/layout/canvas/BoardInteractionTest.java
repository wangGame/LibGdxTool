package com.kw.gdx.layout.canvas;

import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.LayoutDocument.Node;
import org.junit.Test;
import java.nio.file.Paths;
import static org.junit.Assert.*;

public class BoardInteractionTest {
    private final Board board = new Board(n -> {}, s -> fail(s), s -> {});

    @Test public void edgePanIncreasesGraduallyAndStopsWhenReturningInside() {
        assertEquals(0, Board.edgeSpeed(500, 200, 800), 0);
        assertEquals(0, Board.edgeSpeed(799, 794, 800), 0);
        assertEquals(0, Board.edgeSpeed(780, 799, 800), 0);
        assertTrue(Board.edgeSpeed(790, 200, 800) > Board.edgeSpeed(774, 200, 800));
        assertEquals(-540, Board.edgeSpeed(-4, 200, 800), .001);
        assertEquals(540, Board.edgeSpeed(805, 200, 800), .001);
    }

    @Test public void wheelAccumulatesAroundPointerAndCanBeInterrupted() {
        long start = 1_000_000_000L;
        board.wheel(-1, 100, -50, start);
        board.advanceZoom(start + 30_000_000);
        assertTrue(board.scaleValue() > 1 && board.scaleValue() < 1.13);
        assertEquals(100, board.centerX() + 100 / board.scaleValue(), .001);
        assertEquals(-50, board.centerY() - 50 / board.scaleValue(), .001);
        float nextPivot = board.centerX() - 40 / board.scaleValue();
        board.wheel(-1, -40, 60, start + 30_000_000);
        board.advanceZoom(start + 200_000_000);
        assertEquals(1.13 * 1.13, board.scaleValue(), .0001);
        assertEquals(nextPivot, board.centerX() - 40 / board.scaleValue(), .001);
        board.wheel(1, 0, 0, start + 220_000_000);
        board.zoom(1);
        board.advanceZoom(start + 500_000_000);
        assertEquals(1, board.scaleValue(), 0);
    }

    @Test public void nudgeSiblingsAsOneUndoAndRespectLocks() {
        PreviewScene scene = new PreviewScene(LayoutDocument.blank(), Paths.get("."));
        scene.create();
        board.scene = scene;
        Node a = scene.insert(scene.doc.root, null, null, null);
        Node b = scene.insert(scene.doc.root, null, null, null);
        board.selected = a;
        board.multi.add(a);
        board.multi.add(b);
        float x = scene.actors.get(a).getX(), y = scene.actors.get(b).getY();
        board.nudge(1, -10);
        assertEquals(x + 1, scene.actors.get(a).getX(), 0);
        assertEquals(y - 10, scene.actors.get(b).getY(), 0);
        board.history.step(false);
        assertFalse(board.history.dirty());
        assertEquals(x, scene.actors.get(a).getX(), 0);
        assertEquals(y, scene.actors.get(b).getY(), 0);
        board.locked = n -> n == b;
        board.nudge(10, 0);
        assertFalse(board.history.dirty());
    }
}
