package com.kw.gdx.layout.edit;
import com.kw.gdx.layout.canvas.PreviewScene;
import com.kw.gdx.layout.core.History;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.LayoutDocument.Node;
import com.kw.gdx.layout.edit.LayerOrder;



import com.badlogic.gdx.scenes.scene2d.Actor;
import java.util.*;
import java.nio.file.Paths;
import org.junit.Test;
import static org.junit.Assert.*;

public class DeleteTest {
    @Test public void deletingParentsAndChildrenIsOneReversibleAction() {
        LayoutDocument doc=LayoutDocument.blank();
        PreviewScene scene=new PreviewScene(doc,Paths.get("."));
        scene.create();
        History h=new History();
        Node root=doc.root;
        Node a=scene.insert(root,null,null,null);
        Node b=scene.insert(root,null,null,null);
        Node c=scene.insert(root,null,null,null);
        Node nested=scene.insert(a,null,null,null);
        Node other=scene.insert(b,null,null,null);
        Actor child=scene.actors.get(nested);
        scene.actors.get(a).toFront();
        assertEquals(0,h.delete(scene,root,Collections.singleton(root)));
        assertFalse(h.dirty());
        assertEquals(4,h.delete(scene,nested,new LinkedHashSet<>(Arrays.asList(a,c,nested,other,root))));
        assertEquals(Collections.singletonList(b),root.children);
        assertTrue(b.children.isEmpty());
        assertEquals(1,root.data.get("Children").size);
        assertEquals(2,scene.nodes.size());
        assertFalse(scene.actors.containsKey(nested));
        assertNull(scene.nodes.get(child));
        assertSame(nested,h.step(false));
        assertFalse(h.dirty());
        assertEquals(Arrays.asList(a,b,c),root.children);
        assertEquals(Arrays.asList(b,c,a),LayerOrder.displayed(scene,root));
        assertSame(child,scene.actors.get(nested));
        assertSame(nested,scene.nodes.get(child));
        assertSame(other.data,b.data.get("Children").get(0));
        assertSame(root,h.step(true));
        assertEquals(2,scene.actors.size());
        assertEquals(1,scene.root.getChildren().size);
        assertSame(b.data,root.data.get("Children").get(0));
    }
}
