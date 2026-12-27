package com.kw.gdx.layout;

import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.LayoutDocument.Node;
import com.kw.gdx.layout.ui.LayoutTabs;
import org.junit.Test;

import java.awt.Component;
import java.awt.Container;
import java.awt.event.MouseEvent;
import java.util.Arrays;
import java.util.List;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;

import static org.junit.Assert.*;

public class LayoutTabTest {
    @Test public void mapSelectionByParentAndSiblingOccurrenceAfterReload() {
        LayoutDocument a = LayoutDocument.blank(), b = LayoutDocument.blank();
        Node parent = child(a, a.root, "panel");
        Node first = child(a, parent, "label"), other = child(a, parent, "label");
        child(b, b.root, "label");
        Node newParent = child(b, b.root, "panel");
        Node newFirst = child(b, newParent, "label");
        child(b, newParent, "new child");
        assertSame(newFirst, LayoutTab.match(first, b.root));
        assertNull(LayoutTab.match(other, b.root));
        Node newOther = child(b, newParent, "label");
        assertSame(newOther, LayoutTab.match(other, b.root));
    }

    private static Node child(LayoutDocument doc, Node parent, String name) {
        return doc.insert(parent, name, null, "", 10, 10, 20, 20);
    }

    @Test public void clickAndMiddleCloseUseDocumentIdentityEvenForSameTitle() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Item a = new Item("one"), b = new Item("two");
            LayoutTabs<Item> tabs = new LayoutTabs<>(t -> t.selected++, t -> t.closed++, () -> {});
            List<Item> items = Arrays.asList(a, b);
            tabs.update(items, a, null, null);
            JLabel label = find(tabs, b.location());
            assertNotNull(label);
            press(label, MouseEvent.BUTTON1);
            assertEquals(1, b.selected);
            assertEquals(0, a.selected);
            b.dirty = true;
            tabs.update(items, b, "重新加载", null);
            label = find(tabs, b.location());
            assertTrue(label.getText().contains("●"));
            press(label, MouseEvent.BUTTON2);
            assertEquals(1, b.closed);
            assertEquals(0, a.closed);
        });
    }

    private static JLabel find(Container root, String tip) {
        for (Component c : root.getComponents()) {
            if (c instanceof JLabel && tip.equals(((JLabel)c).getToolTipText())) return (JLabel)c;
            if (c instanceof Container) {
                JLabel found = find((Container)c, tip);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static void press(JLabel label, int button) {
        label.dispatchEvent(new MouseEvent(label, MouseEvent.MOUSE_PRESSED, System.currentTimeMillis(),
                0, 2, 2, 1, false, button));
    }

    private static final class Item implements LayoutTabs.Item {
        String path;
        int selected, closed;
        boolean dirty;
        Item(String path) { this.path = path; }
        public String title() { return "Panel.json"; }
        public String location() { return path + "/" + title(); }
        public boolean dirty() { return dirty; }
        public boolean changed() { return false; }
    }
}
