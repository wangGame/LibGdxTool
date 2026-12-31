package com.kw.gdx.layout;

import com.kw.gdx.layout.canvas.Board;
import com.kw.gdx.layout.core.LayoutDocument.Node;
import com.kw.gdx.layout.core.LayoutFile;
import com.kw.gdx.layout.ui.LayoutTabs;
import com.kw.gdx.layout.util.AutoSave;
import com.kw.gdx.layout.util.LayoutWatch;
import com.kw.gdx.layout.util.RecoveryDraft;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/** 每个标签独立拥有一个布局、场景、撤销栈和草稿。所有状态均在编辑器线程读写。 */
final class LayoutTab implements LayoutTabs.Item {
    final LayoutFile file;
    final AutoSave drafts;
    final Set<Node> locked = new HashSet<>(), expanded = new HashSet<>();
    final Set<Node> fullExpanded = new HashSet<>();
    int fullTreeY;
    private final String untitled;
    Board.Page page;
    LayoutWatch.Change change;
    boolean reloadFailed;
    int treeY;

    LayoutTab(LayoutFile file, Board.Page page, String untitled, Consumer<String> warning) {
        this.file = file;
        this.page = page;
        this.untitled = untitled;
        drafts = new AutoSave(RecoveryDraft.FOLDER, warning);
    }

    public String title() {
        return file.path == null ? untitled : file.path.getFileName().toString();
    }

    public String location() {
        return file.path == null ? untitled : file.path.toString();
    }

    public boolean dirty() { return page.history.dirty(); }
    public boolean changed() { return change != null; }

    Set<Node> layoutExpanded() { return page.isolated() ? fullExpanded : expanded; }
    int layoutTreeY() { return page.isolated() ? fullTreeY : treeY; }

    boolean pristine() {
        return !dirty() && !page.history.canUndo() && !page.history.canRedo();
    }

    void saved() {
        page.history.markSaved();
        drafts.clear();
        if (change != null && change.kind != LayoutWatch.Kind.RESOURCE) change = null;
        reloadFailed = false;
    }

    /** 重载后的对象身份已改变。按父链中同类型同名节点的顺序匹配，找不到就跳过。 */
    static Node match(Node old, Node root) {
        if (old == null || old.parent == null) return root;
        Node parent = match(old.parent, root);
        if (parent == null) return null;
        int occurrence = 0;
        for (Node sibling : old.parent.children) {
            if (sibling == old) break;
            if (sibling.name.equals(old.name) && sibling.type.equals(old.type)) occurrence++;
        }
        for (Node child : parent.children)
            if (child.name.equals(old.name) && child.type.equals(old.type) && occurrence-- == 0) return child;
        return null;
    }

    List<Node> remap(Iterable<Node> before) {
        List<Node> nodes = new ArrayList<>();
        for (Node old : before) {
            Node next = match(old, page.scene.doc.root);
            if (next != null) nodes.add(next);
        }
        return nodes;
    }
}
