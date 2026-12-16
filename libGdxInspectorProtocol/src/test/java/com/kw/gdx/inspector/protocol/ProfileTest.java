package com.kw.gdx.inspector.protocol;

import org.junit.Test;
import java.io.*;
import static org.junit.Assert.*;

public class ProfileTest {
    @Test public void optionalProfileDoesNotShiftFollowingFields() throws IOException {
        Snapshot s = new Snapshot();
        s.selected = 77;
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        s.write(out);
        s.profile = new Profile();
        s.profile.heap = 8L << 30;
        s.profile.p95 = 20.5;
        s.profile.assets.add(new String[]{"1","M1","图片","Texture","2","10 × 10","1",""});
        s.profile.watches.add(new String[]{"等待复查","Actor","button","Home","4","0"});
        s.write(out);
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()));
        assertNull(Snapshot.read(in).profile);
        Snapshot copy = Snapshot.read(in);
        assertEquals(77, copy.selected);
        assertEquals(s.profile.heap, copy.profile.heap);
        assertEquals(20.5, copy.profile.p95, 0);
        assertArrayEquals(s.profile.assets.get(0), copy.profile.assets.get(0));
        assertArrayEquals(s.profile.watches.get(0), copy.profile.watches.get(0));
        assertEquals(0, in.available());
    }

    @Test(expected = IOException.class) public void rejectsOversizedWatchCount() throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        new Profile().write(new DataOutputStream(bytes));
        byte[] data = bytes.toByteArray();
        data[data.length - 4] = 1;
        Profile.read(new DataInputStream(new ByteArrayInputStream(data)));
    }
}
