package com.kw.gdx.inspector.protocol;

import org.junit.Test;

import java.io.*;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;

import static org.junit.Assert.*;

public class SnapshotTest {
    @Test public void playbackAndEditMessagesKeepTheirBoundaries() throws IOException {
        Snapshot s = new Snapshot();
        s.frame = 5023;
        s.paused = true;
        s.dragging = true;
        s.moveSerial = 12;
        s.speed = 6;
        s.editActor = s.undoActor = 11;
        s.feedback = "已应用";
        s.visible = true;
        s.parentBlocked = true;
        Edit edit = new Edit(11);
        edit.changes.put(Edit.Field.ANCHOR_X, ".5");
        edit.changes.put(Edit.Field.VISIBLE, "否");
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        s.write(out);
        edit.write(out);
        out.writeInt(Snapshot.STEP);
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()));
        Snapshot result = Snapshot.read(in);
        assertEquals(5023, result.frame);
        assertTrue(result.dragging);
        assertEquals(12, result.moveSerial);
        assertEquals(6, result.speed);
        assertEquals(11, result.undoActor);
        assertTrue(result.paused && result.visible && result.parentBlocked);
        assertEquals("已应用", result.feedback);
        Edit copy = Edit.read(in);
        copy.validate();
        assertEquals(11, copy.actor);
        assertEquals(edit.changes, copy.changes);
        assertEquals(Snapshot.STEP, in.readInt());
    }

    @Test(timeout = 5000) public void twoFramesAndSelectionRoundTripOnLoopback() throws IOException {
        InetAddress address = InetAddress.getLoopbackAddress();
        try (ServerSocket server = new ServerSocket(0, 1, address);
             Socket ui = new Socket(address, server.getLocalPort());
             Socket game = server.accept()) {
            ui.setSoTimeout(2000);
            game.setSoTimeout(2000);
            Snapshot first = new Snapshot();
            first.window = 0xABCDE12345678L;
            first.width = 800;
            first.height = 600;
            first.rows.add(new Snapshot.Row(4, 0, "根节点", "Group", false, 0, 0));
            first.rows.add(new Snapshot.Row(7, 4, "太阳", "Image", true, 1, 2));
            first.selected = 7;
            first.history = "Action  完成";
            first.recent = "注册  Screen.java:13";
            first.listenerEvents = "touchDown";
            first.paths = "捕获  root\n目标  太阳";
            first.transform.rotation = 25;
            first.transform.width = 200;
            first.transform.originX = 40;
            first.transform.pivotY = 62.5f;
            first.transform.pivotOffscreen = true;
            first.rgba = "#FFAB36CC";
            DataOutputStream out = new DataOutputStream(game.getOutputStream());
            first.write(out);
            new Snapshot().write(out);
            DataInputStream in = new DataInputStream(ui.getInputStream());
            Snapshot result = Snapshot.read(in);
            assertEquals(first.window, result.window);
            assertEquals(first.history, result.history);
            assertEquals(first.recent, result.recent);
            assertEquals(first.listenerEvents, result.listenerEvents);
            assertEquals(first.paths, result.paths);
            assertEquals(4, result.rows.get(1).parent);
            assertTrue(result.rows.get(1).hidden);
            assertEquals("太阳", result.rows.get(1).name);
            assertEquals(25f, result.transform.rotation, 0);
            assertEquals(0.2f, result.transform.anchorX(), 0);
            assertEquals(62.5f, result.transform.pivotY, 0);
            assertTrue(result.transform.pivotOffscreen);
            assertEquals("#FFAB36CC", result.rgba);
            assertEquals(2, result.rows.get(1).listeners);
            assertEquals(1, result.rows.get(1).actions);
            assertTrue(Snapshot.read(in).rows.isEmpty());
            new DataOutputStream(ui.getOutputStream()).writeInt(result.selected);
            assertEquals(7, new DataInputStream(game.getInputStream()).readInt());
        }
    }

    @Test(expected = IOException.class) public void rejectsInvalidRowCount() throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        new Snapshot().write(new DataOutputStream(buffer));
        byte[] bytes = buffer.toByteArray();
        bytes[bytes.length - 4] = 0x7f;
        Snapshot.read(new DataInputStream(new ByteArrayInputStream(bytes)));
    }
}
