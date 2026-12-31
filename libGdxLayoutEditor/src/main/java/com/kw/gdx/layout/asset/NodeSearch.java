package com.kw.gdx.layout.asset;

import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.LayoutDocument.Node;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;

/** 每次打开搜索框只扫描一次。结果不持有场景、纹理或整份磁盘文档。 */
public final class NodeSearch {
    public final List<Result> rows = new ArrayList<>();
    public final List<String> issues = new ArrayList<>();
    private final Path root;

    public NodeSearch(Path root) { this.root = root; }

    public void scan(List<Path> files, BooleanSupplier cancelled) {
        for (Path relative : files) {
            if (cancelled.getAsBoolean()) return;
            Path file = root.resolve(relative).normalize();
            try {
                add(LayoutDocument.read(file), file, null, -1);
            } catch (Exception e) { issues.add(relative + "    " + e.getMessage()); }
        }
    }

    public void add(LayoutDocument doc, Path file, String title, int tab) {
        String path = file == null ? title : AssetIndex.relative(root, file);
        visit(doc.root, file, path, tab, "", new ArrayList<>());
    }

    private void visit(Node n, Path file, String layout, int tab, String parent, List<Integer> address) {
        String chain = parent.isEmpty() ? n.toString() : parent + " / " + n;
        rows.add(new Result(file, layout, tab, n, chain, new ArrayList<>(address)));
        for (int i = 0; i < n.children.size(); i++) {
            address.add(i);
            visit(n.children.get(i), file, layout, tab, chain, address);
            address.remove(address.size() - 1);
        }
    }

    public static final class Result extends NodeTarget {
        public final int tab;
        public final String title, detail;
        private final String name, type, tag, text;
        Result(Path file, String layout, int tab, Node node, String chain, List<Integer> address) {
            super(file, layout + "    ·    " + chain, address);
            this.tab = tab;
            name = node.name;
            type = node.type;
            tag = node.data.getString("ActionTag", "");
            String resource = node.resource();
            String content = node.data.getString("LabelText", "");
            title = node + "    ·    " + node.kind() + (tag.isEmpty() ? "" : "    #" + tag)
                    + (content.isEmpty() ? "" : "    " + content)
                    + (resource.isEmpty() ? "" : "    " + resource);
            detail = (tab < 0 ? "" : "已打开    ") + label;
            text = (title + " " + type + " " + label).replace('\\','/').toLowerCase(Locale.ROOT);
        }
        @Override protected boolean matches(Node node) {
            return name.equals(node.name) && type.equals(node.type) && tag.equals(node.data.getString("ActionTag", ""));
        }
        public boolean accepts(String[] terms) {
            for (String term : terms) {
                if (term.length() > 1 && term.charAt(0) == '#' && (Character.isDigit(term.charAt(1))
                        || term.length() > 2 && term.charAt(1) == '-' && Character.isDigit(term.charAt(2)))) {
                    if (tag.length() != term.length() - 1 || !term.endsWith(tag)) return false;
                } else if (!text.contains(term)) return false;
            }
            return true;
        }
    }

    public static String[] terms(String query) {
        return query.trim().toLowerCase(Locale.ROOT).replace('\\','/').split("\\s+");
    }
}
