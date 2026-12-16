package com.kw.gdx.inspector;

import com.kw.gdx.inspector.protocol.Snapshot;

import javax.swing.SwingUtilities;
import java.io.*;
import java.net.InetAddress;
import java.net.Socket;
import java.util.concurrent.atomic.AtomicReference;

/** Separate UI process. The classpath needs neither the game nor a LibGDX backend. */
public final class InspectorMain {
    private static InspectorWindow window;

    public static void main(String[] args) throws IOException {
        DataInputStream init = new DataInputStream(System.in);
        int port = init.readInt();
        String key = init.readUTF();
        int pid = init.readInt();
        AtomicReference<Snapshot> latest = new AtomicReference<>();
        try (Socket socket = new Socket(InetAddress.getLoopbackAddress(), port)) {
            socket.setTcpNoDelay(true);
            DataOutputStream output = new DataOutputStream(socket.getOutputStream());
            output.writeInt(Snapshot.VERSION);
            output.writeUTF(key);
            DataInputStream input = new DataInputStream(new BufferedInputStream(socket.getInputStream()));
            Snapshot first = Snapshot.read(input);
            SwingUtilities.invokeLater(() -> {
                window = new InspectorWindow(first, pid, latest, command -> {
                    try {
                        output.writeInt(command);
                    } catch (IOException disconnected) {
                        window.dispose();
                    }
                });
                window.open(first, pid);
            });
            while (true) latest.set(Snapshot.read(input));
        } catch (EOFException end) {
            // Game shutdown.
        } finally {
            SwingUtilities.invokeLater(() -> {
                if (window != null) window.dispose();
                // An active Swing timer can keep AWT alive after a native child window was detached.
                // Only terminate the dedicated process created by InspectorAgent.
                if (Boolean.getBoolean("kw.inspector.ui")) System.exit(0);
            });
        }
    }
}
