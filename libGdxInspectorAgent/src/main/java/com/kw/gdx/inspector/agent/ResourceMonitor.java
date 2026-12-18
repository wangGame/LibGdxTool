package com.kw.gdx.inspector.agent;

import com.badlogic.gdx.assets.AssetManager;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.TextureData;
import com.badlogic.gdx.graphics.glutils.FileTextureData;
import com.badlogic.gdx.utils.Array;
import com.kw.gdx.inspector.protocol.Profile;

import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Lifecycle hooks may run on loader threads. Never acquire an AssetManager lock under the registry lock.
 */
public final class ResourceMonitor {
    private static final AtomicInteger ids = new AtomicInteger();
    private static final List<Manager> managers = new ArrayList<>();
    private static final ReferenceQueue<Texture> collected = new ReferenceQueue<>();
    private static final Map<Integer, List<Image>> textures = new HashMap<>();
    private static final ArrayDeque<String> missing = new ArrayDeque<>();
    private static int disposed, lost;

    public static synchronized void manager(AssetManager manager) {
        if (!InspectorAgent.enabled) return;
        managers.removeIf(m -> m.get() == null);
        for (Manager m : managers) if (m.get() == manager) return;
        managers.add(new Manager(manager));
    }

    public static synchronized void created(Texture t) {
        if (!InspectorAgent.enabled) return;
        drain();
        Image image = new Image(t);
        image.source = Sources.caller().replace("\n    ", " ");
        textures.computeIfAbsent(image.hash, k -> new ArrayList<>()).add(image);
    }

    public static synchronized void deleted(Texture t) {
        if (!InspectorAgent.enabled) return;
        int hash = System.identityHashCode(t);
        List<Image> bucket = textures.get(hash);
        if (bucket != null && bucket.removeIf(ref -> ref.get() == t)) {
            disposed++;
            if (bucket.isEmpty()) textures.remove(hash);
        }
    }

    private static void drain() {
        Image image;
        while ((image = (Image) collected.poll()) != null) {
            List<Image> bucket = textures.get(image.hash);
            if (bucket == null || !bucket.remove(image)) continue;
            if (bucket.isEmpty()) textures.remove(image.hash);
            lost++;
            missing.addFirst(image.name + "   ·   " + image.source);
            if (missing.size() > 16) missing.removeLast();
        }
    }

    static synchronized void clearMissing() {
        drain();
        missing.clear();
    }

    private static synchronized List<Manager> managers() {
        managers.removeIf(m -> m.get() == null);
        return new ArrayList<>(managers);
    }

    static void sample(Profile p) {
        Set<Texture> seen = Collections.newSetFromMap(new IdentityHashMap<Texture, Boolean>());
        for (Manager owner : managers()) {
            AssetManager manager = owner.get();
            if (manager == null) continue;
            synchronized (manager) {
                p.managers++;
                p.queued += manager.getQueuedAssets();
                p.loaded += manager.getLoadedAssets();
                Set<String> names = new HashSet<>();
                for (String path : manager.getAssetNames()) {
                    names.add(path);
                    Object value = manager.get(path);
                    Asset asset = owner.loaded.get(path);
                    if (asset == null || asset.get() != value)
                        owner.loaded.put(path, asset = new Asset(value));
                    Array<String> deps = manager.getDependencies(path);
                    row(p, asset.token, owner.name, path, manager.getAssetType(path).getSimpleName(),
                            manager.getReferenceCount(path), deps == null ? "" : deps.toString(", "), value, seen);
                }
                owner.loaded.keySet().retainAll(names);
            }
        }
        List<Image> direct = new ArrayList<>();
        synchronized (ResourceMonitor.class) {
            drain();
            p.disposed = disposed;
            p.lost = lost;
            for (String name : missing)
                p.watches.add(new String[]{"未见 dispose", "Texture", name, "已被 GC", "—", "—"});
            for (List<Image> bucket : textures.values()) direct.addAll(bucket);
        }
        for (Image image : direct) {
            Texture t = image.get();
            if (t == null || t.getTextureObjectHandle() == 0) continue;
            if (t.getTextureData() instanceof FileTextureData)
                image.name = ((FileTextureData) t.getTextureData()).getFileHandle().path();
            if (!seen.contains(t))
                row(p, image.token, "独立", image.name + "   ·   " + image.source, "Texture", -1, "", t, seen);
        }
    }

    private static void row(Profile p, int id, String owner, String path, String type, int refs,
                            String deps, Object value, Set<Texture> seen) {
        String size = "", kib = "";
        if (value instanceof Texture) {
            Texture t = (Texture) value;
            if (t.getTextureObjectHandle() == 0) size = "句柄为 0";
            else {
                int w = t.getWidth(), h = t.getHeight();
                size = w + " × " + h;
                TextureData data = t.getTextureData();
                long bytes = estimate(w, h, data != null && data.useMipMaps());
                kib = Long.toString((bytes + 1023) / 1024);
                if (seen.add(t)) {
                    p.textureBytes += bytes;
                    p.textures++;
                }
            }
        }
        if (p.assets.size() < Profile.MAX_ASSETS)
            p.assets.add(new String[]{Integer.toString(id), owner, path, type, refs < 0 ? "" : Integer.toString(refs), size, kib, deps});
    }

    // RGBA8888 equivalent, including every mip level. Not a driver memory query.
    static long estimate(int w, int h, boolean mipmaps) {
        long bytes = 4L * w * h;
        while (mipmaps && (w > 1 || h > 1)) {
            w = Math.max(1, w / 2);
            h = Math.max(1, h / 2);
            bytes += 4L * w * h;
        }
        return bytes;
    }

    static String unload(int token) {
        for (Manager owner : managers()) {
            AssetManager manager = owner.get();
            if (manager == null) continue;
            for (Map.Entry<String, Asset> e : owner.loaded.entrySet()) {
                if (e.getValue().token == token) return unload(manager, e.getKey(), e.getValue());
            }
        }
        return "列表已过期，请重新选择";
    }

    static String unload(AssetManager manager, String path, Asset expected) {
        Object value = expected.get();
        if (value == null) return "资源已回收，操作取消";
        // Check other managers separately to avoid nested locks across loader threads.
        for (Manager owner : managers()) {
            AssetManager other = owner.get();
            if (other == null || other == manager) continue;
            synchronized (other) {
                for (String key : other.getAssetNames())
                    if (other.get(key) == value)
                        return "其他管理器也在使用  " + owner.name + "  " + key;
            }
        }
        synchronized (manager) {
            if (manager.getQueuedAssets() != 0) return "仍在加载，请稍后再试";
            if (!manager.isLoaded(path) || manager.get(path) != value) return "资源已变化，操作取消";
            if (manager.getReferenceCount(path) != 1) return "引用数不为 1，操作取消";
            for (String other : manager.getAssetNames()) {
                Array<String> dependencies = manager.getDependencies(other);
                if (dependencies != null && dependencies.contains(path, false))
                    return "仍被依赖  " + other;
                if (!path.equals(other) && manager.get(other) == value)
                    return "存在共享对象  " + other;
            }
            manager.unload(path);
            return "已卸载  " + path;
        }
    }

    static final class Asset extends WeakReference<Object> {
        final int token = ids.incrementAndGet();

        Asset(Object object) {
            super(object);
        }
    }

    static final class Manager extends WeakReference<AssetManager> {
        final String name = "M" + ids.incrementAndGet();
        final Map<String, Asset> loaded = new HashMap<>();

        Manager(AssetManager manager) {
            super(manager);
        }
    }

    private static final class Image extends WeakReference<Texture> {
        final int hash, token = ids.incrementAndGet();
        String name, source;

        Image(Texture t) {
            super(t, collected);
            hash = System.identityHashCode(t);
            name = "Texture #" + token;
        }
    }
}
