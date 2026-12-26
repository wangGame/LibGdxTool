package com.kw.gdx.layout.ui;

import java.awt.Component;
import java.awt.Dimension;
import java.awt.Insets;
import javax.swing.AbstractButton;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.border.EmptyBorder;

/** 宽度不足时将右端的操作收入菜单，保留原按钮的状态和回调。 */
public final class ToolRow extends JPanel {
    private static final int GAP = 5;
    private final AbstractButton[] tools;
    private final JButton more = Style.button("更多…", this::showMore);

    public ToolRow(AbstractButton... tools) {
        super(null);
        setOpaque(false);
        this.tools = tools;
        for (AbstractButton tool : tools) {
            if (tool instanceof JButton) tool.setBorder(new EmptyBorder(5, 8, 5, 8));
            add(tool);
        }
        more.setBorder(new EmptyBorder(5, 7, 5, 7));
        add(more);
    }

    @Override public Dimension getPreferredSize() {
        Insets in = getInsets();
        int w = 0, h = more.getPreferredSize().height;
        for (AbstractButton tool : tools) {
            Dimension d = tool.getPreferredSize();
            w += d.width + GAP;
            h = Math.max(h, d.height);
        }
        return new Dimension(in.left + in.right + w - GAP, in.top + in.bottom + h);
    }

    @Override public Dimension getMinimumSize() {
        return new Dimension(more.getPreferredSize().width, getPreferredSize().height);
    }

    @Override public void doLayout() {
        Insets in = getInsets();
        int x = in.left, h = getHeight() - in.top - in.bottom;
        boolean overflow = getPreferredSize().width > getWidth();
        int edge = getWidth() - in.right - (overflow ? more.getPreferredSize().width + GAP : 0);
        boolean visible = true;
        for (AbstractButton tool : tools) {
            int w = tool.getPreferredSize().width;
            visible &= x + w <= edge;
            tool.setVisible(visible);
            if (visible) {
                tool.setBounds(x, in.top, w, h);
                x += w + GAP;
            }
        }
        more.setVisible(overflow);
        if (overflow) more.setBounds(x, in.top, more.getPreferredSize().width, h);
    }

    private void showMore() {
        JPopupMenu menu = new JPopupMenu();
        menu.setLightWeightPopupEnabled(false);
        for (AbstractButton tool : tools) {
            if (tool.isVisible()) continue;
            JMenuItem item = tool instanceof JCheckBox
                    ? new JCheckBoxMenuItem(tool.getText(), tool.isSelected()) : new JMenuItem(tool.getText());
            item.setEnabled(tool.isEnabled());
            item.setToolTipText(tool.getToolTipText());
            item.addActionListener(e -> tool.doClick(0));
            menu.add(item);
        }
        popup(more, menu);
    }

    public static void popup(JButton button, JPopupMenu menu) {
        Component anchor = button.isShowing() ? button : ((ToolRow) button.getParent()).more;
        menu.show(anchor, 0, anchor.getHeight());
    }
}
