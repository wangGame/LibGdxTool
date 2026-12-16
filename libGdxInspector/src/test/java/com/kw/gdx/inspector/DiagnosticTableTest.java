package com.kw.gdx.inspector;

import com.kw.gdx.inspector.protocol.Profile;
import org.junit.Test;
import java.util.List;
import static org.junit.Assert.*;

public class DiagnosticTableTest {
    @Test public void replacementAtSamePathDoesNotReuseOldUnloadToken() {
        Profile old = new Profile(), now = new Profile();
        old.assets.add(new String[]{"1","M1","image","Texture","1","","",""});
        old.assets.add(new String[]{"2","M1","atlas","Atlas","2","","",""});
        now.assets.add(new String[]{"3","M1","image","Texture","1","","",""});
        now.assets.add(new String[]{"2","M1","atlas","Atlas","1","","",""});
        List<String[]> diff = DiagnosticTable.compare(now, old);
        assertEquals("新增", diff.get(0)[0]);
        assertEquals("3", diff.get(0)[8]);
        assertEquals("2 → 1", diff.get(1)[0]);
        assertEquals("移除", diff.get(2)[0]);
        assertEquals("", diff.get(2)[8]);
        assertEquals("1", old.assets.get(0)[0]);
    }
}
