package com.kw.gdx.inspector.agent;

import com.kw.gdx.inspector.protocol.Snapshot;
import org.junit.Test;
import static org.junit.Assert.*;

public class PlaybackTest {
    @Test public void stepsAreFixedAndConsumedOnceEvenAtFourTimesSpeed() {
        Playback clock = new Playback();
        assertTrue(clock.advance());
        clock.finish();
        clock.command(Snapshot.PAUSE);
        clock.command(Snapshot.SPEED - 6);
        assertFalse(clock.advance());
        assertEquals(0, clock.delta(.5f), 0);
        clock.command(Snapshot.STEP);
        clock.command(Snapshot.STEP);
        for (int i = 0; i < 2; i++) {
            assertTrue(clock.advance());
            assertEquals(1f / 60, clock.delta(.27f), 0);
            clock.finish();
            assertEquals(0, clock.delta(.01f), 0);
        }
        assertFalse(clock.advance());
        Snapshot state = new Snapshot();
        clock.describe(state);
        assertTrue(state.paused);
        assertEquals(3, state.frame);
        assertEquals(6, state.speed);
        clock.command(Snapshot.RESUME);
        assertTrue(clock.advance());
        assertEquals(4f / 60, clock.delta(1f / 60), .00001);
    }

    @Test public void stageCapScalesWithEachSpeedWithoutDoubleScaling() {
        Playback clock = new Playback();
        for (int i = 0; i < Snapshot.SPEEDS.length; i++) {
            clock.command(Snapshot.SPEED - i);
            for (float raw : new float[]{1f / 60, .08f}) {
                assertEquals(Math.min(raw, 1f / 30) * Snapshot.SPEEDS[i],
                    Math.min(clock.delta(raw), clock.limit(1f / 30)), .00001);
            }
        }
    }
}
