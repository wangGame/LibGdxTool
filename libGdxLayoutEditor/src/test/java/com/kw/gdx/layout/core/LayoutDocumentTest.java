package com.kw.gdx.layout.core;
import com.kw.gdx.layout.asset.AssetIndex.Art;

import com.kw.gdx.layout.LayoutStudio;
import com.kw.gdx.layout.asset.AssetIndex;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.LayoutDocument.Node;



import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.List;

import static org.junit.Assert.*;

public class LayoutDocumentTest {
    @Rule public TemporaryFolder folder = new TemporaryFolder();

    private Path write(String name, String text) throws IOException {
        Path file = folder.getRoot().toPath().resolve(name);
        Files.createDirectories(file.getParent());
        return Files.write(file, text.getBytes(StandardCharsets.UTF_8));
    }

    @Test public void treePreservesDuplicateNamesAndSourceFieldsWithoutGraphics() throws IOException {
        Path file = write("assets/cocos/lv/Example.json",
            "{Content:{Content:{ObjectData:{Name:Scene,ctype:SingleNodeObjectData,Size:{X:720,Y:1280}," +
            "Children:[{Name:icon,ctype:ImageViewObjectData,Scale9Enable:true,CustomKey:123," +
            "FileData:{Plist:board.plist,Path:icon.png}},{Name:icon,ctype:TextBMFontObjectData," +
            "LabelBMFontFile_CNB:{Path:font.fnt}}]}}}}");
        LayoutDocument doc = LayoutDocument.read(file);
        assertEquals(720, doc.width, 0);
        assertEquals(1280, doc.height, 0);
        assertEquals(2, doc.root.children.size());
        Node a = doc.root.children.get(0), b = doc.root.children.get(1);
        assertEquals(a.name,b.name);
        assertNotSame(a,b);
        assertSame(doc.root,a.parent);
        assertEquals("NinePatch",a.kind());
        assertEquals(123,a.data.getInt("CustomKey"));
        assertEquals("board.plist  /  icon.png",a.resource());
        assertEquals("BitmapFont",b.kind());
        assertEquals("font.fnt",b.resource());
    }

    @Test public void insertUsesParentCoordinatesWithoutWritingToDisk() throws IOException {
        LayoutDocument blank = LayoutDocument.blank();
        Node group = blank.insert(blank.root,"controls",null,"",540,960,300,160);
        Node icon = blank.insert(group,"home","home.png","icons.plist",55,32,80,52);
        assertEquals("Group",group.kind());
        assertSame(group,icon.parent);
        assertSame(icon.data,group.data.get("Children").get(0));
        assertEquals(.5f,icon.data.get("AnchorPoint").getFloat("ScaleX"),0);
        assertEquals(55,icon.data.get("Position").getFloat("X"),0);
        assertEquals("icons.plist  /  home.png",icon.resource());
        assertNull(blank.file);
    }

    @Test public void projectAndAssetsGiveTheSameIndex() throws IOException {
        Path first = write("assets/cocos/Game.json","{}");
        write("assets/cocos/lv/Game.json","{}");
        write("assets/spine/animation.json","{}");
        write("assets/art/item.png","");
        write("assets/art/pack.plist","");
        write("assets/art/game.atlas","");
        AssetIndex project = new AssetIndex(folder.getRoot().toPath());
        AssetIndex assets = new AssetIndex(project.root);
        assertEquals(2,project.layouts.size());
        assertEquals(3,project.files.size());
        assertEquals(project.layouts,assets.layouts);
        assertEquals(project.root,LayoutStudio.assetRoot(first));
    }

    @Test public void atlasRegionsKeepCoordinatesAndPageWithoutOpenGL() throws IOException {
        Path atlas = write("atlas/icons.atlas", "icons.png\nsize: 100,100\nformat: RGBA8888\nfilter: Linear,Linear\n" +
            "repeat: none\nmenu\n  rotate: false\n  xy: 10,12\n  size: 24,32\n  orig: 24,32\n  offset: 0,0\n  index: -1\n");
        List<AssetIndex.Art> regions = AssetIndex.regions(atlas);
        assertEquals(1,regions.size());
        AssetIndex.Art art = regions.get(0);
        assertEquals("menu", art.title());
        assertEquals(atlas.resolveSibling("icons.png"),art.page);
        assertEquals(10,art.x);
        assertEquals(32,art.h);
    }

    @Test(expected = IllegalArgumentException.class) public void nonLayoutJsonFailsClearly() throws IOException {
        LayoutDocument.read(write("other.json","{name:other}"));
    }
}
