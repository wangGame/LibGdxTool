package com.kw.gdx.event.simpleevent;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;

public class EventManagerTest {
    /**
     * 保存接收到的参数
     */
    private static class RecordingListener extends EventListener<String> {
        final List<String> received = new ArrayList<String>();
        float updated;

        @Override public void listener(String value) {
            received.add(value);
        }

        @Override public void update(float dt) {
            updated += dt;
        }
    }

    @Test
    public void addSubmitAndRemoveListener() {
        EventManager bus = EventManager.createScoped();
        //校验是否会重复添加同一个对象  注意不是一个监听  而是同一对象
        RecordingListener listener = new RecordingListener();
        bus.addEventListener("coin", listener);
        bus.addEventListener("coin", listener);
        //校验个数
        assertEquals(1, bus.getListenerCount("coin"));
        //发送参数
        bus.submit("coin", "+10");
        //参数值
        assertEquals(Arrays.asList("+10"), listener.received);

        bus.removeEventListener("coin", listener);
        assertEquals(0, bus.getListenerCount("coin"));
        bus.submit("coin", "+20");
        assertEquals(Arrays.asList("+10"), listener.received);
    }

    @Test
    public void removeDuringDispatchDoesNotThrow() {
        EventManager bus = EventManager.createScoped();
        final int[] calls = {0};
        EventListener<String> selfRemoving = new EventListener<String>() {
            @Override public void listener(String value) {
                calls[0]++;
                bus.removeEventListener("once", this);
            }
        };
        bus.addEventListener("once", selfRemoving);
        bus.submit("once", "a");
        bus.submit("once", "b");
        assertEquals(1, calls[0]);
    }

    @Test
    public void updateAndClear() {
        EventManager bus = EventManager.createScoped();
        RecordingListener listener = new RecordingListener();
        bus.addEventListener("tick", listener);
        bus.update(0.5f);
        bus.update(0.25f);
        assertEquals(0.75f, listener.updated, 0.001f);
        bus.clear();
        assertEquals(0, bus.getListenerCount("tick"));
        bus.update(1f);
        assertEquals(0.75f, listener.updated, 0.001f);
    }

    @Test
    public void scopedBusesAreIsolated() {
        EventManager a = EventManager.createScoped();
        EventManager b = EventManager.createScoped();
        RecordingListener listener = new RecordingListener();
        a.addEventListener("msg", listener);
        b.submit("msg", "from-b");
        assertEquals(0, listener.received.size());
        a.submit("msg", "from-a");
        assertEquals(Arrays.asList("from-a"), listener.received);
    }
}
