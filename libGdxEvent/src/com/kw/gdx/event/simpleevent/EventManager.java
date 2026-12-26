package com.kw.gdx.event.simpleevent;

import java.util.ArrayList;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 简单事件总线。getInstance() 为跨屏全局总线；createScoped() 可创建随屏幕销毁的局部总线。
 * 线程安全：监听列表的增删与派发互不干扰，允许在回调中注销监听。
 */
public class EventManager {
    private final Map<String, ArrayList<EventListener>> listeners = new ConcurrentHashMap<String, ArrayList<EventListener>>();

    public static EventManager getInstance() {
        return Singleton.getInstance(EventManager.class);
    }

    /** 创建独立的局部事件总线（例如每个 Screen 一个，切屏时直接 clear）。 */
    public static EventManager createScoped() {
        return new EventManager();
    }

    public <T> void addEventListener(String name, EventListener<T> eventListener) {
        if (name == null || eventListener == null) {
            return;
        }
        ArrayList<EventListener> eventListeners = listeners.get(name);
        if (eventListeners == null) {
            eventListeners = new ArrayList<EventListener>();
            ArrayList<EventListener> existing = listeners.putIfAbsent(name, eventListeners);
            if (existing != null) {
                eventListeners = existing;
            }
        }
        synchronized (eventListeners) {
            if (!eventListeners.contains(eventListener)) {
                eventListeners.add(eventListener);
            }
        }
    }

    /** 注销单个监听；回调中调用也安全。 */
    public void removeEventListener(String name, EventListener<?> eventListener) {
        if (name == null || eventListener == null) {
            return;
        }
        ArrayList<EventListener> eventListeners = listeners.get(name);
        if (eventListeners == null) {
            return;
        }
        synchronized (eventListeners) {
            eventListeners.remove(eventListener);
            if (eventListeners.isEmpty()) {
                listeners.remove(name, eventListeners);
            }
        }
    }

    /** 注销某事件名下的全部监听。 */
    public void clear(String name) {
        if (name == null) {
            return;
        }
        listeners.remove(name);
    }

    /** 清空全部监听（例如屏幕退出时释放局部总线）。 */
    public void clear() {
        listeners.clear();
    }

    public int getListenerCount(String name) {
        ArrayList<EventListener> eventListeners = listeners.get(name);
        if (eventListeners == null) {
            return 0;
        }
        synchronized (eventListeners) {
            return eventListeners.size();
        }
    }

    private ArrayList<EventListener> snapshot(String name) {
        ArrayList<EventListener> eventListeners = listeners.get(name);
        if (eventListeners == null) {
            return null;
        }
        synchronized (eventListeners) {
            if (eventListeners.isEmpty()) {
                return null;
            }
            return new ArrayList<EventListener>(eventListeners);
        }
    }

    public <T> void submit(String name, T t) {
        ArrayList<EventListener> eventListeners = snapshot(name);
        if (eventListeners != null) {
            for (EventListener eventListener : eventListeners) {
                eventListener.listener(t);
            }
        }
    }

    public <T> void submit(String keyName, SubTaskManager<T> subTaskManager) {
        ArrayList<EventListener> eventListeners = snapshot(keyName);
        if (eventListeners != null) {
            for (EventListener eventListener : eventListeners) {
                eventListener.addSubTaskManagers(subTaskManager);
            }
        }
    }

    public void update(float dt) {
        if (listeners.isEmpty()) {
            return;
        }
        for (ArrayList<EventListener> value : listeners.values()) {
            ArrayList<EventListener> snapshot;
            synchronized (value) {
                snapshot = new ArrayList<EventListener>(value);
            }
            for (EventListener delayEventListener : snapshot) {
                delayEventListener.update(dt);
            }
        }
    }
}
