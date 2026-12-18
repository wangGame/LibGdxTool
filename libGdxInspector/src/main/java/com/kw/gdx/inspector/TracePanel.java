package com.kw.gdx.inspector;

import static com.kw.gdx.inspector.Theme.ACTIVE;
import static com.kw.gdx.inspector.Theme.BAR;
import static com.kw.gdx.inspector.Theme.BLUE;
import static com.kw.gdx.inspector.Theme.BODY;
import static com.kw.gdx.inspector.Theme.GOLD;
import static com.kw.gdx.inspector.Theme.MINT;
import static com.kw.gdx.inspector.Theme.MUTED;
import static com.kw.gdx.inspector.Theme.PANEL;
import static com.kw.gdx.inspector.Theme.TEXT;
import static com.kw.gdx.inspector.Theme.label;
import static com.kw.gdx.inspector.Theme.panel;
import static com.kw.gdx.inspector.Theme.scroll;
import static com.kw.gdx.inspector.Theme.style;
import static javax.swing.BorderFactory.createEmptyBorder;

import com.kw.gdx.inspector.protocol.Snapshot;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.GridLayout;

import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JEditorPane;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextPane;
import javax.swing.JToggleButton;
import javax.swing.text.BadLocationException;
import javax.swing.text.DefaultCaret;
import javax.swing.text.DefaultStyledDocument;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;

/**
 * History remains readable when a click removes its target or changes the screen.
 */
final class TracePanel extends JPanel {
    private final DetailsPanel details;
    private final CardLayout cards = new CardLayout();
    private final JPanel body = new JPanel(cards);
    private final JLabel heading = label("", BODY, MINT);
    private final JTextPane log = new JTextPane() {
        @Override
        public boolean getScrollableTracksViewportWidth() {
            return true;
        }
    };
    private final JToggleButton listeners = new JToggleButton("仅监听");
    private final JScrollPane pane = scroll(log);
    private final JToggleButton hold = new JToggleButton("冻结");
    private final JButton clear = new JButton("清空");
    private String displayed = "";
    private Snapshot latest;
    private int tab;
    private JToggleButton properties;

    TracePanel(Commands command) {
        super(new BorderLayout());
        details = new DetailsPanel(command);
        JPanel tabs = new JPanel(new GridLayout(1, 4, 4, 0));
        tabs.setBackground(PANEL);
        tabs.setBorder(createEmptyBorder(10, 9, 7, 9));
        ButtonGroup group = new ButtonGroup();
        String[] titles = {"属性", "节点追踪", "全局追踪", "点击路径"};
        for (int i = 0; i < titles.length; i++) {
            final int index = i;
            JToggleButton b = new JToggleButton(titles[i], i == 0);
            if (index == 0) properties = b;
            style(b, null, MINT);
            b.setBorder(createEmptyBorder(7, 0, 7, 0));
            b.addActionListener(e -> showTab(index));
            group.add(b);
            tabs.add(b);
        }
        add(tabs, BorderLayout.NORTH);
        body.add(scroll(details), "details");
        JPanel history = panel(PANEL);
        JPanel tools = panel(PANEL);
        tools.setBorder(createEmptyBorder(6, 14, 9, 9));
        tools.add(heading);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0));
        buttons.setOpaque(false);
        style(hold, null, GOLD);
        hold.setToolTipText("只冻结当前列表，游戏和记录继续运行");
        hold.addActionListener(e -> {
            hold.setText(hold.isSelected() ? "继续" : "冻结");
            if (!hold.isSelected()) render();
        });
        style(clear, null, GOLD);
        clear.setToolTipText("清空所有节点的追踪历史和点击路径，保留当前注册信息");
        clear.addActionListener(e -> {
            if (JOptionPane.showConfirmDialog(this, "清空所有追踪历史和点击路径？", "清空记录",
                    JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION) {
                command.accept(Snapshot.CLEAR_TRACE);
                hold.setSelected(false);
                hold.setText("冻结");
                displayed = "";
                log.setText("");
            }
        });
        style(listeners, null, MINT);
        listeners.setToolTipText("只显示监听器和点击记录，单独保留最近 96 条");
        listeners.setVisible(false);
        listeners.addActionListener(e -> {
            pane.getVerticalScrollBar().setValue(0);
            render();
        });
        buttons.add(listeners);
        buttons.add(hold);
        buttons.add(clear);
        tools.add(buttons, BorderLayout.EAST);
        history.add(tools, BorderLayout.NORTH);
        log.setEditable(false);
        log.setFont(BODY);
        log.setBackground(BAR);
        log.setForeground(TEXT);
        log.setSelectionColor(ACTIVE);
        log.setSelectedTextColor(MINT);
        log.setBorder(createEmptyBorder(12, 14, 14, 10));
        log.putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, Boolean.TRUE);
        ((DefaultCaret) log.getCaret()).setUpdatePolicy(DefaultCaret.NEVER_UPDATE);
        history.add(pane);
        body.add(history, "history");
        add(body);
    }

    void showProperties() {
        properties.setSelected(true);
        showTab(0);
    }

    private void showTab(int index) {
        if (tab == index) return;
        tab = index;
        listeners.setVisible(tab == 2);
        cards.show(body, tab == 0 ? "details" : "history");
        hold.setSelected(false);
        hold.setText("冻结");
        pane.getVerticalScrollBar().setValue(0);
        render();
    }

    void refresh(Snapshot data) {
        latest = data;
        if (!hold.isSelected()) render();
    }

    private void render() {
        if (latest == null) return;
        if (tab == 0) {
            details.refresh(latest);
            return;
        }
        String title = tab == 1 ? latest.title + "  #" + latest.selected : tab == 2 ? "全部节点" : "最近点击";
        if (!title.equals(heading.getText())) pane.getVerticalScrollBar().setValue(0);
        heading.setText(title);
        heading.setToolTipText(title);
        String value;
        if (tab == 1) value = latest.history;
        else if (tab == 2) value = listeners.isSelected() ? latest.listenerEvents : latest.recent;
        else value = latest.paths;
        if (value.isEmpty()) value = tab == 3 ? "在游戏里按下并松开鼠标，查看事件经过的节点和监听器。"
                : "暂无记录。添加动作、注册监听器或触发事件后，最新记录会显示在顶部。";
        if (!value.equals(displayed)) {
            displayed = value;
            paintLog(value);
        }
    }

    private void paintLog(String value) {
        DefaultStyledDocument document = new DefaultStyledDocument();
        SimpleAttributeSet style = new SimpleAttributeSet();
        try {
            for (String line : value.split("\\n")) {
                String text = line.trim();
                boolean title = text.startsWith("+") || text.startsWith("第 ") || text.startsWith("目标  ");
                Color color = TEXT;
                if (title) color = MINT;
                else if (text.contains(" cancel") || text.contains(" stop") || text.contains("异常"))
                    color = new Color(0xFF947F);
                else if (text.startsWith("clicked") || text.startsWith("touchUp") || text.startsWith("取消焦点"))
                    color = GOLD;
                else if (text.contains(".java:") || text.contains(".kt:")) color = BLUE;
                else if (text.startsWith("捕获  ") || text.startsWith("冒泡  ")) color = MUTED;
                StyleConstants.setForeground(style, color);
                StyleConstants.setBold(style, title);
                document.insertString(document.getLength(), line + "\n", style);
            }
        } catch (BadLocationException impossible) {
            throw new AssertionError(impossible);
        }
        int top = pane.getVerticalScrollBar().getValue();
        log.setDocument(document);
        pane.getVerticalScrollBar().setValue(top);
    }
}
