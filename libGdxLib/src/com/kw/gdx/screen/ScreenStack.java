package com.kw.gdx.screen;

import com.badlogic.gdx.Screen;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;

/**
 * 统一屏幕栈：push / pop / replace / popTo + 参数传递 + 转场动画 + 返回键默认处理。
 * 栈内非顶层屏幕只 hide 不 dispose，回到上一层时复用实例，保留界面状态。
 * 与 BaseGame 旧的 setScreen / zhuanCScreen / persistentScreen 机制并存：
 * 首次使用时会把当前 BaseScreen 作为栈底，旧 setScreen 调用会清空屏幕栈避免残留。
 */
public class ScreenStack {
    public interface ScreenFactory {
        Screen create(Class<? extends Screen> type, ScreenParams params);
    }

    private static final class Entry {
        final Class<? extends Screen> type;
        final ScreenParams params;
        final Screen screen;
        final boolean owned;

        Entry(Class<? extends Screen> type, ScreenParams params, Screen screen, boolean owned) {
            this.type = type;
            this.params = params;
            this.screen = screen;
            this.owned = owned;
        }
    }

    private final ScreenHost host;
    private final ScreenFactory factory;
    private final Deque<Entry> entries = new ArrayDeque<Entry>();
    private boolean initialized;
    private ScreenTransition transition;
    private Screen transitionFrom;
    private Screen transitionTo;
    private float transitionElapsed;

    public ScreenStack(ScreenHost host, ScreenFactory factory) {
        if (host == null || factory == null) {
            throw new IllegalArgumentException("host and factory must not be null");
        }
        this.host = host;
        this.factory = factory;
    }

    public void push(Class<? extends Screen> type) {
        push(type, new ScreenParams(), null);
    }

    public void push(Class<? extends Screen> type, ScreenParams params) {
        push(type, params, null);
    }

    public void push(Class<? extends Screen> type, ScreenParams params, ScreenTransition transition) {
        if (type == null) {
            return;
        }
        ScreenParams safeParams = params == null ? new ScreenParams() : params.copy();
        syncRoot();
        finishTransition();
        Screen created = factory.create(type, safeParams);
        if (created == null) {
            return;
        }
        entries.push(new Entry(type, safeParams, created, true));
        activate(created, safeParams, transition);
    }

    /** 直接入栈已有实例，便于接入旧代码或动态构造的屏幕。 */
    public void push(Screen screen, ScreenParams params, ScreenTransition transition) {
        if (screen == null) {
            return;
        }
        ScreenParams safeParams = params == null ? new ScreenParams() : params.copy();
        syncRoot();
        finishTransition();
        entries.push(new Entry(screen.getClass(), safeParams, screen, true));
        activate(screen, safeParams, transition);
    }

    public void replace(Class<? extends Screen> type) {
        replace(type, new ScreenParams(), null);
    }

    public void replace(Class<? extends Screen> type, ScreenParams params, ScreenTransition transition) {
        if (type == null) {
            return;
        }
        ScreenParams safeParams = params == null ? new ScreenParams() : params.copy();
        syncRoot();
        finishTransition();
        Screen created = factory.create(type, safeParams);
        if (created == null) {
            return;
        }
        if (!entries.isEmpty()) {
            Entry old = entries.pop();
            if (old.owned) {
                host.dispose(old.screen);
            }
        }
        entries.push(new Entry(type, safeParams, created, true));
        activate(created, safeParams, transition);
    }

    /** 返回上一层；栈底时返回 false，交由宿主决定退出游戏。 */
    public boolean pop() {
        return pop(null);
    }

    public boolean pop(ScreenTransition transition) {
        finishTransition();
        syncRoot();
        if (entries.size() <= 1) {
            return false;
        }
        Entry leaving = entries.pop();
        if (leaving.owned) {
            host.dispose(leaving.screen);
        }
        Entry target = entries.peek();
        activate(target.screen, target.params, transition);
        return true;
    }

    public boolean back() {
        return pop();
    }

    /** 退回到指定类型的屏幕；inclusive=false 时目标必须是当前屏幕之下的某一层。 */
    public boolean popTo(Class<? extends Screen> type, boolean inclusive) {
        return popTo(type, inclusive, null);
    }

    public boolean popTo(Class<? extends Screen> type, boolean inclusive, ScreenTransition transition) {
        if (type == null) {
            return false;
        }
        finishTransition();
        syncRoot();
        ArrayList<Entry> snapshot = new ArrayList<Entry>(entries);
        int targetIndex = -1;
        for (int i = 0; i < snapshot.size(); i++) {
            if (type.isAssignableFrom(snapshot.get(i).type)) {
                targetIndex = i;
                break;
            }
        }
        if (targetIndex < 0) {
            return false;
        }
        int popCount;
        Entry target;
        if (inclusive) {
            popCount = targetIndex + 1;
            target = targetIndex + 1 < snapshot.size() ? snapshot.get(targetIndex + 1) : null;
        } else {
            if (targetIndex < 1) {
                return false;
            }
            popCount = targetIndex;
            target = snapshot.get(targetIndex);
        }
        for (int i = 0; i < popCount; i++) {
            Entry removed = entries.pop();
            if (removed.owned) {
                host.dispose(removed.screen);
            }
        }
        if (target == null) {
            host.show(null);
            finishTransition();
            return true;
        }
        activate(target.screen, target.params, transition);
        return true;
    }

    /** 由 render() 驱动转场动画。 */
    public void render(float delta) {
        if (transition == null) {
            return;
        }
        transitionElapsed += Math.max(0f, delta);
        if (transition.isFinished(transitionElapsed)) {
            finishTransition();
        } else {
            transition.render(delta, transitionFrom, transitionTo);
        }
    }

    /** 清空栈，但不释放宿主当前正在显示的屏幕（供旧 setScreen 接管时使用）。 */
    public void clear() {
        finishTransition();
        Screen current = host.current();
        for (Entry entry : entries) {
            if (entry.owned && entry.screen != null && entry.screen != current) {
                host.dispose(entry.screen);
            }
        }
        entries.clear();
        initialized = true;
    }

    /** 游戏销毁时释放栈内所有由本栈创建的屏幕。 */
    public void dispose() {
        finishTransition();
        Screen current = host.current();
        for (Entry entry : entries) {
            if (entry.owned && entry.screen != null && entry.screen != current) {
                host.dispose(entry.screen);
            }
        }
        entries.clear();
        initialized = false;
    }

    public int size() {
        syncRoot();
        return entries.size();
    }

    public Screen current() {
        return host.current();
    }

    public ScreenParams currentParams() {
        return entries.isEmpty() ? null : entries.peek().params;
    }

    public boolean hasTransition() {
        return transition != null;
    }

    private void activate(Screen screen, ScreenParams params, ScreenTransition nextTransition) {
        Screen previous = host.current();
        if (previous != screen) {
            host.show(screen);
        }
        if (screen instanceof ScreenArgsAware) {
            ((ScreenArgsAware) screen).onParams(params);
        }
        if (nextTransition != null && nextTransition.getDuration() > 0f) {
            transition = nextTransition;
            transitionFrom = previous;
            transitionTo = screen;
            transitionElapsed = 0f;
        } else {
            if (nextTransition != null) {
                nextTransition.finish();
            }
            transition = null;
            transitionFrom = null;
            transitionTo = null;
        }
    }

    private void syncRoot() {
        if (initialized) {
            return;
        }
        initialized = true;
        Screen screen = host.current();
        if (screen != null && entries.isEmpty()) {
            entries.push(new Entry(screen.getClass(), new ScreenParams(), screen, false));
        }
    }

    private void finishTransition() {
        if (transition != null) {
            transition.finish();
            transition = null;
            transitionFrom = null;
            transitionTo = null;
            transitionElapsed = 0f;
        }
    }
}
