package com.kw.gdx.layout.core;
import com.kw.gdx.layout.core.LayoutDocument.Node;
import com.kw.gdx.layout.core.Pose;


import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.scenes.scene2d.Actor;

/**
 * 复杂拖拽交互
 *
 * 数值	操作
 * -1	移动
 * 0～7	八个缩放控制点
 * 8	旋转
 * 9	Anchor 原点
 *
 *
 */
public final class Gesture {
    public static final int MOVE = -1, ROTATE = 8, ANCHOR = 9;
    public static final float[] U = {0, .5f, 1, 1, 1, .5f, 0, 0};
    public static final float[] V = {0, 0, 0, .5f, 1, 1, 1, .5f};
    public final Node node;
    public final Actor actor;
    public final Pose start;
    public final int handle;
    private final Vector2 down;
    private final boolean stretch, linked;
    private float rotationDelta;

    public Gesture(Node node, Actor actor, Vector2 stagePoint, int handle, boolean scale) {
        this(node, actor, stagePoint, handle, scale, false);
    }

    public Gesture(Node node, Actor actor, Vector2 stagePoint, int handle, boolean scale, boolean linked) {
        this.linked = linked;
        this.node = node;
        this.actor = actor;
        this.handle = handle;
        this.stretch = scale;
        start = new Pose(node, actor);
        down = parent(stagePoint);
    }

    private static float nonzero(float value) {
        return Math.abs(value) < .001f ? Math.copySign(.001f, value) : value;
    }

    public static Vector2[] handles(Actor a, float px) {
        Vector2[] points = new Vector2[10];
        for (int i = 0; i < 8; i++)
            points[i] = a.localToStageCoordinates(new Vector2(a.getWidth() * U[i], a.getHeight() * V[i]));
        Vector2 up = points[5].cpy().sub(points[1]);
        if (up.isZero()) up.set(0, 1);
        points[ROTATE] = up.nor().scl(34 * px).add(points[5]);
        points[ANCHOR] = a.localToStageCoordinates(new Vector2(a.getOriginX(), a.getOriginY()));
        return points;
    }

    private Vector2 parent(Vector2 stage) {
        return actor.hasParent() ? actor.getParent().stageToLocalCoordinates(stage.cpy()) : stage.cpy();
    }

    /** 小图保持真实轮廓，仅把操作手柄向外推，让中心仍可抓取。单位为舞台坐标。 */
    public static void spaceHandles(Vector2[] points, float px) {
        float min = 28 * px;
        if (points[0].dst2(points[2]) >= min * min && points[0].dst2(points[6]) >= min * min) return;
        Vector2 x = points[2].cpy().sub(points[0]);
        Vector2 y = points[6].cpy().sub(points[0]);
        if (x.isZero()) x.set(1, 0);
        if (y.isZero()) y.set(0, 1);
        x.setLength(Math.max(0, min - x.len()));
        y.setLength(Math.max(0, min - y.len()));
        for (int i = 0; i < 8; i++)
            points[i].mulAdd(x, U[i] - .5f).mulAdd(y, V[i] - .5f);
        points[ROTATE].mulAdd(y, .5f);
    }

    public Pose update(Vector2 stage, boolean snap) {
        Vector2 point = parent(stage);
        Vector2 delta = point.cpy().sub(down);
        Pose p = new Pose(start);
        if (delta.isZero() && handle != ROTATE) return p;
        if (handle == MOVE) {
            p.x += delta.x;
            p.y += delta.y;
        } else if (handle == ROTATE) {
            Vector2 center = start.point(start.ax, start.ay);
            Vector2 from = down.cpy().sub(center);
            point.sub(center);
            // atan2 在正负 180° 处换符号，取离上一帧最近的一圈。指针经过锚点时保持角度。
            if (!point.isZero() && !from.isZero()) {
                float angle = (float)Math.toDegrees(Math.atan2(from.crs(point), from.dot(point)));
                rotationDelta = angle + 360f * Math.round((rotationDelta - angle) / 360f);
            }
            p.rotation = start.rotation + rotationDelta;
            if (snap) p.rotation = 15 * Math.round(p.rotation / 15f);
            if (p.rotation != start.rotation) p.transform = true;
        } else {
            delta.rotateDeg(-start.rotation);
            if (handle == ANCHOR) {
                if (p.w * p.h * p.scaleX() * p.scaleY() == 0) return p;
                p.pivot(start.ax + delta.x / (p.w * p.scaleX()), start.ay + delta.y / (p.h * p.scaleY()));
            } else {
                float u = U[handle], v = V[handle];
                Vector2 fixed = start.point(1 - u, 1 - v);
                if (stretch) {
                    if (u != .5f && p.w != 0)
                        p.sx = nonzero(start.sx + delta.x * (2 * u - 1) / p.w * (p.font ? start.sx : 1));
                    if (v != .5f && p.h != 0)
                        p.sy = nonzero(start.sy + delta.y * (2 * v - 1) / p.h * (p.font ? start.sy : 1));
                    boolean driveY = p.sx == start.sx || Math.abs((p.sy - start.sy) * start.sx) > Math.abs((p.sx - start.sx) * start.sy);
                    p.scaleFrom(start, linked, driveY);
                } else {
                    if (u != .5f && p.scaleX() != 0)
                        p.w = Math.max(1, start.w + delta.x * (2 * u - 1) / p.scaleX());
                    if (v != .5f && p.scaleY() != 0)
                        p.h = Math.max(1, start.h + delta.y * (2 * v - 1) / p.scaleY());
                }
                p.keepPoint(1 - u, 1 - v, fixed);
            }
        }
        return p.valid() ? p : start;
    }
}
