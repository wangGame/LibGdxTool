package com.kw.gdx.layout;

import com.badlogic.gdx.utils.JsonValue;
import com.kw.gdx.layout.asset.AssetIndex;
import com.kw.gdx.layout.asset.AssetIndex.Art;
import com.kw.gdx.layout.asset.AtlasManifest;
import com.kw.gdx.layout.canvas.Artwork;
import com.kw.gdx.layout.canvas.Board;
import com.kw.gdx.layout.canvas.PreviewScene;
import com.kw.gdx.layout.core.History;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.LayoutDocument.Node;
import com.kw.gdx.layout.core.LayoutFile;
import com.kw.gdx.layout.core.Prefab;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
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
    private final Map<Node, Art> regions = new IdentityHashMap<>();
    private final String label;
    int locked;

    TextureBatch(Path root, LayoutTab tab, LayoutDocument disk, Art source) {
        this(root, tab, disk, source, null);
    }

    /** 只接受清单明确记录的来源，避免同名文件和重名后缀导致误替换。 */
    static Map<Path, Art> atlasSources(Path root, Path manifest) throws IOException {
        AtlasManifest.Atlas atlas = AtlasManifest.read(manifest);
        if (!atlas.file.startsWith(root) || !atlas.plist.startsWith(root) || !atlas.page.startsWith(root))
            throw new IOException("合图不在当前资源目录内");
        if (!Files.isRegularFile(atlas.plist) || !Files.isRegularFile(atlas.page))
            throw new IOException("缺少合图的 plist 或贴图，请先重新合图");
        Map<String, Art> frames = new HashMap<>();
        for (Art frame : AssetIndex.regions(atlas.plist)) {
            if (!atlas.page.equals(frame.page.toAbsolutePath().normalize()))
                throw new IOException("合图贴图与清单不一致");
            if (frames.put(frame.region, frame) != null) throw new IOException("重复子图 " + frame.region);
        }
        Map<Path, Art> matches = new HashMap<>();
        for (AtlasManifest.Entry entry : atlas.entries) {
            Art frame = frames.remove(entry.region);
            if (frame == null) throw new IOException("合图中缺失或重复引用子图 " + entry.region);
            Path source = AtlasManifest.sourceFor(atlas, entry);
            if (!source.startsWith(root)) throw new IOException("源图片不在资源目录内 " + entry.source);
            if (matches.put(source, frame) != null) throw new IOException("同一张单图对应多个子图 " + entry.source);
        }
        if (matches.isEmpty()) throw new IOException("合图为空，请先把单图拖入合图");
        return matches;
    }

    TextureBatch(Path root, LayoutTab tab, LayoutDocument disk, Art source, Map<Path, Art> atlas) {
        open = tab;
        scene = tab == null ? new PreviewScene(disk, disk.resourceBase(root)) : tab.page.scene;
        Set<Node> locks = tab == null ? Collections.emptySet() : tab.locked;
        Path file = tab == null ? disk.file : tab.file.path;
        label = (tab == null ? "" : "已打开    ") + (file == null ? tab.title() : AssetIndex.relative(root, file));
        Prefab.walk(scene.doc.root, n -> {
            if (!"Image".equals(n.kind()) && !"NinePatch".equals(n.kind())) return;
            JsonValue ref = n.data.get("FileData");
            if (ref == null) return;
            String plist = AssetIndex.normalizePath(ref.getString("Plist", ""));
            String path = AssetIndex.normalizePath(ref.getString("Path", ""));
            if (path.isEmpty()) return;
            Path absolute = scene.base.resolve(plist.isEmpty() ? path : plist).toAbsolutePath().normalize();
            Art frame = null;
            if (atlas != null) {
                if (!plist.isEmpty() || "PlistSubImage".equalsIgnoreCase(ref.getString("Type", ""))) return;
                frame = atlas.get(absolute);
                if (frame == null) return;
            } else {
                if (plist.isEmpty() != (source.region == null)) return;
                if (!absolute.equals(source.file.toAbsolutePath().normalize())) return;
                if (!plist.isEmpty() && !path.replaceFirst("(?i)\\.png$", "").equals(source.region)) return;
            }
            for (Node p = n; p != null; p = p.parent) {
                if (locks.contains(p)) { locked++; return; }
            }
            nodes.add(n);
            if (frame != null) regions.put(n, frame);
        });
    }

    void validateAtlas() {
        if (regions.size() != nodes.size()) throw new IllegalArgumentException("部分单图没有对应子图");
        for (Node node : nodes) {
            Art region = regions.get(node);
            validate(node, region.w, region.h);
        }
    }

    void validate(int width, int height) {
        for (Node node : nodes) validate(node, width, height);
    }

    private void validate(Node node, int width, int height) {
        if ("NinePatch".equals(node.kind())) Artwork.nineMargins(node, width, height);
        if (scene.root != null && !Artwork.replaceable(scene, node))
            throw new IllegalArgumentException("无法替换节点 " + node.name);
    }

    LayoutTab apply(Art target, Board board, Consumer<String> warning) {
        History history = open == null ? new History() : open.page.history;
        Node first = nodes.get(0);
        history.together(first, false, () -> {
            for (Node n : nodes) Artwork.applyTexture(scene, history, n, regions.getOrDefault(n, target), board::enqueue);
        });
        if (open != null) return open;
        Board.Page page = new Board.Page(scene, history, first, Collections.emptyList(), true, 1, 0, 0,
                Collections.emptyList(), Collections.emptyList());
        board.restorePage(page);
        return new LayoutTab(new LayoutFile(scene.doc, scene.base), page, "", warning);
    }

    Map<Node, Art> regions() { return Collections.unmodifiableMap(regions); }

    @Override public String toString() {
        return nodes.size() + " 处    " + label;
    }
}
