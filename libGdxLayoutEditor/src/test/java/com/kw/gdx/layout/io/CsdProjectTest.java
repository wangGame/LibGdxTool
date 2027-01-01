package com.kw.gdx.layout.io;

import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.LayoutFile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.w3c.dom.Document;
import static org.junit.Assert.*;

public class CsdProjectTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();

    @Test public void canvasSizeMatchesRootAndResourcesPerGroup() throws Exception {
        Path root = temp.newFolder("assets").toPath();
        Path out = temp.newFolder("out").toPath();
        Files.createDirectories(root.resolve("cocos/A&B"));
        Path dialog = Path.of("cocos/A&B/Dialog.json"), second = Path.of("cocos/Second.json");
        Path wide = Path.of("cocos/Landscape.json");
        LayoutDocument doc = LayoutDocument.blank(550, 1144);
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(10, 12, 2), "png", root.resolve("ui.png").toFile());
        doc.insert(doc.root, "image", "ui.png", "", 275, 572, 10, 12);
        new LayoutFile(doc, root).save(root.resolve(dialog), false);
        new LayoutFile(LayoutDocument.blank(550, 1144), root).save(root.resolve(second), false);
        new LayoutFile(LayoutDocument.blank(960, 640), root).save(root.resolve(wide), false);
        CsdProject.Result r = CsdProject.export(root, Arrays.asList(dialog, second, wide), out);
        assertTrue(r.errors.toString(), r.errors.isEmpty());
        assertEquals(2, r.projects.size());
        assertEquals(3, r.scenes);
        Path ccs = r.projects.get(0);
        Path dir = ccs.getParent();
        Document solution = parse(ccs);
        assertEquals(2, solution.getElementsByTagName("Project").getLength());
        assertTrue(Files.readString(ccs).contains("A&amp;B"));
        assertEquals("550 * 1144", size(ccs));
        assertEquals("960 * 640", size(r.projects.get(1)));
        assertTrue(Files.exists(dir.resolve("cocosstudio/ui.png")));
        assertFalse(Files.exists(r.projects.get(1).getParent().resolve("cocosstudio/ui.png")));
        org.w3c.dom.Node canvas = parse(dir.resolve("cocosstudio/cocos/A&B/Dialog.csd")).getElementsByTagName("Size").item(0);
        assertEquals("550", canvas.getAttributes().getNamedItem("X").getNodeValue());
        assertEquals("1144", canvas.getAttributes().getNamedItem("Y").getNodeValue());
        Files.writeString(ccs, "edited");
        CsdProject.Result again = CsdProject.export(root, Collections.singletonList(dialog), out);
        assertEquals("edited", Files.readString(ccs));
        assertNotEquals(ccs, again.projects.get(0));
        assertEquals("550 * 1144", size(again.projects.get(0)));
    }

    @Test public void noProjectInsideAssets() throws Exception {
        Path root = temp.newFolder("assets").toPath();
        assertThrows(java.io.IOException.class, () -> CsdProject.export(root, Collections.emptyList(), root));
    }

    private static String size(Path ccs) throws Exception {
        Path cfg = ccs.resolveSibling(ccs.getFileName().toString().replace(".ccs", ".cfg"));
        return parse(cfg).getElementsByTagName("SolutionSize").item(0).getAttributes().getNamedItem("Value").getNodeValue();
    }

    private static Document parse(Path xml) throws Exception {
        return DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(xml.toFile());
    }
}
