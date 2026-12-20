package com.kw.gdx.layout.util;
import com.kw.gdx.layout.util.ImeGuard;


import org.junit.Test;

import javax.swing.*;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.*;

/** 验证输入法防护：禁用后任意组件的输入/焦点事件都不会被分发到 InputContext。 */
public class ImeGuardTest {
    private static List<JTextField> fields(Container root) {
        List<JTextField> out = new ArrayList<>();
        for (Component c : root.getComponents()) {
            if (c instanceof JTextField) out.add((JTextField) c);
            else if (c instanceof Container) out.addAll(fields((Container) c));
        }
        return out;
    }

    @Test
    public void disableRecursivelyStopsAllImeDispatch() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            JPanel panel = new JPanel(new BorderLayout());
            JTextField name = new JTextField();
            JTextField text = new JTextField();
            JPasswordField pass = new JPasswordField();
            JPanel nested = new JPanel();
            nested.add(text);
            panel.add(name, BorderLayout.NORTH);
            panel.add(nested, BorderLayout.CENTER);
            panel.add(pass, BorderLayout.SOUTH);

            List<Object> dispatched = new ArrayList<>();
            JPanel host = new JPanel() {
                public final java.awt.im.InputContext ctx = new java.awt.im.InputContext() {
                    @Override public void dispatchEvent(java.awt.AWTEvent e) { dispatched.add(e.getSource()); }
                };
                @Override public java.awt.im.InputContext getInputContext() { return ctx; }
            };
            host.add(panel);

            ImeGuard.disable(panel);

            // FOCUS_GAINED 正是触发 WInputMethod native 挂起的那条路径
            for (JTextField field : fields(panel)) {
                field.dispatchEvent(new java.awt.event.FocusEvent(field, java.awt.event.FocusEvent.FOCUS_GAINED));
            }
            assertTrue("禁用后焦点事件不应分发到 InputContext", dispatched.isEmpty());
        });
    }

    @Test
    public void installGlobalRegistersAwtListener() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            // installGlobal 幂等；调用后应能还原标志（真实环境已安装则不重复添加）
            ImeGuard.installGlobal();
            assertTrue(ImeGuard.isInstalled());
            ImeGuard.installGlobal();
            assertTrue(ImeGuard.isInstalled());
        });
    }
}
