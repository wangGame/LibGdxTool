package com.kw.gdx.layout.edit;
import static com.kw.gdx.layout.edit.LayerOrder.Move.*;
import com.kw.gdx.layout.edit.LayerOrder.Move;

import com.kw.gdx.layout.canvas.PreviewScene;
import com.kw.gdx.layout.core.History;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.LayoutDocument.Node;
import com.kw.gdx.layout.edit.LayerOrder;



import com.badlogic.gdx.scenes.scene2d.Actor;
import java.nio.file.Paths;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class LayerOrderTest {
    private final LayoutDocument doc=LayoutDocument.blank();
    private final PreviewScene scene=new PreviewScene(doc,Paths.get("."));
    private final History history=new History();
    private final Node a,b,c,d;

    public LayerOrderTest() {
        scene.create();
        a=scene.insert(doc.root,null,null,null);
        b=scene.insert(doc.root,null,null,null);
        c=scene.insert(doc.root,null,null,null);
        d=scene.insert(doc.root,null,null,null);
    }

    private boolean move(LayerOrder.Move move,int gap,Node... nodes) {
        return LayerOrder.move(scene,history,nodes[0],new LinkedHashSet<>(Arrays.asList(nodes)),move,gap);
    }

    private void verify(Node... order) {
        assertEquals(Arrays.asList(order),doc.root.children);
        assertEquals(Arrays.asList(order),LayerOrder.displayed(scene,doc.root));
        for(int i=0;i<order.length;i++)
            assertSame(order[i].data,doc.root.data.get("Children").get(i));
    }

    @Test public void dropPreservesInternalOrderAndUndo() {
        assertFalse(move(UP,-1,a));
        assertFalse(move(DROP,2,b));
        assertFalse(history.dirty());
        move(DROP,4,c,a);
        verify(b,d,a,c);
        history.step(false);
        verify(a,b,c,d);
        history.step(true);
        verify(b,d,a,c);
        move(UP,-1,a,c);
        verify(b,a,c,d);
        move(DOWN,-1,b,c);
        verify(a,b,d,c);
        move(FRONT,-1,b);
        verify(a,d,c,b);
        move(BACK,-1,b);
        verify(b,a,d,c);
    }

    @Test public void sourceAndDrawOrderMayDifferAndWrapperMustStayBehind() {
        Actor background=new Actor();
        scene.root.addActorAt(0,background);
        a.data.get("ZOrder").set(8,null);
        b.data.remove("ZOrder");
        scene.actors.get(a).toFront();
        assertEquals(Arrays.asList(b,c,d,a),LayerOrder.displayed(scene,doc.root));
        move(DOWN,-1,d);
        verify(b,c,a,d);
        assertEquals(8,d.data.getInt("ZOrder"));
        assertEquals(0,a.data.getInt("ZOrder"));
        assertEquals(0,background.getZIndex());
        history.step(false);
        assertEquals(Arrays.asList(a,b,c,d),doc.root.children);
        assertEquals(8,a.data.getInt("ZOrder"));
        assertFalse(b.data.has("ZOrder"));
        assertEquals(4,scene.actors.get(a).getZIndex());
        assertEquals(0,background.getZIndex());
    }

    @Test public void repeatedNamesOnlyTieTheAffectedRange() {
        b.name=a.name;
        b.data.get("Name").set(a.name);
        scene.actors.get(b).setName(a.name);
        b.data.get("ZOrder").set(2,null);
        c.data.get("ZOrder").set(4,null);
        d.data.get("ZOrder").set(8,null);
        move(DOWN,-1,b);
        verify(a,c,b,d);
        assertEquals(0,c.data.getInt("ZOrder"));
        assertEquals(0,b.data.getInt("ZOrder"));
        assertEquals(8,d.data.getInt("ZOrder"));
        history.step(false);
        assertEquals(2,b.data.getInt("ZOrder"));
        assertEquals(4,c.data.getInt("ZOrder"));
    }

    @Test(expected=IllegalArgumentException.class)
    public void refusesDifferentParents() {
        move(FRONT,-1,b,scene.insert(a,null,null,null));
    }
}
