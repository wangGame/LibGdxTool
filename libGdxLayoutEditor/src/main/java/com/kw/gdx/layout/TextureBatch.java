package com.kw.gdx.layout;

import com.badlogic.gdx.utils.JsonValue;
import com.kw.gdx.layout.asset.AssetIndex;
import com.kw.gdx.layout.asset.AssetIndex.Art;
import com.kw.gdx.layout.canvas.Artwork;
import com.kw.gdx.layout.canvas.Board;
import com.kw.gdx.layout.canvas.PreviewScene;
import com.kw.gdx.layout.core.History;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.LayoutDocument.Node;
import com.kw.gdx.layout.core.LayoutFile;
import com.kw.gdx.layout.core.Prefab;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/** 一条批量替换预览对应一个布局，只在确认后登记历史，不直接写文件。 */
final class TextureBatch {
    final LayoutTab open;
    final PreviewScene scene;
    final List<Node> nodes = new ArrayList<>();
    private final String label;
    int locked;

    TextureBatch(Path root, LayoutTab tab, LayoutDocument disk, Art source) {
        open = tab;
        scene = tab == null ? new PreviewScene(disk, disk.resourceBase()) : tab.page.scene;
        Set<Node> locks = tab == null ? Collections.emptySet() : tab.locked;
        Path file = tab == null ? disk.file : tab.file.path;
        label = (tab == null ? "" : "已打开    ") + (file == null ? tab.title() : AssetIndex.relative(root, file));
        Prefab.walk(scene.doc.root, n -> {
            if (!"Image".equals(n.kind()) && !"NinePatch".equals(n.kind())) return;
            JsonValue ref = n.data.get("FileData");
            if (ref == null) return;
            String plist = AssetIndex.normalizePath(ref.getString("Plist", ""));
            String path = AssetIndex.normalizePath(ref.getString("Path", ""));
            if (plist.isEmpty() != (source.region == null)) return;
            if (!scene.base.resolve(plist.isEmpty() ? path : plist).normalize().equals(source.file.normalize())) return;
            if (!plist.isEmpty() && !path.replaceFirst("(?i)\\.png$", "").equals(source.region)) return;
            for (Node p = n; p != null; p = p.parent) {
                if (locks.contains(p)) { locked++; return; }
            }
            nodes.add(n);
        });
    }

    void validate(int width, int height) {
        for (Node node : nodes) {
            if ("NinePatch".equals(node.kind())) Artwork.nineMargins(node, width, height);
            if (scene.root != null && !Artwork.replaceable(scene, node))
                throw new IllegalArgumentException("无法替换节点 " + node.name);
        }
    }

    LayoutTab apply(Art target, Board board, Consumer<String> warning) {
        History history = open == null ? new History() : open.page.history;
        Node first = nodes.get(0);
        history.together(first, false, () -> {
            for (Node n : nodes) Artwork.applyTexture(scene, history, n, target, board::enqueue);
        });
        if (open != null) return open;
        Board.Page page = new Board.Page(scene, history, first, Collections.emptyList(), true, 1, 0, 0,
                Collections.emptyList(), Collections.emptyList());
        board.restorePage(page);
        return new LayoutTab(new LayoutFile(scene.doc, scene.base), page, "", warning);
    }

    @Override public String toString() {
        return nodes.size() + " 处    " + label;
    }
}
