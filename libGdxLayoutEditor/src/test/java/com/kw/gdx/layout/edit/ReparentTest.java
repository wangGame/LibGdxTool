package com.kw.gdx.layout.edit;
import com.kw.gdx.layout.canvas.PreviewScene;
import com.kw.gdx.layout.core.History;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.LayoutDocument.Node;
import com.kw.gdx.layout.edit.LayerOrder;
import com.kw.gdx.layout.edit.Reparent;



import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.scenes.scene2d.Actor;
import java.nio.file.Paths;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class ReparentTest {
    public final LayoutDocument doc=LayoutDocument.blank();
    public final PreviewScene scene=new PreviewScene(doc,Paths.get("."));
    public final History history=new History();
    public final Node a,b,p,q,r;
    public ReparentTest() {
        scene.create();
        a=scene.insert(doc.root,null,null,null);
        b=scene.insert(doc.root,null,null,null);
        p=scene.insert(a,null,null,null);
        q=scene.insert(a,null,null,null);
        r=scene.insert(b,null,null,null);
    }

    private Vector2 point(Node n) {
        return scene.actors.get(n).localToStageCoordinates(new Vector2(11,23));
    }

    @Test public void moveBetweenTransformedGroupsAndUndo() {
        Actor left=scene.actors.get(a),right=scene.actors.get(b);
        left.setScale(-2,2);
        left.setRotation(27);
        right.setScale(.5f);
        right.setPosition(30,40);
        right.setRotation(-24);
        scene.actors.get(p).setRotation(65);
        Vector2 initial=point(p),second=point(q);
        Reparent.move(scene,history,p,new HashSet<>(Arrays.asList(q,p)),b,0);
        assertEquals(Arrays.asList(p,q,r),b.children);
        assertTrue(a.children.isEmpty());
        assertSame(b,p.parent);
        assertEquals(0,point(p).dst(initial),.002);
        assertEquals(0,point(q).dst(second),.002);
        history.step(false);
        assertEquals(Arrays.asList(p,q),a.children);
        assertEquals(Collections.singletonList(r),b.children);
        assertSame(a,p.parent);
        assertEquals(0,point(p).dst(initial),.002);
        assertFalse(history.dirty());
        history.step(true);
        assertEquals(0,point(p).dst(initial),.002);
        assertEquals(Arrays.asList(p,q,r),LayerOrder.displayed(scene,b));
    }

    @Test public void noCyclesOrSilentSkew() {
        assertFalse(Reparent.allowed(scene,Collections.singleton(a),p));
        assertFalse(Reparent.allowed(scene,Collections.singleton(a),a));
        scene.actors.get(b).setScale(2,1);
        scene.actors.get(p).setRotation(45);
        try { Reparent.move(scene,history,p,Collections.singleton(p),b,0); fail(); }
        catch(IllegalArgumentException expected) { assertSame(a,p.parent); }
        assertFalse(history.dirty());
    }

    @Test public void moveToEmptyGroupThenRoot() {
        Reparent.move(scene,history,p,Collections.singleton(p),r,0);
        assertSame(r,p.parent);
        Reparent.move(scene,history,p,Collections.singleton(p),doc.root,1);
        assertEquals(Arrays.asList(a,p,b),doc.root.children);
        history.step(false);
        history.step(false);
        assertFalse(r.data.has("Children"));
        assertSame(a,p.parent);
        assertEquals(Arrays.asList(p,q),a.children);
    }
}
