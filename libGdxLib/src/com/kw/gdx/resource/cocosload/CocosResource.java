package com.kw.gdx.resource.cocosload;

import com.badlogic.gdx.scenes.scene2d.Group;
import com.kw.gdx.asset.Asset;
import com.kw.gdx.utils.log.NLog;
import com.ui.ManagerUIEditor;
import com.ui.loader.ManagerUILoader;

public class CocosResource {

    /** 统一走 LayoutResource，自动识别 .layout.json 路径与资源根目录。 */
    public static Group loadFile(String resourcePath){
        if (resourcePath == null) {
            return new Group();
        }
        return LayoutResource.load(resourcePath);
    }

    /** 异步加载布局，不阻塞主线程。 */
    public static void loadAsync(String resourcePath, LayoutResource.Callback callback) {
        if (resourcePath == null) {
            if (callback != null) {
                callback.onLoaded(new Group());
            }
            return;
        }
        LayoutResource.loadAsync(resourcePath, callback);
    }

    public static ManagerUIEditor loadFil1e1(String resourcePath){
        if (resourcePath!=null) {
            if (!Asset.getAsset().getAssetManager().isLoaded(resourcePath)){
                ManagerUILoader.ManagerUIParameter managerUIParameter1 =
                        new ManagerUILoader.ManagerUIParameter("cocos/", Asset.getAsset().getAssetManager());
                Asset.getAsset().getAssetManager().load(resourcePath, ManagerUIEditor.class, managerUIParameter1);
                Asset.getAsset().getAssetManager().finishLoading();
            }
            ManagerUIEditor managerUIEditor = Asset.getAsset().getAssetManager().get(resourcePath);
            return managerUIEditor;
        }
        return null;
    }

    public static void loadFile1(String resourcePath){
        if (resourcePath!=null) {
            if (!Asset.getAsset().getAssetManager().isLoaded(resourcePath)) {
                ManagerUILoader.ManagerUIParameter managerUIParameter1 =
                        new ManagerUILoader.ManagerUIParameter("ccs/", Asset.getAsset().getAssetManager());
                Asset.getAsset().getAssetManager().load(resourcePath, ManagerUIEditor.class, managerUIParameter1);
                Asset.getAsset().getAssetManager().finishLoading();
            }
        }
    }

    public static void unLoadFile(String path){
        if (path != null) {
            NLog.i("%s dispose", path);
            LayoutResource.unload(path);
        }
    }
}
