package com.kw.gdx.layout.asset;

import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.LayoutDocument.Node;
import java.nio.file.Path;
import java.util.List;

/** 跨标签定位按文档子节点索引寻址，打开后再次验证，避免同名节点误选。 */
public abstract class NodeTarget {
    public final Path file;
    public final String label;
    public final List<Integer> address;

    protected NodeTarget(Path file, String label, List<Integer> address) {
        this.file = file;
        this.label = label;
        this.address = address;
    }

    public final Node locate(LayoutDocument doc) {
        if (address == null) return null;
        Node node = doc.root;
        for (int i : address) {
            if (i < 0 || i >= node.children.size()) return null;
            node = node.children.get(i);
        }
        return matches(node) ? node : null;
    }

    protected abstract boolean matches(Node node);
    @Override public String toString() { return label; }
}
