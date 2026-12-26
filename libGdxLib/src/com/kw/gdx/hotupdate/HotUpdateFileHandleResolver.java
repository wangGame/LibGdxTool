package com.kw.gdx.hotupdate;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.assets.loaders.FileHandleResolver;
import com.badlogic.gdx.files.FileHandle;

import java.io.File;

/**
 * 热更优先的 FileHandleResolver：先查热更落地目录，未命中再回退到包内 assets。
 * 未设置 externalDir 时行为与 InternalFileHandleResolver 完全一致。
 */
public class HotUpdateFileHandleResolver implements FileHandleResolver {
    private static volatile String externalDir;

    public static void setExternalDir(String dir) {
        externalDir = dir;
    }

    public static String getExternalDir() {
        return externalDir;
    }

    @Override
    public FileHandle resolve(String fileName) {
        if (externalDir != null && externalDir.length() > 0 && Gdx.files != null) {
            String normalized = fileName.replace('\\', '/');
            String base = externalDir.replace('\\', '/');
            if (base.endsWith("/")) {
                base = base.substring(0, base.length() - 1);
            }
            FileHandle patched = new File(base).isAbsolute()
                    ? Gdx.files.absolute(base + "/" + normalized)
                    : Gdx.files.external(base + "/" + normalized);
            if (patched.exists()) {
                return patched;
            }
        }
        return Gdx.files.internal(fileName);
    }
}
