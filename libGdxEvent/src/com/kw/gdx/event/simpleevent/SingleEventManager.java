package com.kw.gdx.event.simpleevent;

/**
 * 与 {@link EventManager} 行为一致的局部事件管理器（保留原类名以兼容已有代码）。
 * 推荐直接通过 {@link EventManager#createScoped()} 获取局部总线。
 */
public class SingleEventManager extends EventManager {
}
