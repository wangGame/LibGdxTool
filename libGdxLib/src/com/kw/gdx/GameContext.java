package com.kw.gdx;

import com.badlogic.gdx.utils.Disposable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * One context per Game instance. Use it on the game thread.
 *
 * 之前一直在寻找一种非常好的实现管理的方式，这种应该是我最喜欢的的，点赞
 */
public final class GameContext implements Disposable {
    private static GameContext current;

    /**
     * Starts a new game session. The previous Game still owns its cleanup.
     *
     * 进入游戏执行一次
     */
    public static synchronized GameContext start() {
        current = new GameContext();
        return current;
    }

    /**
     * 获取当前的
     * @return
     */
    public static synchronized GameContext current() {
        if (current == null) {
            throw new IllegalStateException("No active GameContext");
        }
        return current;
    }

    /**
     * 释放
     * @param context
     */
    private static synchronized void clearCurrent(GameContext context) {
        if (current == context) {
            current = null;
        }
    }

    private GameContext() {
    }

    public interface Factory<T> {
        T create();
    }

    private final Map<Class<?>, Factory<?>> factories = new HashMap<Class<?>, Factory<?>>();
    private final List<Disposable> owned = new ArrayList<Disposable>();
    private final Map<Disposable, Boolean> ownedInstances = new IdentityHashMap<Disposable, Boolean>();
    private boolean disposed;

    /**
     * The caller owns the objects created by the factory.
     * 通过工厂自己创建
     */
    public <T> void bind(Class<T> type, Factory<? extends T> factory) {
        checkOpen();
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(factory, "factory");
        if (factories.containsKey(type)) {
            throw new IllegalArgumentException("Already bound: " + type.getName());
        }
        factories.put(type, factory);
    }

    /**
     * Shares one instance in this context and owns its disposal if applicable.
     *
     * 绑定单例
     */
    public <T> void bindSingleton(Class<T> type, final T instance) {
        Objects.requireNonNull(instance, "instance");
        bind(type, new Factory<T>() {
            @Override
            public T create() {
                return instance;
            }
        });
        /**
         * 对于 Disposable 的实例，GameContext 会负责释放它们的资源。
         */
        if (instance instanceof Disposable) {
            Disposable resource = (Disposable) instance;
            if (ownedInstances.put(resource, Boolean.TRUE) == null) {
                owned.add(resource);
            }
        }
    }

    /**
     * 获取绑定的实例
     * @param type
     * @param <T>
     * @return
     */
    public <T> T get(Class<T> type) {
        checkOpen();
        Factory<?> factory = factories.get(type);
        if (factory == null) {
            throw new IllegalArgumentException("No binding for " + type.getName());
        }
        return type.cast(factory.create());
//        return type.cast(Objects.requireNonNull(factory.create(), type.getName()));
    }
//    public <T> T get(Class<T> type) {
//        checkOpen();
//        Objects.requireNonNull(type, "type");
//        Factory<?> factory = factories.get(type);
//        if (factory == null) {
//            throw new IllegalArgumentException("No binding for " + type.getName());
//        }
//        return type.cast(Objects.requireNonNull(factory.create(), type.getName()));
//    }


    @Override
    public void dispose() {
        if (disposed) {
            return;
        }
        disposed = true;
        clearCurrent(this);
        factories.clear();
        RuntimeException failure = null;
        try {
            for (int i = owned.size() - 1; i >= 0; i--) {
                try {
                    owned.get(i).dispose();
                } catch (RuntimeException error) {
                    if (failure == null) {
                        failure = new IllegalStateException("Failed to dispose game services");
                    }
                    failure.addSuppressed(error);
                }
            }
        } finally {
            owned.clear();
            ownedInstances.clear();
        }
        if (failure != null) {
            throw failure;
        }
    }

    /**
     * 检查是否已经释放
     */
    private void checkOpen() {
        if (disposed) {
            throw new IllegalStateException("GameContext has been disposed");
        }
    }
}
