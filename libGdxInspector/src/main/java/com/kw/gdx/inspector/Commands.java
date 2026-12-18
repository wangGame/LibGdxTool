package com.kw.gdx.inspector;

import com.kw.gdx.inspector.protocol.Edit;
import com.kw.gdx.inspector.protocol.Snapshot;

import java.io.DataOutputStream;
import java.io.IOException;
import java.util.function.IntConsumer;

/**
 * All writes originate on the Swing event thread.
 */
final class Commands implements IntConsumer {
    private final DataOutputStream output;
    private final Runnable disconnected;

    Commands(DataOutputStream output, Runnable disconnected) {
        this.output = output;
        this.disconnected = disconnected;
    }

    @Override
    public void accept(int code) {
        send(code, null);
    }

    void diagnostic(int code, int id) {
        try {
            output.writeInt(code);
            output.writeInt(id);
            output.flush();
        } catch (IOException failure) {
            disconnected.run();
        }
    }

    void send(int code, Edit edit) {
        try {
            output.writeInt(code);
            if (code == Snapshot.EDIT) edit.write(output);
            if (code == Snapshot.UNDO) output.writeInt(edit.actor);
            output.flush();
        } catch (IOException failure) {
            disconnected.run();
        }
    }
}
