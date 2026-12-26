package com.kw.gdx.resource.cocosload;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.assets.AssetManager;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.kw.gdx.asset.Asset;
import com.kw.gdx.utils.log.NLog;
import com.ui.ManagerUIEditor;
import com.ui.loader.ManagerUILoader;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Layout Studio 产物(.layout.json) 运行时直读。
 * 自动补全文件后缀/目录、根据 UsedResources 与 FileData.Path 推断资源根目录，
 * 避免旧版 CocosResource 硬编码 "cocos/" 导致非 cocos 目录布局找不到图片。
 * 同时提供不阻塞主线程的 loadAsync()，由 BaseGame.render() 驱动进度。
 */
public class LayoutResource {
    public interface FileExists {
        boolean exists(String path);
    }

    public interface Callback {
        void onLoaded(Group group);

        void onError(String path, Throwable error);
    }

    private static final class PendingLoad {
        final String path;
        final Callback callback;

        PendingLoad(String path, Callback callback) {
            this.path = path;
            this.callback = callback;
        }
    }

    private static final String[] PREFIXES = {"", "cocos/", "layouts/"};
    private static final String[] SUFFIXES = {".layout.json", ".json", ""};
    private static final List<PendingLoad> pending = new ArrayList<PendingLoad>();

    /** 归一化路径：统一分隔符，去掉 assets/ 前缀。 */
    public static String normalizePath(String path) {
        if (path == null) {
            return "";
        }
        String normalized = path.replace('\\', '/').trim();
        while (normalized.startsWith("/")) {
            normalized = normalized.substring(1);
        }
        if (normalized.startsWith("assets/")) {
            normalized = normalized.substring("assets/".length());
        }
        return normalized;
    }

    /** 按常见目录与后缀探测布局文件真实路径；找不到时返回 .layout.json 归一化路径。 */
    public static String resolvePath(String layoutPath, FileExists exists) {
        String normalized = normalizePath(layoutPath);
        if (normalized.length() == 0) {
            return "";
        }
        if (exists != null && exists.exists(normalized)) {
            return normalized;
        }
        String base = normalized;
        if (base.endsWith(".layout.json")) {
            base = base.substring(0, base.length() - ".layout.json".length());
        } else if (base.endsWith(".json")) {
            base = base.substring(0, base.length() - ".json".length());
        }
        for (String prefix : PREFIXES) {
            for (String suffix : SUFFIXES) {
                String candidate = prefix + base + suffix;
                if (exists != null && exists.exists(candidate)) {
                    return candidate;
                }
            }
        }
        return base + ".layout.json";
    }

    /** 读取 Layout Studio 导出的 ResourceRoot 字段（可能为 null）。 */
    public static String detectResourceRoot(String json) {
        if (json == null || json.trim().length() == 0) {
            return "";
        }
        JsonValue root = new JsonReader().parse(json);
        if (root == null) {
            return "";
        }
        String value = root.getString("ResourceRoot", "");
        return value == null ? "" : value.trim();
    }

    /** 收集布局引用的全部资源路径（UsedResources + FileData.Path/Plist + BMFont）。 */
    public static List<String> collectResourcePaths(String json) {
        Set<String> collected = new LinkedHashSet<String>();
        if (json == null || json.trim().length() == 0) {
            return new ArrayList<String>(collected);
        }
        JsonValue root = new JsonReader().parse(json);
        if (root == null) {
            return new ArrayList<String>(collected);
        }
        JsonValue content = root.get("Content");
        JsonValue gameFileData = content != null ? content.get("Content") : null;
        if (gameFileData == null) {
            gameFileData = root;
        }
        JsonValue used = gameFileData.get("UsedResources");
        if (used != null) {
            for (JsonValue item : used) {
                addResource(collected, item.asString());
            }
        }
        JsonValue objectData = gameFileData.get("ObjectData");
        if (objectData != null) {
            collectFromNode(objectData, collected);
        }
        return new ArrayList<String>(collected);
    }

    /**
     * 根据资源实际存在情况推断 ManagerUILoader 需要的 dirName。
     * 例如 assets/cocos/1_2_3_reset.layout.json 应返回 "cocos/"，
     * 而 assets/ 根目录的 .layout.json 或带 ResourceRoot=assets 的布局返回 ""。
     */
    public static String chooseResourceDir(String resolvedPath, String json, FileExists exists) {
        String resourceRoot = detectResourceRoot(json);
        if ("assets".equalsIgnoreCase(resourceRoot)) {
            return "";
        }
        String parent = parentDir(normalizePath(resolvedPath));
        List<String> candidates = new ArrayList<String>();
        if (parent.length() > 0) {
            candidates.add(parent);
        }
        candidates.add("");
        candidates.add("cocos/");
        List<String> resources = collectResourcePaths(json);
        String best = null;
        int bestScore = 0;
        for (String candidate : candidates) {
            int score = 0;
            for (String resource : resources) {
                if (exists != null && exists.exists(joinPath(candidate, resource))) {
                    score++;
                }
            }
            if (score > bestScore) {
                bestScore = score;
                best = candidate;
            }
        }
        if (best != null) {
            return best;
        }
        return parent.length() > 0 ? parent : "cocos/";
    }

    /** 同步加载布局并构建 scene2d Group（保留旧 loadFile 的同步语义）。 */
    public static Group load(String path) {
        String resolved = resolvePath(path, runtimeExists());
        String json = readJson(resolved);
        String dirName = chooseResourceDir(resolved, json, runtimeExists());
        AssetManager assetManager = Asset.getAsset().getAssetManager();
        if (!assetManager.isLoaded(resolved)) {
            assetManager.load(resolved, ManagerUIEditor.class,
                    new ManagerUILoader.ManagerUIParameter(dirName, assetManager));
            assetManager.finishLoading();
        }
        return assetManager.get(resolved, ManagerUIEditor.class).createGroup();
    }

    /** 异步入队加载，不调用 finishLoading()；由 update() 分帧推进并回调。 */
    public static void loadAsync(String path, Callback callback) {
        String resolved = resolvePath(path, runtimeExists());
        String json = readJson(resolved);
        String dirName = chooseResourceDir(resolved, json, runtimeExists());
        AssetManager assetManager = Asset.getAsset().getAssetManager();
        if (!assetManager.isLoaded(resolved)) {
            assetManager.load(resolved, ManagerUIEditor.class,
                    new ManagerUILoader.ManagerUIParameter(dirName, assetManager));
        }
        pending.add(new PendingLoad(resolved, callback));
    }

    /** 由 BaseGame.render() 调用；无待加载布局时直接返回 false。 */
    public static boolean update() {
        if (pending.isEmpty()) {
            return false;
        }
        AssetManager assetManager = Asset.getAsset().getAssetManager();
        boolean stillLoading = assetManager.update();
        for (Iterator<PendingLoad> it = pending.iterator(); it.hasNext(); ) {
            PendingLoad load = it.next();
            if (!stillLoading || assetManager.isLoaded(load.path)) {
                if (assetManager.isLoaded(load.path)) {
                    try {
                        if (load.callback != null) {
                            load.callback.onLoaded(assetManager.get(load.path, ManagerUIEditor.class).createGroup());
                        }
                    } catch (Throwable t) {
                        if (load.callback != null) {
                            load.callback.onError(load.path, t);
                        }
                    }
                } else if (load.callback != null) {
                    load.callback.onError(load.path, new IllegalStateException("Failed to load layout: " + load.path));
                }
                it.remove();
            }
        }
        return stillLoading;
    }

    public static void unload(String path) {
        String resolved = resolvePath(path, runtimeExists());
        AssetManager assetManager = Asset.getAsset().getAssetManager();
        if (assetManager.isLoaded(resolved)) {
            assetManager.unload(resolved);
        }
    }

    public static int getPendingCount() {
        return pending.size();
    }

    public static FileExists runtimeExists() {
        return new FileExists() {
            @Override
            public boolean exists(String path) {
                if (Gdx.files == null) {
                    return false;
                }
                return Gdx.files.internal(path).exists() || Gdx.files.local(path).exists();
            }
        };
    }

    private static String readJson(String path) {
        if (Gdx.files == null || path == null || path.length() == 0) {
            return "";
        }
        FileHandle file = Gdx.files.internal(path);
        if (!file.exists()) {
            file = Gdx.files.local(path);
        }
        if (!file.exists()) {
            NLog.e("LayoutResource not found: %s", path);
            return "";
        }
        return file.readString("UTF-8");
    }

    private static void collectFromNode(JsonValue node, Set<String> collected) {
        if (node == null) {
            return;
        }
        JsonValue fileData = node.get("FileData");
        if (fileData != null) {
            addResource(collected, fileData.getString("Path", ""));
            addResource(collected, fileData.getString("Plist", ""));
        }
        JsonValue bmFont = node.get("LabelBMFontFile_CNB");
        if (bmFont != null) {
            addResource(collected, bmFont.getString("Path", ""));
        }
        JsonValue children = node.get("Children");
        if (children != null) {
            for (JsonValue child : children) {
                collectFromNode(child, collected);
            }
        }
    }

    private static void addResource(Set<String> collected, String path) {
        if (path != null && path.trim().length() > 0) {
            collected.add(path.replace('\\', '/').trim());
        }
    }

    private static String parentDir(String path) {
        int index = path.lastIndexOf('/');
        return index < 0 ? "" : path.substring(0, index + 1);
    }

    private static String joinPath(String dir, String resource) {
        if (dir == null || dir.length() == 0) {
            return resource;
        }
        if (dir.endsWith("/")) {
            return dir + resource;
        }
        return dir + "/" + resource;
    }
}
