package com.kw.gdx.inspector.agent;

import com.kw.gdx.inspector.protocol.Snapshot;

/**
 * Only the render thread changes playback state. One queued step consumes one actual render.
 */
final class Playback {
    static final float STEP_SECONDS = 1f / 60;
    volatile boolean paused;
    private volatile int speed = 3;
    private int steps;
    private long frame;
    private Thread stepThread;

    void command(int command) {
        if (command == Snapshot.STEP) {
            paused = true;
            steps++;
        } else if (command == Snapshot.PAUSE || command == Snapshot.RESUME) {
            paused = command == Snapshot.PAUSE;
            steps = 0;
        } else if (command <= Snapshot.SPEED && command > Snapshot.SPEED - Snapshot.SPEEDS.length) {
            speed = Snapshot.SPEED - command;
        }
    }

    boolean advance() {
        if (paused) {
            if (steps == 0) return false;
            steps--;
            stepThread = Thread.currentThread();
        }
        frame++;
        return true;
    }

    void finish() {
        stepThread = null;
    }

    boolean pending() {
        return steps > 0;
    }

    float delta(float original) {
        if (!paused) return original * Snapshot.SPEEDS[speed];
        return Thread.currentThread() == stepThread ? STEP_SECONDS : 0;
    }

    float limit(float original) {
        return paused ? original : original * Snapshot.SPEEDS[speed];
    }

    void describe(Snapshot s) {
        s.paused = paused;
        s.frame = frame;
        s.speed = speed;
    }
}
