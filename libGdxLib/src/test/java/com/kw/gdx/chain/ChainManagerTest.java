package com.kw.gdx.chain;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ChainManagerTest {
    private static class RecordingTask implements BaseChainTask {
        private final String name;
        private final List<String> log;
        private ChainManager manager;
        private final boolean autoFinish;

        RecordingTask(String name, List<String> log, boolean autoFinish) {
            this.name = name;
            this.log = log;
            this.autoFinish = autoFinish;
        }

        @Override public void runTask() {
            log.add(name);
            if (autoFinish) finish();
        }

        @Override public void finish() {
            manager.taskFinish();
        }

        @Override public void setChainManager(ChainManager chainManager) {
            this.manager = chainManager;
        }
    }

    @Test
    public void executesTasksInOrderAndCallsEndRunnable() {
        List<String> log = new ArrayList<String>();
        List<String> ended = new ArrayList<String>();
        ChainManager chain = new ChainManager()
                .addTask(new RecordingTask("a", log, true))
                .addTask(new RecordingTask("b", log, true))
                .endRunnable(() -> ended.add("done"));
        chain.execute();
        assertEquals(Arrays.asList("a", "b"), log);
        assertEquals(Arrays.asList("done"), ended);
        assertTrue(chain.isFinished());
        assertFalse(chain.isRunning());
    }

    @Test
    public void cancelStopsRemainingTasks() {
        List<String> log = new ArrayList<String>();
        ChainManager chain = new ChainManager()
                .addTask(new RecordingTask("a", log, false))
                .addTask(new RecordingTask("b", log, true));
        chain.execute();
        chain.cancel();
        chain.taskFinish();
        assertEquals(Arrays.asList("a"), log);
        assertTrue(chain.isFinished());
    }

    @Test
    public void resetAllowsReExecution() {
        List<String> log = new ArrayList<String>();
        ChainManager chain = new ChainManager()
                .addTask(new RecordingTask("a", log, true));
        chain.execute();
        chain.reset();
        chain.execute();
        assertEquals(Arrays.asList("a", "a"), log);
    }
}
