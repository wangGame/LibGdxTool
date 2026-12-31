package com.kw.gdx.layout.ui;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonWriter;
import com.kw.gdx.layout.asset.AssetIndex.Art;
import java.nio.file.Path;
import java.nio.file.Paths;
import org.junit.Test;
import static org.junit.Assert.*;

public class LibraryViewTest {
    @Test public void starIdentityIncludesFolderAtlasAndRegion() {
        Path root = Paths.get("assets").toAbsolutePath();
        LibraryView view = new LibraryView();
        view.grid = true;
        view.level = 2;
        view.stars.add(LibraryView.key(root, Paths.get("font/a.fnt")));
        for (String pack : new String[]{"a/ui.plist","b/ui.plist"}) {
            for (String region : new String[]{"icon","icon2"})
                view.stars.add(LibraryView.key(root, new Art(root.resolve(pack), null, region, 0,0,0,0,false)));
        }
        LibraryView restored = LibraryView.read(new JsonReader().parse(view.json().toJson(JsonWriter.OutputType.json)));
        assertTrue(restored.grid);
        assertEquals(2, restored.level);
        assertEquals(5, restored.stars.size());
        assertEquals(view.stars, restored.stars);
        assertTrue(restored.stars.contains("font/a.fnt"));
        assertTrue(restored.renameFolder(Paths.get("a"), Paths.get("menu/icons")));
        assertTrue(restored.stars.contains("menu/icons/ui.plist\nicon"));
        assertTrue(restored.stars.contains("b/ui.plist\nicon"));
        assertFalse(restored.stars.contains("a/ui.plist\nicon"));
    }
}
