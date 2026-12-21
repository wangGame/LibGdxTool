package com.kw.gdx.layout.asset;
import com.kw.gdx.layout.asset.AtlasManifest;
import com.kw.gdx.layout.asset.ResourceReferences;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.LayoutFile;


import com.badlogic.gdx.utils.JsonValue;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;

import static org.junit.Assert.*;

public class ResourceReferencesTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();

    @Test public void matchesLiveChangesAndLegacyPathsWithoutDoubleCountingDisk() throws Exception {
        Path root = temp.newFolder("assets").toPath();
        Path sub = Files.createDirectories(root.resolve("screens"));
        Path file = sub.resolve("main.json");
        LayoutDocument doc = LayoutDocument.blank();
        doc.insert(doc.root,"icon","images/a.png","",0,0,1,1);
        doc.insert(doc.root,"icon","other/a.png","",0,0,1,1);
        new LayoutFile(doc, root).save(file,false);
        LayoutDocument live = LayoutDocument.read(file);
        live.root.children.get(0).data.get("FileData").get("Path").set("images/new.png");

        LayoutDocument legacy = LayoutDocument.blank();
        legacy.insert(legacy.root,"bg","../images/a.png","",0,0,1,1);
        Path other = sub.resolve("other.json");
        Files.write(other, new LayoutFile(legacy,sub).encode(sub));
        ResourceReferences old = new ResourceReferences(root, root.resolve("images/a.png"), null, Collections.emptyList());
        old.inspect(live,root,file,true);
        old.scan(Arrays.asList(root.relativize(file),root.relativize(other),root.resolve("broken.json")),file);
        assertEquals(1,old.issues.size());
        assertEquals(1,old.hits.size());
        assertEquals(other,old.hits.get(0).file);
        assertEquals("bg",old.hits.get(0).locate(LayoutDocument.read(other)).name);
        ResourceReferences next = new ResourceReferences(root,root.resolve("images/new.png"),null,Collections.emptyList());
        next.inspect(live,root,file,true);
        assertEquals(1,next.hits.size());
        assertSame(live.root.children.get(0),next.hits.get(0).locate(live));
        live.detach(live.root.children.get(0));
        assertNull(next.hits.get(0).locate(live));
    }

    @Test public void matchesEditableAtlasSourceWholeAtlasAndSingleRegion() throws Exception {
        Path root = temp.newFolder("assets").toPath();
        Path source = root.resolve("icon.png");
        ImageIO.write(new BufferedImage(8,8,BufferedImage.TYPE_INT_ARGB),"png",source.toFile());
        Path manifest = root.resolve("ui.atlas.json");
        AtlasManifest.create(manifest);
        String region = AtlasManifest.add(manifest,source,root).entry.region;
        LayoutDocument doc = LayoutDocument.blank();
        doc.insert(doc.root,"one",region+".png","ui.plist",0,0,1,1);
        doc.insert(doc.root,"two","other.png","ui.plist",0,0,1,1);
        for (Path query : Arrays.asList(source,manifest,root.resolve("ui.plist"))) {
            ResourceReferences refs = new ResourceReferences(root,query,null,Collections.singletonList(manifest));
            refs.inspect(doc,root,null,true);
            assertEquals(query.equals(source) ? 1 : 2, refs.hits.size());
        }
        ResourceReferences part = new ResourceReferences(root,root.resolve("ui.plist"),region,Collections.emptyList());
        part.inspect(doc,root,null,true);
        assertEquals(1,part.hits.size());
        assertSame(doc.root.children.get(0),part.hits.get(0).locate(doc));
    }

    @Test public void distinguishesFontNodesAndManualDependencies() throws Exception {
        Path root = temp.newFolder("assets").toPath();
        LayoutDocument doc = LayoutDocument.blank();
        doc.json.get("Content").get("Content").get("UsedResources").addChild(new JsonValue("title.fnt"));
        ResourceReferences refs = new ResourceReferences(root,root.resolve("title.fnt"),null,Collections.emptyList());
        refs.inspect(doc,root,null,true);
        assertNull(refs.hits.get(0).address);
        doc.insert(doc.root,"title","title.fnt","",0,0,1,1);
        refs.inspect(doc,root,null,true);
        assertEquals(2,refs.hits.size());
        assertEquals("title",refs.hits.get(1).locate(doc).name);
    }
}
