package com.kw.gdx.layout.util;

import java.awt.AWTEvent;
import java.awt.Component;
import java.awt.Container;
import java.awt.EventQueue;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.event.AWTEventListener;
import java.awt.event.FocusEvent;
import java.awt.event.WindowEvent;

/**
 * 输入法（IME）防护：中文 Windows 上，AWT 组件获得焦点时若启用了输入法，
 * 会走到 WInputMethod 的 native 调用并在某些输入法状态下永久挂起 EDT，
 * 使整个界面无响应（表现为「卡死」）。JDK 的 sun.awt.enableInputMethods
 * 系统属性在 JDK 17 已不再被读取，无法依靠；可靠做法是对每个组件调用
 * enableInputMethods(false)，让 areInputMethodsEnabled() 返回 false，
 * 焦点/按键事件便不会分发到 InputContext，也就不会创建 native 输入法。
 *
 * 本类做两件事：
 * 1) 递归禁用整棵组件树；
 * 2) 安装一个全局 AWTEventListener，窗口打开/激活或任意组件获得焦点时，
 *    兜底禁用该窗口及事件源组件的输入法，覆盖后续新建的所有弹窗。
 */
public final class ImeGuard {
    private static boolean installed;
    private static boolean enabled = true;

    private ImeGuard() {
    }

    /** 在程序启动时调用一次，安装全局兜底监听。 */
    public static void installGlobal() {
        if (installed) return;
        installed = true;
        try {
            Toolkit.getDefaultToolkit().addAWTEventListener(new AWTEventListener() {
                @Override
                public void eventDispatched(AWTEvent event) {
                    if (!enabled) return;
                    if (event instanceof WindowEvent) {
                        int id = event.getID();
                        if (id == WindowEvent.WINDOW_OPENED || id == WindowEvent.WINDOW_ACTIVATED) {
                            Object src = event.getSource();
                            if (src instanceof Window) disable((Window) src);
                        }
                    } else if (event instanceof FocusEvent
                            && event.getID() == FocusEvent.FOCUS_GAINED) {
                        Component src = (Component) event.getSource();
                        disableSelfAndWindow(src);
                    }
                }
            }, AWTEvent.WINDOW_EVENT_MASK | AWTEvent.FOCUS_EVENT_MASK);
        } catch (Throwable ignored) {
            // 某些安全管理器下不允许添加全局监听；此时依赖显式 disable(Window) 调用。
        }
    }

    /** 在窗口显示前调用，递归禁用整棵组件树。 */
    public static void disable(Window window) {
        if (window == null) return;
        disableRecursive(window);
    }

    /** 在任意组件上调用，递归禁用其自身及所在窗口。 */
    public static void disable(Component component) {
        if (component == null) return;
        disableSelfAndWindow(component);
    }

    private static void disableSelfAndWindow(Component c) {
        trySet(c);
        Window w = c instanceof Window ? (Window) c
                : javax.swing.SwingUtilities.getWindowAncestor(c);
        if (w != null) disableRecursive(w);
    }

    private static void disableRecursive(Component c) {
        if (c == null) return;
        trySet(c);
        if (c instanceof Container) {
            Container container = (Container) c;
            int n = container.getComponentCount();
            for (int i = 0; i < n; i++) disableRecursive(container.getComponent(i));
        }
    }

    private static void trySet(Component c) {
        try {
            // enableInputMethods(false) 会清除 INPUT_METHODS_ENABLED_MASK；
            // 对已禁用的组件重复调用是无害的空操作。
            c.enableInputMethods(false);
        } catch (Throwable ignored) {
        }
    }

    /** 调试用：全局监听是否生效。 */
    public static boolean isInstalled() {
        return installed;
    }
}
