package com.kw.gdx.layout.edit;

import com.badlogic.gdx.scenes.scene2d.Actor;
import com.kw.gdx.layout.canvas.PreviewScene;
import com.kw.gdx.layout.core.History;
import com.kw.gdx.layout.core.LayoutDocument.Node;
import com.kw.gdx.layout.core.Pose;

import java.util.Set;

/** 只保存值，允许跨布局使用，不持有旧布局的 Actor 或纹理。 */
public final class PropertyClipboard {
    public enum Field {
        POSITION("位置"), SIZE("尺寸"), SCALE("缩放"), ROTATION("旋转"),
        ANCHOR("锚点"), COLOR("颜色"), ALL("全部变换和颜色");

        public final String title;
        Field(String title) { this.title = title; }
    }

    private Pose source;

    public void copy(Node node, Actor actor) {
        source = new Pose(node, actor);
    }

    public boolean available() {
        return source != null;
    }

    public void paste(PreviewScene scene, History history, Set<Node> nodes, Field field) {
        if (source == null || nodes.isEmpty()) return;
        history.together(nodes.iterator().next(), false, () -> {
            for (Node node : nodes) {
                if (node.parent == null) continue;
                Actor actor = scene.actors.get(node);
                Pose old = new Pose(node, actor);
                Pose p = new Pose(old);
                boolean all = field == Field.ALL;
                if (all || field == Field.COLOR) p.rgba = source.rgba;
                if (all || field == Field.ROTATION) {
                    p.rotation = source.rotation;
                    if (p.rotation != old.rotation) p.transform = true;
                }
                if (all || field == Field.SCALE) {
                    p.sx = source.sx;
                    p.sy = source.sy;
                    p.scaleFrom(old, false, false);
                }
                if (all || field == Field.SIZE) {
                    p.w = source.w;
                    p.h = source.h;
                }
                if (all || field == Field.ANCHOR) {
                    p.ax = source.ax;
                    p.ay = source.ay;
                }
                // 与面板一致，Position 是父级坐标中的锚点，改尺寸时不移动它。
                if (all || field == Field.POSITION) {
                    p.x = source.x + source.ax * source.w - p.ax * p.w;
                    p.y = source.y + source.ay * source.h - p.ay * p.h;
                } else if (p.ax != old.ax || p.ay != old.ay || p.w != old.w || p.h != old.h) {
                    p.x = old.x + old.ax * old.w - p.ax * p.w;
                    p.y = old.y + old.ay * old.h - p.ay * p.h;
                }
                if (!p.valid() || (p.sx == 0 && old.sx != 0) || (p.sy == 0 && old.sy != 0)
                        || (!p.rgba.equals(old.rgba) && p.rgba.endsWith("00")))
                    throw new IllegalArgumentException("粘贴失败，请检查尺寸、缩放和透明度");
                history.edit(node, actor, old, p);
            }
        });
    }
}
