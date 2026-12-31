package com.kw.gdx.layout.canvas;

import com.badlogic.gdx.utils.Disposable;

/** 共用 Board 的 GL 上下文，创建资源和释放资源都在 GL 帧中进行。 */
public interface OffscreenPreview extends Disposable {
    void render(float delta);
}
