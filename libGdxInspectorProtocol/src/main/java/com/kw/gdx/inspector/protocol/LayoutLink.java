package com.kw.gdx.inspector.protocol;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.Closeable;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Opt-in local Inspector endpoint. One short request per connection, independent of the agent stream.
 */
public final class LayoutLink implements Closeable {
    private static final String VERSION = "layout-1/" + Snapshot.VERSION;
    private final ServerSocket listener;
    private final String secret = UUID.randomUUID().toString();
    private final Consumer<Edit> dispatch;
    private volatile Snapshot latest;

    public LayoutLink(Snapshot first, Consumer<Edit> dispatch) throws IOException {
        this.dispatch = dispatch;
        latest = first;
        listener = new ServerSocket(0, 4, InetAddress.getLoopbackAddress());
        Thread server = new Thread(this::serve, "Inspector layout link");
        server.setDaemon(true);
        server.start();
    }

    // Only scene identifiers and local properties cross this boundary. No trace or profiler payload.
    private static void writeScene(DataOutputStream out, Snapshot s) throws IOException {
        Snapshot view = new Snapshot();
        view.screen = s.screen;
        view.frame = s.frame;
        view.paused = s.paused;
        view.selected = s.selected;
        view.type = s.type;
        view.title = s.title;
        view.rgba = s.rgba;
        view.visible = s.visible;
        view.touchable = s.touchable;
        view.rows.addAll(s.rows);
        Snapshot.Transform a = s.transform, b = view.transform;
        b.x = a.x;
        b.y = a.y;
        b.width = a.width;
        b.height = a.height;
        b.originX = a.originX;
        b.originY = a.originY;
        b.scaleX = a.scaleX;
        b.scaleY = a.scaleY;
        b.rotation = a.rotation;
        view.write(out);
    }

    /**
     * Null requests read, empty edits select, populated edits patch the currently selected Actor.
     */
    public static Snapshot exchange(String code, Edit request, Snapshot baseline) throws IOException {
        if (!code.matches("[0-9]{1,5}-[0-9a-f-]{36}"))
            throw new IOException("请粘贴 Inspector 生成的连接码");
        int port = Integer.parseInt(code.substring(0, code.indexOf('-')));
        if (port < 1 || port > 65535) throw new IOException("无效连接码");
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(InetAddress.getLoopbackAddress(), port), 1500);
            socket.setSoTimeout(3500);
            DataOutputStream out = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));
            out.writeUTF(VERSION);
            out.writeUTF(code.substring(code.indexOf('-') + 1));
            out.writeInt(request == null ? 0 : request.actor);
            if (request != null) {
                out.writeBoolean(!request.changes.isEmpty());
                if (!request.changes.isEmpty()) {
                    if (baseline == null || baseline.selected != request.actor)
                        throw new IOException("请重新对比");
                    request.validate();
                    request.write(out);
                    for (Edit.Field f : request.changes.keySet()) out.writeUTF(f.value(baseline));
                }
            }
            out.flush();
            DataInputStream in = new DataInputStream(new BufferedInputStream(socket.getInputStream()));
            String error = in.readUTF();
            if (!error.isEmpty()) throw new IOException(error);
            return Snapshot.read(in);
        }
    }

    public String code() {
        return listener.getLocalPort() + "-" + secret;
    }

    public void update(Snapshot data) {
        latest = data;
    }

    @Override
    public void close() throws IOException {
        listener.close();
    }

    private void serve() {
        while (!listener.isClosed()) {
            try (Socket socket = listener.accept()) {
                socket.setSoTimeout(2000);
                DataInputStream in = new DataInputStream(new BufferedInputStream(socket.getInputStream()));
                DataOutputStream out = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));
                if (!VERSION.equals(in.readUTF()) || !secret.equals(in.readUTF())) {
                    out.writeUTF("连接码或协议版本不匹配");
                } else {
                    try {
                        Snapshot data = latest;
                        int target = in.readInt();
                        if (target < 0) throw new IllegalArgumentException("无效的节点编号");
                        if (target > 0) {
                            Edit request = in.readBoolean() ? Edit.read(in) : new Edit(target);
                            if (request.actor != target || data.rows.stream().noneMatch(r -> r.id == target))
                                throw new IllegalArgumentException("运行时节点已离开场景");
                            if (!request.changes.isEmpty()) {
                                request.validate();
                                if (data.selected != target)
                                    throw new IllegalArgumentException("Inspector 选择已改变，请重新对比");
                                for (Edit.Field f : request.changes.keySet()) {
                                    if (!f.value(data).equals(in.readUTF()))
                                        throw new IllegalArgumentException(f.title + " 已改变，请暂停游戏后重新对比");
                                }
                            }
                            if (!listener.isClosed()) dispatch.accept(request);
                        }
                        out.writeUTF("");
                        writeScene(out, data);
                    } catch (IllegalArgumentException ex) {
                        out.writeUTF(ex.getMessage());
                    }
                }
                out.flush();
            } catch (IOException ignored) {
                /* Disconnected or invalid requests do not close the Inspector. */
            }
        }
    }
}
