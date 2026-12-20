package com.kw.gdx.layout.ui;
import com.kw.gdx.layout.core.History;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.LayoutDocument.Node;
import com.kw.gdx.layout.ui.RuntimeDiff;



import com.badlogic.gdx.scenes.scene2d.Actor;
import com.kw.gdx.inspector.protocol.*;
import org.junit.Test;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import static com.kw.gdx.inspector.protocol.Edit.Field.*;
import static org.junit.Assert.*;

public class RuntimeDiffTest {
    private final LayoutDocument doc=LayoutDocument.blank();
    private final Node group=doc.insert(doc.root,"Panel",null,null,0,0,100,100);
    private final Node node=doc.insert(group,"Btn",null,null,50,25,100,50);
    private final Actor actor=new Actor();
    private final Snapshot live=new Snapshot();

    public RuntimeDiffTest() {
        actor.setSize(100,50);
        actor.setOrigin(50,25);
        live.rows.add(row(1,0,"Stage"));
        live.rows.add(row(2,1,"Panel"));
        live.rows.add(row(3,2,"Btn"));
        live.rows.add(row(4,1,"Btn"));
        live.selected=3;
        live.rgba="#112233FF";
        live.transform.x=20;
        live.transform.y=30;
        live.transform.width=200;
        live.transform.height=80;
        live.transform.originX=50;
        live.transform.originY=20;
        live.transform.rotation=-30;
        live.transform.scaleX=live.transform.scaleY=1;
    }

    private Snapshot.Row row(int id,int parent,String name) {
        return new Snapshot.Row(id,parent,name,"Group",false,0,0);
    }

    @Test public void matchBySuffixAndRejectTies() {
        doc.insert(doc.root,"Btn",null,null,0,0,1,1);
        RuntimeDiff diff=new RuntimeDiff(node,actor,live);
        assertEquals(3,diff.runtimeMatch());
        assertSame(node,diff.layoutMatch());
        live.rows.add(row(5,2,"Btn"));
        doc.insert(group,"Btn",null,null,0,0,1,1);
        diff=new RuntimeDiff(node,actor,live);
        assertEquals(0,diff.runtimeMatch());
        assertNull(diff.layoutMatch());
    }

    @Test public void importOnlySelectedValuesAndUndoExactly() {
        com.badlogic.gdx.utils.JsonValue position=node.data.get("Position"),anchor=node.data.get("AnchorPoint");
        RuntimeDiff diff=new RuntimeDiff(node,actor,live);
        History history=new History();
        history.edit(node,actor,diff.before,diff.pull(EnumSet.of(X,ROTATION,ANCHOR_Y)));
        assertEquals(20,actor.getX(),0);
        assertEquals(0,actor.getY(),0);
        assertEquals(100,actor.getWidth(),0);
        assertEquals(70,node.data.get("Position").getFloat("X"),0);
        assertEquals(12.5,node.data.get("Position").getFloat("Y"),0);
        assertEquals(30,node.data.getFloat("Rotation"),0);
        assertTrue(actor.isVisible());
        history.step(false);
        assertSame(position,node.data.get("Position"));
        assertSame(anchor,node.data.get("AnchorPoint"));
        assertFalse(node.data.has("Rotation"));
        assertFalse(history.dirty());
        assertEquals(0,actor.getX(),0);
        assertEquals(25,actor.getOriginY(),0);
        history.step(true);
        assertEquals(-30,actor.getRotation(),0);
    }

    @Test public void socketRoundTripSelectAndPatch() throws Exception {
        AtomicReference<Edit> last=new AtomicReference<>();
        live.history="private trace";
        try(LayoutLink link=new LayoutLink(live,last::set)) {
            Snapshot initial=LayoutLink.exchange(link.code(),null,null);
            assertEquals("",initial.history);
            assertEquals(4,initial.rows.size());
            LayoutLink.exchange(link.code(),new Edit(4),null);
            assertEquals(4,last.get().actor);
            assertTrue(last.get().changes.isEmpty());
            Edit patch=new RuntimeDiff(node,actor,initial).push(EnumSet.of(WIDTH,COLOR));
            LayoutLink.exchange(link.code(),patch,initial);
            assertEquals(EnumSet.of(WIDTH,ANCHOR_X,COLOR),last.get().changes.keySet());
            assertEquals("0.25",last.get().changes.get(ANCHOR_X));
            assertEquals("#FFFFFFFF",last.get().changes.get(COLOR));
        }
    }

    @Test public void refusesStaleValuesWrongSelectionAndInvalidSession() throws Exception {
        try(LayoutLink link=new LayoutLink(live,e -> fail("unexpected write"))) {
            Snapshot initial=LayoutLink.exchange(link.code(),null,null);
            Edit patch=new RuntimeDiff(node,actor,initial).push(EnumSet.of(X));
            live.transform.x=99;
            link.update(live);
            reject(link.code(),patch,initial);
            live.selected=4;
            live.transform.x=20;
            link.update(live);
            reject(link.code(),patch,initial);
            String fake=link.code().split("-")[0]+"-"+UUID.randomUUID();
            reject(fake,null,null);
            assertEquals(4,LayoutLink.exchange(link.code(),null,null).selected);
        }
    }

    private void reject(String code,Edit edit,Snapshot baseline) {
        try { LayoutLink.exchange(code,edit,baseline); fail("expected refusal"); }
        catch(IOException expected) { assertNotNull(expected.getMessage()); }
    }
}
