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
        //一个类型只能绑一个
        context.bind(String.class, new GameContext.Factory<String>() {
            @Override
            public String create() {
                return "service-" + count.incrementAndGet();
            }
        });
//        context.bind(String.class, () -> "service-" + count.incrementAndGet());
        assertEquals("service-1", context.get(String.class));
        assertEquals("service-2", context.get(String.class));
        assertEquals("service-3", context.get(String.class));
        assertEquals("service-4", context.get(String.class));
        assertEquals("service-5", context.get(String.class));

        context.dispose();
    }

    @Test
    public void bindSingletonDisposesOwnedInstancesOnce() {
        GameContext context = GameContext.start();
        Service service = new Service();
        //绑定单例
        context.bindSingleton(Service.class, service);
        assertSame(service, context.get(Service.class));
        //dispose一次会加1，它执行了两次，防止了重复dispose
        context.dispose();
        context.dispose();
        assertEquals(1, service.disposals.get());
    }

    /**
     * 只可以注册一次
     */
    @Test
    public void duplicateBindingIsRejected() {
        GameContext context = GameContext.start();
        context.bind(String.class, () -> "a");
        try {
            context.bind(String.class, () -> "b");
            fail("Expected IllegalArgumentException");
        } catch (IllegalArgumentException expected) {
            // ok
            expected.printStackTrace();
        } finally {
            context.dispose();
        }
    }

    /**
     * 使用已释放的上下文会抛出异常
     */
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
