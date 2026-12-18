package com.kw.gdx.inspector.agent;

import com.kw.gdx.inspector.protocol.Edit;
import com.kw.gdx.inspector.protocol.Profile;
import com.kw.gdx.inspector.protocol.Snapshot;

import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.File;
import java.io.IOException;
import java.lang.instrument.Instrumentation;
import java.lang.management.ManagementFactory;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;

/**
 * The agent and the UI run in separate JVMs. Only the transport threads ever wait for I/O.
 */
public final class InspectorAgent {
    private static final ArrayBlockingQueue<Snapshot> pending = new ArrayBlockingQueue<>(1);
    static volatile boolean enabled;

    public static void premain(String options, Instrumentation instrumentation) {
        if (Boolean.getBoolean("kw.inspector.ui")) return;
        try {
            instrumentation.addTransformer(new SceneTransformer());
            enabled = true;
            daemon("Inspector connection", InspectorAgent::connect);
        } catch (Exception | LinkageError e) {
            System.err.println("[Inspector] Agent unavailable: " + e);
        }
    }

    static void publish(Snapshot snapshot) {
        pending.poll();
        pending.offer(snapshot);
    }

    private static Thread daemon(String name, Runnable task) {
        Thread thread = new Thread(task, name);
        thread.setDaemon(true);
        thread.start();
        return thread;
    }

    private static void connect() {
        try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            server.setSoTimeout(15000);
            String token = UUID.randomUUID().toString();
            File jar = new File(InspectorAgent.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            String java = new File(System.getProperty("java.home"), "bin/java").getAbsolutePath();
            Process ui = new ProcessBuilder(java, "-Dkw.inspector.ui=true", "-jar", jar.getAbsolutePath())
                    .redirectOutput(ProcessBuilder.Redirect.INHERIT)
                    .redirectError(ProcessBuilder.Redirect.INHERIT).start();
            // Pass the session key through the child's private stdin, not a command line.
            try (DataOutputStream init = new DataOutputStream(ui.getOutputStream())) {
                init.writeInt(server.getLocalPort());
                init.writeUTF(token);
                init.writeInt(processId());
            }
            try (Socket socket = server.accept()) {
                socket.setSoTimeout(5000);
                socket.setTcpNoDelay(true);
                DataInputStream input = new DataInputStream(socket.getInputStream());
                if (input.readInt() != Snapshot.VERSION || !token.equals(input.readUTF())) {
                    throw new IOException("Inspector handshake failed");
                }
                server.close();
                socket.setSoTimeout(0);
                System.out.println("[Inspector] UI connected to game PID " + processId());
                Thread sender = daemon("Inspector snapshots", () -> send(socket));
                try {
                    while (true) {
                        int command = input.readInt();
                        if (command <= Profile.OPEN && command >= Profile.WATCH)
                            FrameHooks.diagnostic(command, command == Profile.WATCH || command == Profile.UNLOAD ? input.readInt() : 0);
                        else if (command == Snapshot.EDIT) FrameHooks.edit(Edit.read(input), false);
                        else if (command == Snapshot.UNDO)
                            FrameHooks.edit(new Edit(input.readInt()), true);
                        else FrameHooks.command(command);
                        if (command == Snapshot.CLOSE) break;
                    }
                } finally {
                    sender.interrupt();
                }
            }
        } catch (EOFException ignored) {
            // The UI has exited.
        } catch (Exception | LinkageError e) {
            System.err.println("[Inspector] Disconnected: " + e);
        } finally {
            enabled = false;
            pending.clear();
        }
    }

    private static int processId() {
        try {
            return Integer.parseInt(ManagementFactory.getRuntimeMXBean().getName().split("@")[0]);
        } catch (NumberFormatException unavailable) {
            return 0;
        }
    }

    private static void send(Socket socket) {
        try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()))) {
            Profile sent = null;
            while (enabled) {
                Snapshot packet = pending.take();
                if (packet.profile == sent) packet.profile = null;
                else sent = packet.profile;
                packet.write(out);
                out.flush();
            }
        } catch (InterruptedException stop) {
            Thread.currentThread().interrupt();
        } catch (IOException disconnected) {
            System.err.println("[Inspector] Snapshot stream closed: " + disconnected);
        }
    }
}
