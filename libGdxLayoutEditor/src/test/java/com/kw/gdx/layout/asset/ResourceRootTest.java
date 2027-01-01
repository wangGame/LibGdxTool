package com.kw.gdx.layout.asset;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.LayoutDocument.Node;
import com.kw.gdx.layout.core.LayoutFile;
import com.kw.gdx.layout.core.Prefab;
import com.kw.gdx.layout.ui.LayoutBrowser;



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

    @Test public void replaceAndDeleteKeepSharedAndManualResources() throws Exception {
        Path base=temp.newFolder("assets").toPath(), path=base.resolve("scene.json");
        LayoutDocument doc=LayoutDocument.blank();
        doc.insert(doc.root,"a","old.png","",0,0,10,10);
        doc.insert(doc.root,"b","old.png","",0,0,10,10);
        doc.json.get("Content").get("Content").get("UsedResources")
                .addChild(new com.badlogic.gdx.utils.JsonValue("manual.png"));
        new LayoutFile(doc,base).save(path,false);
        doc=LayoutDocument.read(path);
        LayoutFile live=new LayoutFile(doc,base);
        doc.root.children.get(0).data.get("FileData").get("Path").set("new.png");
        live.save(path,true);
        assertEquals(Arrays.asList("manual.png","old.png","new.png"),
                new ManagerUIEditor(new FileHandle(path.toFile())).getResources());
        doc.detach(doc.root.children.get(1));
        live.save(path,true);
        assertEquals(Arrays.asList("manual.png","new.png"),
                new ManagerUIEditor(new FileHandle(path.toFile())).getResources());
    }

    @Test public void nestedRootedPrefabUsesAssetsBase() throws Exception {
        Path root=temp.newFolder("assets").toPath();
        Path target=Files.createDirectories(root.resolve("widgets/buttons")).resolve("button.json");
        LayoutDocument doc=LayoutDocument.blank();
        LayoutDocument.Node icon=doc.insert(doc.root,"icon","images/icon.png","",0,0,10,10);
        Prefab.save(icon,root,target,false);
        LayoutDocument copy=Prefab.load(target,doc,root.resolve("screens"),doc.root);
        assertEquals("../images/icon.png",copy.root.children.get(0).resource());
    }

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

    @Test public void portableProjectResolvesNestedLayoutsAndPreservesRootOnSaveAndMove() throws Exception {
        Path folder = temp.newFolder("cocos").toPath();
        Path images = Files.createDirectories(folder.resolve("images"));
        Path png = Files.createFile(images.resolve("icon.png"));
        Path dialog = Files.createDirectories(folder.resolve("GameObject")).resolve("Dialog.json");
        LayoutDocument doc = LayoutDocument.blank();
        doc.insert(doc.root, "icon", "images/icon.png", "", 1, 2, 10, 10);
        doc.json.addChild("ResourceRoot", new com.badlogic.gdx.utils.JsonValue("assets"));
        Files.writeString(dialog, doc.json.toJson(com.badlogic.gdx.utils.JsonWriter.OutputType.json));
        LayoutDocument loaded = LayoutDocument.read(dialog);
        assertEquals(folder, loaded.resourceBase());
        assertEquals(folder, loaded.resourceBase(folder));
        LayoutFile file = new LayoutFile(loaded, loaded.resourceBase(folder));
        file.save(dialog, true);
        assertEquals("assets", LayoutDocument.read(dialog).json.getString("ResourceRoot"));
        assertFalse(Files.readString(dialog).contains("../images/"));
        byte[] original = Files.readAllBytes(dialog);
        Path dest = Files.createDirectories(folder.resolve("widgets/nested")).resolve("Dialog.json");
        file.move(dest, false);
        assertArrayEquals(original, Files.readAllBytes(dest));
        assertEquals(folder, LayoutDocument.read(dest).resourceBase());
        Path out = temp.newFolder("export").toPath();
        com.kw.gdx.layout.io.FinalExport.Plan plan = com.kw.gdx.layout.io.FinalExport.plan(new AssetIndex(folder), out);
        assertTrue(plan.missing.toString(), plan.missing.isEmpty());
        assertTrue(plan.resources.containsKey(png));
        plan.write();
        assertEquals(out, LayoutDocument.read(out.resolve("widgets/nested/Dialog.json")).resourceBase());
        new ImageMove(new AssetIndex(folder), Collections.singletonList(png), folder);
        assertEquals("icon.png", LayoutDocument.read(dest).root.children.get(0).resource());
    }

    @Test public void explicitRootWorksEvenWithMissingImagesAndLegacyPathsStillUseLayoutFolder() throws Exception {
        Path folder = temp.newFolder("standalone").toPath();
        Path nested = Files.createDirectories(folder.resolve("widgets"));
        Path page = nested.resolve("empty.json");
        LayoutBrowser.createScene(page, 100, 200);
        LayoutDocument doc = LayoutDocument.read(page);
        assertEquals(nested, doc.resourceBase(folder));
        doc.json.addChild("ResourceRoot", new com.badlogic.gdx.utils.JsonValue("assets"));
        doc.insert(doc.root, "missing", "images/missing.png", "", 0, 0, 10, 10);
        assertEquals(folder, doc.resourceBase(folder));
        new LayoutFile(doc, doc.resourceBase(folder)).save(page, true);
        assertEquals("assets", LayoutDocument.read(page).json.getString("ResourceRoot"));
        assertEquals("images/missing.png", LayoutDocument.read(page).root.children.get(0).resource());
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
