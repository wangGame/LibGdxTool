package com.kw.gdx.layout.canvas;
import com.kw.gdx.layout.asset.AssetIndex;
import com.kw.gdx.layout.asset.AssetRename;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.LayoutDocument.Node;
import com.kw.gdx.layout.core.Pose;
import com.kw.gdx.layout.core.Prefab;
import com.kw.gdx.layout.util.LayoutWatch;


import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.TextureAtlas;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.Disposable;
import com.ui.ManagerUIEditor;
import com.ui.plist.PlistAtlas;

import net.mwplay.cocostudio.ui.model.FileData;
import net.mwplay.cocostudio.ui.model.ObjectData;
import net.mwplay.cocostudio.ui.widget.TTFLabelStyle;

import java.nio.file.Path;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * All GL resources belong to one preview. Never look up game singletons or depend on the game's cwd.
 */
public final class PreviewScene implements Disposable {
    public final LayoutDocument doc;
    public Path base;
    public final Map<Node, Actor> actors = new IdentityHashMap<>();
    public final Map<Actor, Node> nodes = new IdentityHashMap<>();
    public final Set<String> warnings = new LinkedHashSet<>();
    /** 本场景中加载失败、已用占位字体顶替的位图字体路径（相对 base）。 */
    public final Set<String> missingFonts = new LinkedHashSet<>();
    private final Map<Path, Disposable> assets = new HashMap<>();
    private final Map<Path, Long> sourceTimes = new java.util.LinkedHashMap<>();

    public Map<Path, Long> sourceTimes() {
        return Collections.unmodifiableMap(sourceTimes);
    }

    public void relocateFolder(Path from, Path to) {
        Map<Path, Path> changes = new HashMap<>();
        for (Path path : assets.keySet()) if (path.startsWith(from)) changes.put(path, AssetRename.shifted(path, from, to));
        for (Path path : sourceTimes.keySet()) if (path.startsWith(from)) changes.put(path, AssetRename.shifted(path, from, to));
        relocateAssets(changes);
        base = AssetRename.shifted(base, from, to);
    }

    public void relocateAssets(Map<Path, Path> paths) {
        paths.forEach((from, to) -> {
            if (sourceTimes.remove(from) != null) observe(to);
            Disposable loaded = assets.remove(from);
            if (loaded != null) {
                Disposable stale = assets.put(to, loaded);
                if (stale != null && stale != loaded) extras.add(stale);
            }
        });
    }

    /** 在 GL 帧中替换像素，保持所有 Drawable 和撤销记录引用的 Texture 身份不变。 */
    public boolean refreshImage(LayoutWatch.Change change) {
        if (change.kind != LayoutWatch.Kind.RESOURCE) return false;
        Disposable asset = assets.get(change.path);
        if (!(asset instanceof Texture)) return false;
        Texture texture = (Texture)asset;
        FileHandle file = new FileHandle(change.path.toFile());
        Pixmap pixels = new Pixmap(file);
        try {
            if (pixels.getWidth() != texture.getWidth() || pixels.getHeight() != texture.getHeight()
                    || !change.stillCurrent()) return false;
            texture.load(new com.badlogic.gdx.graphics.glutils.FileTextureData(file, pixels, null,
                    texture.getTextureData().useMipMaps()));
            sourceTimes.put(change.path, change.stamp);
            return true;
        } finally {
            if (!pixels.isDisposed()) pixels.dispose();
        }
    }

    private void observe(Path path) {
        sourceTimes.computeIfAbsent(path.toAbsolutePath().normalize(), LayoutWatch::stamp);
    }

    private void observe(Texture texture) {
        if (texture.getTextureData() instanceof com.badlogic.gdx.graphics.glutils.FileTextureData) {
            com.badlogic.gdx.graphics.glutils.FileTextureData data =
                    (com.badlogic.gdx.graphics.glutils.FileTextureData) texture.getTextureData();
            observe(data.getFileHandle().file().toPath());
        }
    }
    private final Set<Disposable> extras = Collections.newSetFromMap(new IdentityHashMap<Disposable, Boolean>());
    private BitmapFont fallbackFont;
    private Texture fallbackTexture;
    public Group root;

    public PreviewScene(LayoutDocument doc, Path base) {
        this.doc = doc;
        this.base = base;
    }

    public void create() {
        sourceTimes.clear();
        warnings.clear();
        missingFonts.clear();
        // 恢复草稿也没有原始文件，但必须解析完整子树；只有空白画布可以直接创建根。
        if (doc.file == null && doc.root.children.isEmpty()) {
            root = new Group();
            root.setSize(doc.width, doc.height);
            bind(doc.root, root);
        } else {
            Path path = doc.file == null ? base.resolve("recovery.json") : doc.file;
            Loader loader = new Loader(memoryFile(doc, path), doc);
            root = loader.createGroup();
            if (root == null) {
                throw new IllegalArgumentException("没有可显示的根节点");
            }
        }
        root.setPosition(0, 0);
    }

    //节点加入到map中存储
    private void bind(Node node, Actor actor) {
        actors.put(node, actor);
        nodes.put(actor, node);
    }


    private TextureRegion region(Path path, String name) {
        //格式化
        Path key = path.normalize();
        if (name != null && com.kw.gdx.layout.asset.AtlasManifest.isManifest(key))
            key = com.kw.gdx.layout.asset.AtlasManifest.atlasPath(key);
        FileHandle file = new FileHandle(key.toFile());
        Disposable loaded = assets.get(key);
        if (loaded == null) {
            observe(key);
            if (name == null) {
                loaded = new Texture(file);
            } else if (file.extension().equalsIgnoreCase("plist")) {
                loaded = new PlistAtlas(file);
            } else {
                loaded = new TextureAtlas(file);
            }
            assets.put(key, loaded);
            if (loaded instanceof TextureAtlas)
                for (Texture t : ((TextureAtlas)loaded).getTextures()) observe(t);
            if (loaded instanceof PlistAtlas)
                for (Texture t : ((PlistAtlas)loaded).getTextures()) observe(t);
        }
        if (loaded instanceof Texture) {
            return new TextureRegion((Texture) loaded);
        }
        TextureAtlas.AtlasRegion found =
                loaded instanceof PlistAtlas ?
                        ((PlistAtlas) loaded).findRegion(name)
                        : ((TextureAtlas) loaded).findRegion(name);
        if (found == null) {
            throw new IllegalArgumentException("合图中缺少 " + name);
        }
        return new TextureAtlas.AtlasRegion(found);
    }

    public BitmapFont font(Path file) {
        try {
            BitmapFont font = (BitmapFont) assets.computeIfAbsent(file.normalize(), p -> {
                observe(p);
                BitmapFont loaded = new BitmapFont(new FileHandle(p.toFile()));
                for (TextureRegion page : loaded.getRegions()) observe(page.getTexture());
                return loaded;
            });
            font.setUseIntegerPositions(false);
            font.getData().ascent = 0;
            font.getData().capHeight = font.getData().lineHeight;
            return font;
        } catch (RuntimeException ex) {
            throw new IllegalArgumentException("字体加载失败  " + file.getFileName() + "：" + ex.getMessage(), ex);
        }
    }

    /**
     * 字体缺失时使用的占位字体：程序生成的豆腐块字形，不依赖任何外部文件或 classpath 默认字体。
     * 这样缺少 .fnt（或其贴图）的布局依然能打开并保留文字节点，用户可在属性面板「字体」中重新选择。
     */
    public BitmapFont fallbackFont() {
        if (fallbackFont == null) fallbackFont = createFallbackFont();
        return fallbackFont;
    }

    private BitmapFont createFallbackFont() {
        Pixmap pixmap = new Pixmap(12, 16, Pixmap.Format.RGBA8888);
        pixmap.setBlending(Pixmap.Blending.None);
        pixmap.setColor(0f, 0f, 0f, 0f);
        pixmap.fill();
        pixmap.setBlending(Pixmap.Blending.SourceOver);
        pixmap.setColor(1f, 1f, 1f, .92f);
        pixmap.drawRectangle(1, 1, 10, 14);
        pixmap.drawLine(3, 4, 8, 11);
        pixmap.drawLine(8, 4, 3, 11);
        fallbackTexture = new Texture(pixmap);
        pixmap.dispose();
        fallbackTexture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);

        BitmapFont.BitmapFontData data = new BitmapFont.BitmapFontData();
        data.name = "missing-font";
        data.lineHeight = 20f;
        data.capHeight = 16f;
        data.ascent = 0f;
        data.descent = -4f;
        data.down = 22f;
        data.spaceXadvance = 6f;
        data.xHeight = 12f;
        data.glyphs[0] = new BitmapFont.Glyph[512];
        BitmapFont.Glyph tofu = new BitmapFont.Glyph();
        tofu.id = '?';
        tofu.width = 12;
        tofu.height = 16;
        tofu.xadvance = 13;
        data.missingGlyph = tofu;
        BitmapFont.Glyph space = new BitmapFont.Glyph();
        space.id = ' ';
        space.xadvance = 6;
        data.glyphs[0][' '] = space;

        BitmapFont font = new BitmapFont(data, new TextureRegion(fallbackTexture), false);
        font.setUseIntegerPositions(false);
        font.getData().ascent = 0;
        font.getData().capHeight = font.getData().lineHeight;
        return font;
    }

    /**
     * 合图重新打包后丢弃该路径的旧缓存，让后续请求读到新的 plist / 贴图；
     * 旧对象移入 extras 等场景销毁时再释放，保证仍引用旧合图的节点显示不受影响。
     */
    public void invalidateAtlas(Path file) {
        if (file == null) return;
        Path key = file.toAbsolutePath().normalize();
        sourceTimes.remove(key);
        Disposable old = assets.remove(key);
        if (old != null) extras.add(old);
    }

    public TextureRegion imageRegion(Node node) {
        com.badlogic.gdx.utils.JsonValue f = node.data.get("FileData");
        if (f == null) throw new IllegalArgumentException("图片没有资源路径");
        String atlas = f.getString("Plist", "");
        String path = f.getString("Path", "");
        return region(base.resolve(atlas.isEmpty() ? path : atlas), atlas.isEmpty() ? null : path.replace(".png", ""));
    }

    /** 按资源库条目加载纹理：独立图片直接加载，合图子图加载合图并查找区域。 */
    public TextureRegion textureRegion(AssetIndex.Art art) {
        if (art == null) throw new IllegalArgumentException("请选择纹理资源");
        if (art.region == null) {
            String lower = art.file.getFileName().toString().toLowerCase(java.util.Locale.ROOT);
            if (!(lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg")))
                throw new IllegalArgumentException("请选择图片或合图子图");
            return region(art.file, null);
        }
        return region(art.file, art.region);
    }

    public Node insert(Node selected, AssetIndex.Art art, Float x, Float y) {
        Node parent = selected;
        while (parent != null && (!(actors.get(parent) instanceof Group) || !"Group".equals(parent.kind())))
            parent = parent.parent;
        if (parent == null) parent = doc.root;
        Group group = (Group) actors.get(parent);
        Actor actor;
        String name = "Group", path = null, atlas = "";
        if (art == null) {
            actor = new Group();
            actor.setSize(240, 160);
        } else if (art.font()) {
            BitmapFont font = font(art.file);
            Label label = new Label("123", new Label.LabelStyle(font, com.badlogic.gdx.graphics.Color.WHITE));
            label.setAlignment(Align.center);
            label.setSize(Math.max(100, label.getPrefWidth()), Math.max(font.getLineHeight(), label.getPrefHeight()));
            actor = label;
            name = "Label";
            path = base.relativize(art.file).toString().replace('\\', '/');
        } else {
            TextureRegion region = region(art.file, art.region);
            actor = region instanceof TextureAtlas.AtlasRegion ?
                    new Image(new TextureAtlas.AtlasSprite((TextureAtlas.AtlasRegion) region)) : new Image(region);
            String relative = base.relativize(art.file).toString().replace('\\', '/');
            if (art.region != null) atlas = relative;
            path = art.region == null ? relative : art.region + ".png";
            name = art.title().replaceFirst("^.*/", "").replaceFirst("(?i)\\.(png|jpg)$", "");
        }
        float cx = x == null ? group.getWidth() / 2 : x;
        float cy = y == null ? group.getHeight() / 2 : y;
        if (x != null) {
            com.badlogic.gdx.math.Vector2 local = group.stageToLocalCoordinates(new com.badlogic.gdx.math.Vector2(x, y));
            cx = local.x;
            cy = local.y;
        }
        String unique = name;
        for (int i = 2; root.findActor(unique) != null; i++) unique = name + i;
        actor.setName(unique);
        actor.setOrigin(actor.getWidth() / 2, actor.getHeight() / 2);
        cx = Pose.hundredths(cx).floatValue();
        cy = Pose.hundredths(cy).floatValue();
        actor.setPosition(cx - actor.getOriginX(), cy - actor.getOriginY());
        group.addActor(actor);
        Node node = doc.insert(parent, unique, path, atlas, cx, cy, actor.getWidth(), actor.getHeight());
        bind(node, actor);
        return node;
    }

    public Node instantiate(Path file, Node parent) throws java.io.IOException {
        return instantiate(Prefab.load(file, doc, base, parent), file, parent);
    }

    public Node duplicate(Node source) {
        return instantiate(Prefab.duplicate(source, doc), base.resolve("duplicate.json"), source.parent);
    }

    public Node paste(Prefab.Clipboard clipboard, int at, Node parent) {
        return instantiate(clipboard.materialize(at, doc, base, parent), base.resolve("paste.json"), parent);
    }

    // 解析同一份快照，防止后台读 JSON 到 GL 创建场景之间磁盘再次被修改。
    private static FileHandle memoryFile(LayoutDocument copy, Path file) {
        String json = copy.json.toJson(com.badlogic.gdx.utils.JsonWriter.OutputType.json);
        return new FileHandle(file.toFile()) {
            @Override
            public String readString(String charset) {
                return json;
            }
        };
    }

    private Node instantiate(LayoutDocument copy, Path file, Node parent) {
        Node node = copy.root.children.get(0);
        Group wrapper;
        try {
            wrapper = new Loader(memoryFile(copy, file), copy).createGroup();
        } catch (RuntimeException ex) {
            Prefab.walk(copy.root, n -> nodes.remove(actors.remove(n)));
            throw ex;
        }
        actors.remove(copy.root);
        nodes.remove(wrapper);
        Actor actor = actors.get(node);
        actor.remove();
        node.parent = parent;
        // The wrapper only serves as a parser input. The inserted subtree belongs to the live document.
        if (!parent.data.has("Children"))
            parent.data.addChild("Children", new com.badlogic.gdx.utils.JsonValue(
                    com.badlogic.gdx.utils.JsonValue.ValueType.array));
        doc.attach(node);
        ((Group) actors.get(parent)).addActor(actor);
        return node;
    }

    /** 仅用于没有撤销记录的后台页。保留文档，重新显示时按同一份 JSON 构造 Actor。 */
    void releasePreview() {
        dispose();
        actors.clear();
        nodes.clear();
        root = null;
    }

    @Override
    public void dispose() {
        for (Disposable d : assets.values()) d.dispose();
        for (Disposable d : extras) d.dispose();
        assets.clear();
        extras.clear();
        if (fallbackFont != null) {
            fallbackFont.dispose();
            fallbackFont = null;
        }
        if (fallbackTexture != null) {
            fallbackTexture.dispose();
            fallbackTexture = null;
        }
    }

    private final class Loader extends ManagerUIEditor {
        private final Map<ObjectData, Node> source = new IdentityHashMap<>();
        /** 当前正在解析的节点，用于把字体警告归到具体节点名下。 */
        private ObjectData parsing;

        public Loader(FileHandle file, LayoutDocument sourceDoc) {
            super(file);
            map(getExport1().Content.Content.ObjectData, sourceDoc.root);
        }

        private void map(ObjectData widget, Node node) {
            source.put(widget, node);
            if (widget.Children != null)
                for (int i = 0; i < widget.Children.size(); i++)
                    map(widget.Children.get(i), node.children.get(i));
        }

        @Override
        public Actor parseWidget(Group parent, ObjectData widget) {
            Node node = source.get(widget);
            ObjectData outer = parsing;
            parsing = widget;
            try {
                return parseWidgetBody(parent, widget, node);
            } finally {
                parsing = outer;
            }
        }

        private Actor parseWidgetBody(Group parent, ObjectData widget, Node node) {
            Actor actor;
            try {
                actor = super.parseWidget(parent, widget);
            } catch (RuntimeException e) {
                if (!"TextBMFontObjectData".equals(widget.ctype)) throw e;
                warnings.add(widget.Name + "  " + node.resource() + "  " + e.getMessage());
                actor = new Image();
                actor.setName(widget.Name);
                actor.setSize(widget.Size.X, widget.Size.Y);
                if (widget.AnchorPoint != null)
                    actor.setOrigin(widget.AnchorPoint.ScaleX * widget.Size.X, widget.AnchorPoint.ScaleY * widget.Size.Y);
                if (widget.Position != null)
                    actor.setPosition(widget.Position.X - actor.getOriginX(), widget.Position.Y - actor.getOriginY());
            }
            if (actor == null) throw new IllegalArgumentException("暂不支持 " + widget.ctype);
            if (actor instanceof Table && !((Table) actor).isTransform() &&
                    (actor.getRotation() % 360 != 0 || actor.getScaleX() != 1 || actor.getScaleY() != 1)) {
                ((Table) actor).setTransform(true);
            }
            bind(node, actor);
            // CCPanel creates a private solid-color texture for its Table background.
            if (actor instanceof Table && ((Table) actor).getBackground() instanceof TextureRegionDrawable) {
                TextureRegionDrawable bg = (TextureRegionDrawable) ((Table) actor).getBackground();
                extras.add(bg.getRegion().getTexture());
            }
            return actor;
        }

        @Override
        public TextureRegion findTextureRegion(ObjectData widget, FileData f) {
            if (f == null || f.Path == null || f.Path.isEmpty()) return null;
            boolean single = f.Plist == null || f.Plist.isEmpty();
            Path path = base.resolve(single ? f.Path : f.Plist).normalize();
            observe(path);
            if (!java.nio.file.Files.isRegularFile(path))
                throw new IllegalArgumentException("文件不存在  " + path);
            return region(path, single ? null : f.Path.replace(".png", ""));
        }

        @Override
        public Drawable findDrawable(ObjectData widget, FileData f) {
            try {
                return super.findDrawable(widget, f);
            } catch (RuntimeException e) {
                warnings.add(widget.Name + "  " + (f == null ? "" : f.Path) + "  " + e.getMessage());
                return null;
            }
        }

        @Override
        public BitmapFont findBitmapFont(FileData f) {
            String path = f == null || f.Path == null ? "" : f.Path.trim();
            String owner = parsing == null || parsing.Name == null || parsing.Name.isEmpty() ? "" : parsing.Name + "  ";
            if (path.isEmpty()) {
                warnings.add(owner + "位图字体没有设置路径，已用默认字体显示；选中该文字后在属性面板「字体」中重新选择");
                missingFonts.add("");
                return fallbackFont();
            }
            Path file = base.resolve(path).normalize();
            try {
                return font(file);
            } catch (RuntimeException ex) {
                String reason = java.nio.file.Files.isRegularFile(file) ? "字体贴图缺失或无法解析" : "字体文件不存在";
                warnings.add(owner + path + "  " + reason + "，已用默认字体显示；选中该文字后在属性面板「字体」中更换");
                missingFonts.add(path);
                return fallbackFont();
            }
        }

        /** 普通文本（TTF FontResource）预览：替换掉依赖 classpath 默认字体的 new BitmapFont()。 */
        @Override
        public TTFLabelStyle createLabelStyle(ObjectData option, String text, Color color) {
            BitmapFont font = fallbackFont();
            font.setUseIntegerPositions(false);
            font.getData().ascent = 0;
            font.getData().capHeight = font.getData().lineHeight;
            return new TTFLabelStyle(new Label.LabelStyle(font, color), null, option.FontSize);
        }
    }
}
