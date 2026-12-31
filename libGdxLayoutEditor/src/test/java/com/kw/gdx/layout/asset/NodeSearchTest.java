package com.kw.gdx.layout.asset;

import com.badlogic.gdx.utils.JsonValue;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.LayoutDocument.Node;
import com.kw.gdx.layout.core.LayoutFile;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import java.nio.file.*;
import java.util.Arrays;
import static org.junit.Assert.*;

public class NodeSearchTest {
    @Rule public TemporaryFolder folder = new TemporaryFolder();

    @Test public void disambiguateDuplicateNamesAndVerifyAfterReload() throws Exception {
        Path root = folder.newFolder().toPath();
        LayoutDocument doc = LayoutDocument.blank();
        doc.insert(doc.root, "item", "ui/other.png", "", 1,2,3,4);
        Node second = doc.insert(doc.root, "item", "ui/home.png", "", 1,2,3,4);
        second.data.addChild("ActionTag", new JsonValue(234));
        Node label = doc.insert(doc.root, "label", "ui/score.fnt", "", 1,2,3,4);
        label.data.get("LabelText").set("剩余时间");
        label.data.addChild("ActionTag", new JsonValue(-771683757));
        NodeSearch search = new NodeSearch(root);
        search.add(doc, null, "当前画布", 3);
        NodeSearch.Result hit = search.rows.get(2);
        assertEquals(3, hit.tab);
        assertSame(second, hit.locate(doc));
        assertTrue(hit.accepts(NodeSearch.terms(" IMAGE  UI\\Home #234   当前画布 ")));
        assertFalse(hit.accepts(NodeSearch.terms("item other")));
        assertFalse(hit.accepts(NodeSearch.terms("#23")));
        assertTrue(search.rows.get(3).accepts(NodeSearch.terms("bitmapfont 剩余")));
        assertTrue(search.rows.get(3).accepts(NodeSearch.terms("#-771683757")));
        assertFalse(search.rows.get(3).accepts(NodeSearch.terms("#-771")));
        second.data.get("ActionTag").set(99L, null);
        assertNull(hit.locate(doc));
    }

    @Test public void diskScanSkipsBrokenFileAndCanStop() throws Exception {
        Path root = folder.newFolder().toPath();
        Path file = root.resolve("panel.json");
        new LayoutFile(LayoutDocument.blank(), root).save(file, false);
        NodeSearch search = new NodeSearch(root);
        search.scan(Arrays.asList(Paths.get("absent.json"), file.getFileName()), () -> false);
        assertEquals(1, search.issues.size());
        assertEquals(1, search.rows.size());
        assertEquals(file, search.rows.get(0).file);
        assertNotNull(search.rows.get(0).locate(LayoutDocument.read(file)));
        search.scan(Arrays.asList(file.getFileName()), () -> true);
        assertEquals(1, search.rows.size());
    }

    @Test public void parentAndChildTermsNarrowSiblingMatches() throws Exception {
        Path root = folder.newFolder().toPath();
        LayoutDocument doc = LayoutDocument.blank();
        for (String name : Arrays.asList("HomePanel", "ScorePanel")) {
            Node parent = doc.insert(doc.root, name, null, "", 0,0,30,40);
            doc.insert(parent, "close", "icons/x.png", "", 0,0,15,15);
        }
        NodeSearch search = new NodeSearch(root);
        search.add(doc, null, "未命名", 0);
        String[] terms = NodeSearch.terms("scorepanel CLOSE image");
        assertFalse(search.rows.get(2).accepts(terms));
        assertTrue(search.rows.get(4).accepts(terms));
    }
}
