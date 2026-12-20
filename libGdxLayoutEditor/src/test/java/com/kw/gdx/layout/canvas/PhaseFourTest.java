package com.kw.gdx.layout.canvas;
import com.kw.gdx.layout.core.LayoutAnim.Mode;
import com.kw.gdx.layout.asset.AnimAssets.Sources;

import com.kw.gdx.layout.canvas.DeviceFrame;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.LayoutDocument.Node;
import com.kw.gdx.layout.core.Prefab;
import com.kw.gdx.layout.edit.LayoutAudit;



import com.badlogic.gdx.math.Rectangle;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import java.nio.file.*;
import static org.junit.Assert.*;

public class PhaseFourTest {
    @Rule public TemporaryFolder folder=new TemporaryFolder();

    @Test public void prefabRebasesAssetsAndCopiesDescendants() throws Exception {
        Path base=folder.newFolder("a").toPath(), dest=folder.newFolder("b").toPath();
        Path path=folder.newFolder("library").toPath().resolve("card.prefab");
        LayoutDocument doc=LayoutDocument.blank();
        Node group=doc.insert(doc.root,"Card",null,null,0,0,100,200);
        doc.insert(group,"Icon","icon.png","",4,5,55,55);
        doc.insert(group,"Caption","numbers.fnt","",4,5,55,55);
        doc.insert(group,"Bg","panel.png","skin.plist",4,5,55,55);
        Prefab.save(group,base,path,false);
        Node clone=Prefab.load(path,doc,dest,doc.root).root.children.get(0);
        assertEquals("Card_2",clone.name);
        assertEquals("Icon",clone.children.get(0).name);
        assertEquals("../a/icon.png",clone.children.get(0).resource());
        assertEquals("../a/numbers.fnt",clone.children.get(1).resource());
        assertEquals("../a/skin.plist",clone.children.get(2).data.get("FileData").getString("Plist"));
        assertEquals("panel.png",clone.children.get(2).data.get("FileData").getString("Path"));
        assertEquals("icon.png",group.children.get(0).resource());
        assertNotSame(group.children.get(0).data,clone.children.get(0).data);
        assertNotEquals(clone.data.getInt("ActionTag"),clone.children.get(0).data.getInt("ActionTag"));
    }

    @Test public void checksMissingAssetsAndDuplicateNames() {
        LayoutDocument doc=LayoutDocument.blank();
        doc.insert(doc.root,"Btn","a.png","",0,0,20,20);
        doc.insert(doc.root,"Btn","b.png","ui.plist",0,0,20,20);
        LayoutAudit audit=new LayoutAudit(folder.getRoot().toPath());
        audit.check(doc);
        assertEquals(2,audit.names.get("Btn").intValue());
        assertEquals(2,audit.issues.size());
        assertTrue(audit.issues.toString().contains("ui.plist"));
    }

    @Test public void onlyDirectCallsAreCounted() {
        LayoutAudit.Sources s=new LayoutAudit.Sources();
        s.scan("Game.java","// findActor(\"bad\")\n/* findActor(\"bad\") */\nroot.findActor ( \"ok\" );\n"+
            "findActor(\"no\"+i); String x=\"findActor(\\\"bad\\\")\";");
        assertEquals(1,s.hits.size());
        assertTrue(s.references("ok").get(0).endsWith("3"));
    }

    @Test public void deviceViewIsCentered() {
        Rectangle extend=new DeviceFrame(100,300,DeviceFrame.Mode.Extend).bounds(100,200);
        assertEquals(-50,extend.y,.001);
        assertEquals(300,extend.height,.001);
        Rectangle fill=new DeviceFrame(100,300,DeviceFrame.Mode.Fill).bounds(100,200);
        assertEquals(100/1.5,fill.width,.001);
        assertEquals(50,fill.x+fill.width*.5,.001);
    }
}
