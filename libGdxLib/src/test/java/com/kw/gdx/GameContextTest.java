package com.kw.gdx;

import com.badlogic.gdx.utils.Disposable;
import org.junit.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.fail;

public class GameContextTest {
    public static class Service implements Disposable {
        final AtomicInteger disposals = new AtomicInteger();
        @Override public void dispose() { disposals.incrementAndGet(); }
    }

    @Test
    public void bindAndGetFactoryCreatesEachTime() {
        GameContext context = GameContext.start();
        AtomicInteger count = new AtomicInteger();
        context.bind(String.class, () -> "service-" + count.incrementAndGet());
        assertEquals("service-1", context.get(String.class));
        assertEquals("service-2", context.get(String.class));
        context.dispose();
    }

    @Test
    public void bindSingletonDisposesOwnedInstancesOnce() {
        GameContext context = GameContext.start();
        Service service = new Service();
        context.bindSingleton(Service.class, service);
        assertSame(service, context.get(Service.class));
        context.dispose();
        context.dispose();
        assertEquals(1, service.disposals.get());
    }

    @Test
    public void duplicateBindingIsRejected() {
        GameContext context = GameContext.start();
        context.bind(String.class, () -> "a");
        try {
            context.bind(String.class, () -> "b");
            fail("Expected IllegalArgumentException");
        } catch (IllegalArgumentException expected) {
            // ok
        } finally {
            context.dispose();
        }
    }

    @Test
    public void useAfterDisposeThrows() {
        GameContext context = GameContext.start();
        context.dispose();
        try {
            context.get(String.class);
            fail("Expected IllegalStateException");
        } catch (IllegalStateException expected) {
            // ok
        }
    }
}
