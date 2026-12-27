package com.kw.gdx.layout.ui;

import javax.swing.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static com.kw.gdx.layout.ui.Style.*;

/** 单行文档标签。选择请求由编辑器确认后再高亮，输入校验失败时不会错位。 */
public final class LayoutTabs<T extends LayoutTabs.Item> extends JPanel {
    public interface Item {
        String title();
        String location();
        boolean dirty();
        boolean changed();
    }

    private final JPanel strip = new JPanel(new FlowLayout(FlowLayout.LEFT, 1, 0));
    private final JScrollPane scroll = new JScrollPane(strip, JScrollPane.VERTICAL_SCROLLBAR_NEVER,
            JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
    private final JButton list = button("标签");
    private final JButton reload;
    private final Consumer<T> select, close;
    private final List<T> tabs = new ArrayList<>();
    private final List<String> labels = new ArrayList<>();
    private T current;

    public LayoutTabs(Consumer<T> select, Consumer<T> close, Runnable refresh) {
        super(new BorderLayout());
        this.select = select;
        this.close = close;
        setBackground(BACK);
        strip.setBackground(BACK);
        scroll.setBorder(null);
        scroll.getViewport().setBackground(BACK);
        scroll.setPreferredSize(new Dimension(120, 32));
        scroll.setWheelScrollingEnabled(false);
        scroll.addMouseWheelListener(e -> {
            JViewport view = scroll.getViewport();
            int max = Math.max(0, strip.getWidth() - view.getWidth());
            int x = view.getViewPosition().x + (int)(e.getPreciseWheelRotation() * 65);
            view.setViewPosition(new Point(Math.min(max, Math.max(0, x)), 0));
        });
        list.setToolTipText("已打开的布局    Ctrl+Tab / Ctrl+Shift+Tab");
        list.addActionListener(e -> {
            JPopupMenu menu = new JPopupMenu();
            menu.setLightWeightPopupEnabled(false);
            for (int i = 0; i < tabs.size(); i++) {
                T tab = tabs.get(i);
                JMenuItem item = menu.add(labels.get(i));
                if (tab == current) item.setForeground(MINT);
                item.addActionListener(event -> select.accept(tab));
            }
            menu.show(list, list.getWidth() - menu.getPreferredSize().width, list.getHeight());
        });
        reload = button("重新加载", refresh);
        JPanel actions = row(reload, list);
        actions.setBackground(BACK);
        add(scroll);
        add(actions, BorderLayout.EAST);
        setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, LINE));
    }

    public void update(List<T> documents, T active, String reloadText, String tooltip) {
        reload.setVisible(reloadText != null);
        reload.setText(reloadText);
        reload.setForeground(tooltip == null ? DIM : GOLD);
        reload.setToolTipText(tooltip == null ? "重新载入布局和资源    Ctrl+R" : tooltip);
        List<String> names = new ArrayList<>();
        for (T item : documents) {
            names.add((item.changed() ? "!  " : "") + (item.dirty() ? "●  " : "") + item.location());
        }
        if (active == current && tabs.equals(documents) && labels.equals(names)) return;
        tabs.clear();
        tabs.addAll(documents);
        list.setText("标签 " + tabs.size());
        labels.clear();
        labels.addAll(names);
        current = active;
        strip.removeAll();
        for (T tab : tabs) {
            Item item = tab;
            boolean highlighted = tab == current;
            JPanel cell = new JPanel(new BorderLayout());
            cell.setBackground(highlighted ? SURFACE : PANEL);
            cell.setBorder(BorderFactory.createMatteBorder(0, 0, 2, 0, highlighted ? MINT : BACK));
            String text = item.title();
            if (text.length() > 24) text = text.substring(0, 15) + "…" + text.substring(text.length() - 7);
            JLabel name = label((item.changed() ? "!  " : "") + (item.dirty() ? "●  " : "") + text,
                    SMALL, item.changed() || item.dirty() ? GOLD : highlighted ? MINT : TEXT);
            name.setBorder(BorderFactory.createEmptyBorder(0, 11, 0, 4));
            name.setToolTipText(item.location());
            JLabel x = label("×", BODY, DIM);
            x.setHorizontalAlignment(SwingConstants.CENTER);
            x.setPreferredSize(new Dimension(25, 30));
            x.setToolTipText("关闭布局    Ctrl+W");
            cell.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            MouseAdapter clicks = new MouseAdapter() {
                @Override public void mousePressed(MouseEvent e) {
                    if (SwingUtilities.isMiddleMouseButton(e) ||
                            (e.getSource() == x && SwingUtilities.isLeftMouseButton(e))) close.accept(tab);
                    else if (SwingUtilities.isLeftMouseButton(e)) select.accept(tab);
                }
                @Override public void mouseEntered(MouseEvent e) {
                    if (e.getSource() == x) x.setForeground(TEXT);
                    if (!highlighted) cell.setBackground(FIELD);
                }
                @Override public void mouseExited(MouseEvent e) {
                    x.setForeground(DIM);
                    cell.setBackground(highlighted ? SURFACE : PANEL);
                }
            };
            name.addMouseListener(clicks);
            x.addMouseListener(clicks);
            cell.add(name);
            cell.add(x, BorderLayout.EAST);
            strip.add(cell);
            if (highlighted) SwingUtilities.invokeLater(() -> {
                if (cell.getParent() == strip) strip.scrollRectToVisible(cell.getBounds());
            });
        }
        strip.revalidate();
        strip.repaint();
    }
}
