package com.kw.gdx.layout;

import com.badlogic.gdx.files.FileHandle;
import com.ui.ManagerUIEditor;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import java.nio.file.*;
import java.util.*;
import static org.junit.Assert.*;

public class ResourceRootTest {
    @Rule public TemporaryFolder temp=new TemporaryFolder();

    @Test public void migrateMoveAndReopen() throws Exception {
        Path root=temp.newFolder("assets").toPath();
        Path from=Files.createDirectories(root.resolve("cocos/game"));
        Path to=Files.createDirectories(root.resolve("cocos/dialogs/nested"));
        LayoutDocument original=LayoutDocument.blank();
        original.insert(original.root,"bg","../../images/bg.png","",0,0,12,15);
        original.insert(original.root,"title","../font/title.fnt","",0,0,22,16);
        original.insert(original.root,"btn","buttons/btn.png","../../atlas/ui.atlas",0,0,33,10);
        Path source=from.resolve("UI.json"),target=to.resolve("UI.json");
        Files.write(source,new LayoutFile(original,from).encode(from));
        ManagerUIEditor legacy=new ManagerUIEditor(new FileHandle(source.toFile()));
        assertFalse(legacy.dirName.isEmpty());
        LayoutDocument doc=LayoutDocument.read(source);
        LayoutFile file=new LayoutFile(doc,doc.resourceBase());
        file.move(target,false);
        assertFalse(Files.exists(source));
        LayoutDocument migrated=LayoutDocument.read(target);
        assertEquals(root,migrated.resourceBase());
        assertEquals("images/bg.png",migrated.root.children.get(0).resource());
        assertEquals("cocos/font/title.fnt",migrated.root.children.get(1).resource());
        assertEquals("buttons/btn.png",migrated.root.children.get(2).data.get("FileData").getString("Path"));
        assertEquals("atlas/ui.atlas",migrated.root.children.get(2).data.get("FileData").getString("Plist"));
        ManagerUIEditor loaded=new ManagerUIEditor(new FileHandle(target.toFile()),"cocos/");
        assertEquals("",loaded.dirName);
        assertEquals("",loaded.filedir);
        assertEquals(Arrays.asList("images/bg.png","cocos/font/title.fnt","atlas/ui.atlas"),loaded.getResources());
        byte[] saved=Files.readAllBytes(target);
        file.move(source,false);
        assertArrayEquals(saved,Files.readAllBytes(source));
        file.save(source,true);
        assertArrayEquals(saved,Files.readAllBytes(source));
    }

    @Test public void collisionAndExternalChangePreserveBothFiles() throws Exception {
        Path root=temp.newFolder("assets").toPath();
        Path a=root.resolve("A.json"),b=root.resolve("B.json");
        LayoutBrowser.createScene(a,500,600);
        LayoutBrowser.createScene(b,400,300);
        LayoutDocument doc=LayoutDocument.read(a);
        LayoutFile file=new LayoutFile(doc,doc.resourceBase());
        try { file.move(b,false); fail(); } catch(FileAlreadyExistsException expected) {}
        assertEquals(400,LayoutDocument.read(b).width,0);
        Files.write(a,new byte[]{32},StandardOpenOption.APPEND);
        try { file.move(root.resolve("C.json"),true); fail(); } catch(java.io.IOException expected) {}
        assertTrue(Files.exists(a));
        assertFalse(Files.exists(root.resolve("C.json")));
    }
}
