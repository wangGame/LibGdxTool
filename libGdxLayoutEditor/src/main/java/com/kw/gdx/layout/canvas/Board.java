package com.kw.gdx.layout.canvas;
import com.kw.gdx.layout.asset.AssetIndex;
import com.kw.gdx.layout.canvas.Artwork;
import com.kw.gdx.layout.canvas.DeviceFrame;
import com.kw.gdx.layout.canvas.PreviewScene;
import com.kw.gdx.layout.core.Gesture;
import com.kw.gdx.layout.core.History;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.LayoutDocument.Node;
import com.kw.gdx.layout.core.Pose;
import com.kw.gdx.layout.edit.Arrange;


import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.InputAdapter;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.utils.ScissorStack;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.viewport.ScreenViewport;

import java.awt.Canvas;
import java.awt.Cursor;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

/**
 * LwjglCanvas pumps the GL context on Swing's event thread. Queue all GL work until render().
 */
public final class Board extends ApplicationAdapter {
    public final java.util.Set<Node> multi = new java.util.LinkedHashSet<>();
    public final Arrange.Snap snap = new Arrange.Snap();
    private final ArrayDeque<Runnable> jobs = new ArrayDeque<>();
    private final Consumer<Node> selection;
    private final Consumer<String> failure;
    private final Consumer<String> zoomText;
    private final java.util.Map<Node, Pose> companions = new java.util.LinkedHashMap<>();
    public PreviewScene scene;
    public Node selected;
    private GroupScope scope;
    private Page fullView;
    public Consumer<Node> toggle;
    public java.util.function.BiConsumer<List<Node>, Boolean> marquee;
    public Consumer<List<Node>> overlap;
    public java.util.function.BiConsumer<Float, Float> duplicate;
    public boolean snapping = true;
    public boolean linkedScale = true;
    public DeviceFrame device;
    public History history = new History();
    public Runnable live = () -> {
    }, committed = () -> {
    };
    public java.util.function.IntConsumer shortcut = key -> {
    };
    public boolean blocked;
    public java.util.function.BooleanSupplier validate = () -> true;
    /** 被锁定的节点不能被画布点选，但它的子节点与下层节点仍可正常选中。 */
    public java.util.function.Predicate<Node> locked = node -> false;
    private ShapeRenderer shapes;
    private Stage stage;
    private Canvas canvas;
    private float scale = 1, cx, cy;
    private float focusX, focusY, fromX, fromY;
    private long focusStart, pageStart, selectionStart;
    private long zoomStart;
    private float zoomFrom, zoomTarget, pivotX, pivotY, offsetX, offsetY;
    private int panButton = -1;
    private boolean panned, boxing, additive, copying;
    private Node boxClick, hover;
    private final List<Node> boxPreview = new ArrayList<>();
    private boolean boxDirty;
    private boolean geometryDirty;
    private Arrange.Snap.Targets snapTargets;
    private Node highlighted;
    private boolean fitted = true;
    private Gesture gesture;

    public boolean dragging() { return gesture != null || boxing; }
    public boolean interacting() {
        return dragging() || panButton >= 0 || dragGuideAxis >= 0 || zoomStart != 0 || focusStart != 0 || !jobs.isEmpty();
    }
    private Pose preview;
    private int pressX, pressY;
    private float guideStart, dragCenterX, dragCenterY;
    private boolean dragFitted, autoPanned;
    private int moveAxis; // 0 自由移动，1 锁定水平，2 锁定垂直
    /** 分组保持选中时按下的子节点：拖动则移动分组，未拖动直接松开才改为选中该子节点。 */
    private Node clickSelect;

    // 标尺与参考线：坐标均为布局的世界坐标，v=垂直线(x 固定)，h=水平线(y 固定)
    private final List<Float> vGuides = new ArrayList<>();
    private final List<Float> hGuides = new ArrayList<>();
    private final List<Runnable> viewListeners = new ArrayList<>();
    private boolean guidesVisible = true;
    private int dragGuideAxis = -1, dragGuideIndex = -1; // 0=v, 1=h
    private List<Float> dragGuideTargets = Collections.emptyList(); // 拖动参考线时的吸附候选
    private int mouseX = -1, mouseY = -1; // GL 像素坐标，供标尺指针标记使用
    /** 独立的动画预览（离屏 FBO 渲染，不打断当前布局编辑；弹窗关闭后释放）。 */
    private OffscreenPreview activePreview;

    private final InputAdapter input = new InputAdapter() {
        public int lastX, lastY;

        @Override
        // libGDX 输入：按下时先判断是否点中参考线 / 选中框，再进入移动或框选。
        public boolean touchDown(int x, int y, int pointer, int button) {
            focusStart = pageStart = zoomStart = 0;
            lastX = x;
            lastY = y;
            mouseX = x;
            mouseY = y;
            fireView();
            if (blocked || scene == null || panButton >= 0) return false;
            hover = null;
            if (!dragging() && dragGuideAxis < 0 && (button == Input.Buttons.MIDDLE ||
                    button == Input.Buttons.RIGHT || (button == Input.Buttons.LEFT && Gdx.input.isKeyPressed(Input.Keys.SPACE)))) {
                panButton = button;
                panned = button != Input.Buttons.RIGHT;
                pressX = x;
                pressY = y;
                cursor(Cursor.MOVE_CURSOR);
                return true;
            }
            if (button == Input.Buttons.LEFT) {
                pressX = x;
                pressY = y;
                // 参考线拖动优先于节点选择：Alt + 左键靠近参考线
                if (guidesVisible && alt() && !ctrl()) {
                    int[] hit = guideAt(x, y);
                    if (hit != null) {
                        dragGuideAxis = hit[0];
                        dragGuideIndex = hit[1];
                        guideStart = guides(dragGuideAxis).get(dragGuideIndex);
                        cursor(dragGuideAxis == 0 ? Cursor.E_RESIZE_CURSOR : Cursor.N_RESIZE_CURSOR);
                        dragGuideTargets = guideCandidates(dragGuideAxis);
                        return true;
                    }
                }
                begin(world(x, y));
            }
            return true;
        }

        @Override
        public boolean keyDown(int key) {
            if (modifierChanged(key)) return true;
            if (key == Input.Keys.ESCAPE) {
                boolean leave = scope != null && !blocked && !dragging() && panButton < 0 && dragGuideAxis < 0;
                panButton = -1;
                focusStart = zoomStart = 0;
                cursor(Cursor.DEFAULT_CURSOR);
                finish(false);
                if (leave) shortcut.accept(key);
            } else if (key == Input.Keys.SPACE && gesture == null && panButton < 0) {
                cursor(Cursor.HAND_CURSOR);
            } else if ((key == Input.Keys.F6 || key == Input.Keys.FORWARD_DEL || ctrl()) && !blocked && scene != null) {
                shortcut.accept(key);
            } else if (key == Input.Keys.LEFT || key == Input.Keys.RIGHT || key == Input.Keys.UP || key == Input.Keys.DOWN) {
                int step = shift() ? 10 : 1;
                nudge(key == Input.Keys.LEFT ? -step : key == Input.Keys.RIGHT ? step : 0,
                        key == Input.Keys.DOWN ? -step : key == Input.Keys.UP ? step : 0);
            }
            return true;
        }

        @Override
        public boolean keyUp(int key) {
            if (modifierChanged(key)) return true;
            if (key == Input.Keys.SPACE && panButton < 0) cursor(Cursor.DEFAULT_CURSOR);
            return false;
        }

        @Override
        // 抬起时结束拖动；根据是否移动决定提交 History 还是仅切换选中。
        public boolean touchUp(int x, int y, int pointer, int button) {
            mouseX = x;
            mouseY = y;
            if (button == panButton) {
                if (panned || moved(x, y)) pan(x, y, lastX, lastY);
                else if (overlap != null && !blocked && scene != null && validate.getAsBoolean())
                    overlap.accept(hits(world(x, y)));
                panButton = -1;
                cursor(Gdx.input.isKeyPressed(Input.Keys.SPACE) ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR);
                return true;
            }
            if (dragGuideAxis >= 0 && button == Input.Buttons.LEFT) {
                // 拖出画布范围即删除
                if (x < 0 || y < 0 || x > Gdx.graphics.getWidth() || y > Gdx.graphics.getHeight()) {
                    removeGuide(dragGuideAxis, dragGuideIndex);
                }
                endGuide(true);
                return true;
            }
            if (boxing && button == Input.Buttons.LEFT) {
                boxing = false;
                boxPreview.clear();
                if (moved(x, y)) {
                    List<Node> nodes = enclosed(box(x, y));
                    if (marquee != null) marquee.accept(nodes, additive);
                } else if (boxClick != null) toggle.accept(boxClick);
                else if (!additive) selection.accept(editRoot());
                boxClick = null;
                cursor(Cursor.DEFAULT_CURSOR);
                return true;
            }
            if (gesture != null && button == Input.Buttons.LEFT) {
                Node drill = clickSelect;
                clickSelect = null;
                drag(x, y);
                boolean moved = preview != null;
                finish(true);
                if (drill != null && !moved) selection.accept(drill);
            }
            return true;
        }

        @Override
        // 拖动中更新选中节点位置 / 框选范围 / 平移视图。
        public boolean touchDragged(int x, int y, int pointer) {
            mouseX = x;
            mouseY = y;
            if (boxing) {
                boxDirty = true;
                fireView();
                return true;
            }
            if (dragGuideAxis >= 0) {
                Vector2 p = world(x, y);
                float value = dragGuideAxis == 0 ? p.x : p.y;
                if (snapping && !ctrl())
                    value = Arrange.Snap.snapValue(value, dragGuideTargets, 7f / scale);
                setGuide(dragGuideAxis, dragGuideIndex, value);
                fireView();
                return true;
            }
            if (gesture != null) {
                drag(x, y);
                fireView();
                return true;
            }
            if (panButton < 0 || scene == null) return false;
            if (!panned && !moved(x, y)) return true;
            panned = true;
            pan(x, y, lastX, lastY);
            lastX = x;
            lastY = y;
            return true;
        }

        @Override
        // 鼠标移动时更新悬停高亮与状态栏坐标。
        public boolean mouseMoved(int x, int y) {
            if (panButton >= 0) {
                panButton = -1;
                cursor(Cursor.DEFAULT_CURSOR);
            }
            mouseX = x;
            mouseY = y;
            hover = null;
            if (!blocked && scene != null && !dragging() && dragGuideAxis < 0) {
                Vector2 point = world(x, y);
                hover = pick(scene.root, point);
                updateCursor(point);
            }
            fireView();
            return false;
        }

        @Override
        // 滚轮缩放画布，以鼠标位置为中心。
        public boolean scrolled(float amountX, float amountY) {
            if (blocked || scene == null || dragging() || panButton >= 0 || dragGuideAxis >= 0 || amountY == 0) return false;
            hover = null;
            wheel(amountY, Gdx.input.getX() - glWidth() * .5f, glHeight() * .5f - Gdx.input.getY(), System.nanoTime());
            return true;
        }
    };

    private void endGuide(boolean accept) {
        if (!accept) setGuide(dragGuideAxis, dragGuideIndex, guideStart);
        dragGuideAxis = dragGuideIndex = -1;
        dragGuideTargets = Collections.emptyList();
        cursor(Cursor.DEFAULT_CURSOR);
        fireView();
    }

    private boolean modifierChanged(int key) {
        if (key != Input.Keys.SHIFT_LEFT && key != Input.Keys.SHIFT_RIGHT
                && key != Input.Keys.CONTROL_LEFT && key != Input.Keys.CONTROL_RIGHT) return false;
        if (gesture == null || preview == null) return false;
        drag(mouseX, mouseY);
        return true;
    }

    private void updateCursor(Vector2 point) {
        if (Gdx.input.isKeyPressed(Input.Keys.SPACE)) { cursor(Cursor.HAND_CURSOR); return; }
        Actor a = scene.actors.get(selected);
        if (a != null && selected != editRoot() && !locked.test(selected) && device == null) {
            Vector2[] handles = Gesture.handles(a, 1 / scale);
            Gesture.spaceHandles(handles, 1 / scale);
            int handle = nearestHandle(handles, point.x, point.y, 1 / scale);
            if (handle == Gesture.ROTATE) { cursor(Cursor.HAND_CURSOR); return; }
            if (handle != Gesture.MOVE && !ctrl()) {
                Vector2 direction = handles[handle].sub(handles[(handle + 4) % 8]);
                switch (Math.round(direction.angleDeg() / 45) % 4) {
                    case 0: cursor(Cursor.E_RESIZE_CURSOR); break;
                    case 1: cursor(Cursor.NE_RESIZE_CURSOR); break;
                    case 2: cursor(Cursor.N_RESIZE_CURSOR); break;
                    default: cursor(Cursor.NW_RESIZE_CURSOR);
                }
                return;
            }
        }
        cursor(hover != null && hover != editRoot() && (hover == selected
                || multi.contains(hover) || keepsSelectedGroup(hover)) ? Cursor.MOVE_CURSOR : Cursor.DEFAULT_CURSOR);
    }

    private void cursor(int type) {
        if (canvas != null && canvas.getCursor().getType() != type)
            canvas.setCursor(Cursor.getPredefinedCursor(type));
    }

    private void pan(int x, int y, int previousX, int previousY) {
        if (x == previousX && y == previousY) return;
        fitted = false;
        cx -= (x - previousX) / scale;
        cy += (y - previousY) / scale;
        fireView();
    }

    /** 同级多选作为一次操作微调，不触发吸附，避免父子重复位移。 */
    void nudge(int dx, int dy) {
        if (blocked || scene == null || selected == null || selected == editRoot() ||
                dragging() || panButton >= 0 || dragGuideAxis >= 0 || !validate.getAsBoolean()) return;
        java.util.Set<Node> nodes = multi.size() > 1 ? multi : Collections.singleton(selected);
        for (Node node : nodes)
            if (node == editRoot() || node.parent != selected.parent || locked.test(node) || !scene.actors.containsKey(node)) return;
        history.together(selected, false, () -> {
            for (Node node : nodes) {
                Actor actor = scene.actors.get(node);
                Pose start = new Pose(node, actor);
                Pose end = new Pose(start);
                end.x += dx;
                end.y += dy;
                commitDrag(node, actor, start, end);
            }
        });
        committed.run();
    }

    public Board(Consumer<Node> selection, Consumer<String> failure, Consumer<String> zoomText) {
        this.selection = selection;
        this.failure = failure;
        this.zoomText = zoomText;
    }

    // 把 Swing 侧的编辑操作排到 GL 渲染线程执行，避免跨线程改动场景。
    public void enqueue(Runnable action) {
        jobs.add(action);
    }

    /** 挂接动画预览：之后每帧在 GL 上下文中离屏渲染预览内容。 */
    public void attachPreview(OffscreenPreview target) {
        if (activePreview != null && activePreview != target) enqueue(activePreview::dispose);
        activePreview = target;
    }

    /** 卸载并释放预览的 GL 资源（在下一个 GL 帧执行释放，保证资源在正确的上下文中销毁）。 */
    public void detachPreview(OffscreenPreview target) {
        if (target == null || activePreview != target) return;
        activePreview = null;
        enqueue(target::dispose);
    }

    // 结束当前交互；accept=true 时把拖动结果写入 History。
    public void finish(boolean accept) {
        if (dragGuideAxis >= 0) endGuide(accept);
        if (!accept && autoPanned) {
            cx = dragCenterX;
            cy = dragCenterY;
            fitted = dragFitted;
            fireView();
        }
        autoPanned = false;
        moveAxis = 0;
        clickSelect = null;
        boxClick = null;
        if (boxing || gesture != null) cursor(Cursor.DEFAULT_CURSOR);
        boxing = false;
        boxPreview.clear();
        boolean copy = copying;
        copying = false;
        if (gesture == null) return;
        Gesture g = gesture;
        gesture = null;
        geometryDirty = false;
        snapTargets = null;
        snap.clear();
        if (preview == null) {
            companions.clear();
            return;
        }
        if (copy) {
            float dx = preview.x - g.start.x, dy = preview.y - g.start.y;
            preview = null;
            companions.clear();
            if (accept && duplicate != null && (dx != 0 || dy != 0)) duplicate.accept(dx, dy);
            else live.run();
            return;
        }
        if (accept) {
            history.together(g.node, false, () -> {
                commitDrag(g.node, g.actor, g.start, preview);
                companions.forEach((n, p) -> {
                    Actor actor = scene.actors.get(n);
                    commitDrag(n, actor, p, new Pose(n, actor));
                });
            });
        } else {
            g.start.apply(g.node, g.actor);
            companions.forEach((n, p) -> p.apply(n, scene.actors.get(n)));
        }
        companions.clear();
        preview = null;
        committed.run();
    }

    // 拖动结束后统一记录撤销并触发属性面板刷新。
    private void commitDrag(Node node, Actor actor, Pose start, Pose end) {
        if (end.x != start.x) end.x = Pose.hundredths(end.x).floatValue();
        if (end.y != start.y) end.y = Pose.hundredths(end.y).floatValue();
        history.edit(node, actor, start, end);
    }

    private boolean shift() {
        return Gdx.input.isKeyPressed(Input.Keys.SHIFT_LEFT) || Gdx.input.isKeyPressed(Input.Keys.SHIFT_RIGHT);
    }

    private boolean alt() {
        return Gdx.input.isKeyPressed(Input.Keys.ALT_LEFT) || Gdx.input.isKeyPressed(Input.Keys.ALT_RIGHT);
    }

    private boolean moved(int x, int y) {
        return Math.abs(x - pressX) >= 4 || Math.abs(y - pressY) >= 4;
    }

    private boolean ctrl() {
        return Gdx.input != null && (Gdx.input.isKeyPressed(Input.Keys.CONTROL_LEFT) ||
                Gdx.input.isKeyPressed(Input.Keys.CONTROL_RIGHT));
    }

    private static int nearestHandle(Vector2[] handles, float x, float y, float px) {
        int handle = Gesture.MOVE;
        float best = 64 * px * px;
        for (int i = 0; i <= Gesture.ROTATE; i++) {
            float distance = handles[i].dst2(x, y);
            if (distance < best) {
                best = distance;
                handle = i;
            }
        }
        return handle;
    }

    // 开始一次选择 / 拖动，记录起始姿态。
    private void begin(Vector2 point) {
        finish(true);
        clickSelect = null;
        if (!validate.getAsBoolean()) return;
        // 分辨率预览(device != null)只影响渲染（设备框/裁剪），不再禁用交互：
        // 预览下同样可以点选与拖动，关掉弹窗后编辑体验一致，避免"只能点不能拖"。
        Actor a = scene.actors.get(selected);
        int handle = Gesture.MOVE;
        boolean copy = alt() && ctrl();
        boolean pinned = false;
        if (a != null && selected != editRoot() && !locked.test(selected)) {
            Vector2[] handles = Gesture.handles(a, 1 / scale);
            Gesture.spaceHandles(handles, 1 / scale);
            Vector2 local = a.stageToLocalCoordinates(point.cpy());
            pinned = ctrl() && local.x >= 0 && local.y >= 0 && local.x <= a.getWidth() && local.y <= a.getHeight();
            if (!copy && !pinned && device == null)
                handle = alt() ? Gesture.ANCHOR : nearestHandle(handles, point.x, point.y, 1 / scale);
        }
        if (handle == Gesture.MOVE && !pinned) {
            Node hit = pick(scene.root, point);
            if (!copy && (shift() || hit == null || hit.parent == null)) {
                boxing = true;
                additive = shift();
                boxClick = hit != null && hit.parent != null ? hit : null;
                cursor(Cursor.CROSSHAIR_CURSOR);
                return;
            }
            if (keepsSelectedGroup(hit)) {
                // 分组已选中时，按在子节点上直接准备拖动整个分组；只有没拖动就松开（纯点击）才选中子节点
                clickSelect = hit;
            } else {
                if (!(multi.size() > 1 && multi.contains(hit) && multi.contains(selected)
                        && multi.stream().allMatch(n -> n.parent == hit.parent)))
                    selection.accept(hit == null ? editRoot() : hit);
                a = scene.actors.get(selected);
            }
        }
        if (a != null && selected != editRoot() && !locked.test(selected)) {
            if (copy && multi.size() > 1 && multi.stream().anyMatch(n -> n.parent != selected.parent)) {
                companions.clear();
                return;
            }
            copying = copy;
            if (handle == Gesture.MOVE && multi.size() > 1 && multi.contains(selected)
                    && multi.stream().allMatch(n -> n.parent == selected.parent)) {
                if (multi.stream().anyMatch(n -> locked.test(n) || !scene.actors.containsKey(n))) {
                    copying = false;
                    return;
                }
                for (Node n : multi)
                    if (n != selected) companions.put(n, new Pose(n, scene.actors.get(n)));
            }
            if (handle == Gesture.MOVE) cursor(copy ? Cursor.HAND_CURSOR : Cursor.MOVE_CURSOR);
            dragCenterX = cx;
            dragCenterY = cy;
            dragFitted = fitted;
            gesture = new Gesture(selected, a, point, handle, shift(), linkedScale);
        }
    }

    /** 当前选中的是可拖动的分组，且按点命中它的后代节点。 */
    private boolean keepsSelectedGroup(Node hit) {
        if (hit == null || selected == null || hit == selected || selected == editRoot()) return false;
        if (!"Group".equals(selected.kind()) || !(scene.actors.get(selected) instanceof Group)) return false;
        for (Node n = hit; n != null; n = n.parent)
            if (n == selected) return true;
        return false;
    }

    // 根据当前鼠标位置更新拖动结果。
    private void drag(int x, int y) {
        if (preview == null && !moved(x, y)) return;
        clickSelect = null;
        preview = gesture.update(world(x, y), shift());
        snap.clear();
        if (gesture.handle == Gesture.MOVE) {
            Pose start = gesture.start;
            if (!shift()) moveAxis = 0;
            else if (moveAxis == 0 && (preview.x != start.x || preview.y != start.y))
                moveAxis = Math.abs(preview.x - start.x) >= Math.abs(preview.y - start.y) ? 1 : 2;
            if (moveAxis == 1) preview.y = start.y;
            if (moveAxis == 2) preview.x = start.x;
            if (snapping && !ctrl() && !copying && (preview.x != start.x || preview.y != start.y)) {
                if (snapTargets == null) snapTargets = new Arrange.Snap.Targets(scene, gesture.node, start, companions);
                snap.move(snapTargets, preview, 7 / scale,
                        guidesVisible ? vGuides : Collections.<Float>emptyList(),
                        guidesVisible ? hGuides : Collections.<Float>emptyList(),
                        preview.x != start.x, preview.y != start.y);
            } else snapTargets = null;
        }
        geometryDirty = true;
        if (copying) return;
        // 纯移动时只更新位置，避免每次鼠标事件都重设字体、对齐和颜色。
        if (gesture.handle == Gesture.MOVE) gesture.actor.setPosition(preview.x, preview.y);
        else preview.apply(gesture.node, gesture.actor);
        companions.forEach((n, p) -> scene.actors.get(n).setPosition(p.x + (preview.x - gesture.start.x), p.y + (preview.y - gesture.start.y)));
    }

    public String moveFeedback() {
        if (preview == null || gesture == null) return "";
        if (gesture.handle == Gesture.ROTATE) return "旋转  " + Pose.hundredths(preview.rotation) + "°";
        if (gesture.handle != Gesture.MOVE) return "";
        String mode = copying ? "副本" : moveAxis == 1 ? "水平" : moveAxis == 2 ? "垂直" : "移动";
        return mode + "  ΔX " + Pose.hundredths(preview.x - gesture.start.x)
                + "  ΔY " + Pose.hundredths(preview.y - gesture.start.y);
    }

    // 仅向拖出的一侧滚动，速度随进入边缘的深度平滑增加。
    static float edgeSpeed(int position, int press, int length) {
        if (length < 90) return 0;
        float edge = Math.min(36f, length * .1f);
        int direction = Integer.compare(position, press);
        float distance = direction < 0 ? position : length - position;
        if (distance >= edge || Math.abs(position - press) < 8) return 0;
        float t = 1 - Math.max(0, distance) / edge;
        return direction * 540 * t * t;
    }

    void advanceDrag(float seconds) {
        if (blocked || preview == null || gesture == null || gesture.handle != Gesture.MOVE
                || !Gdx.input.isButtonPressed(Input.Buttons.LEFT)) return;
        float dx = edgeSpeed(mouseX, pressX, glWidth());
        float dy = edgeSpeed(mouseY, pressY, glHeight());
        if (moveAxis != 0) {
            // 父组可能旋转。沿锁定轴的屏幕方向平移，避免拖动中另一轴无故滚动。
            Group parent = gesture.actor.getParent();
            Vector2 axis = moveAxis == 1 ? new Vector2(1, 0) : new Vector2(0, 1);
            if (parent != null) parent.localToStageCoordinates(axis).sub(parent.localToStageCoordinates(new Vector2()));
            axis.nor();
            float speed = axis.x * dx - axis.y * dy;
            dx = speed * axis.x;
            dy = -speed * axis.y;
        }
        if (dx == 0 && dy == 0) return;
        float step = Math.min(seconds, .04f) / scale;
        cx += dx * step;
        cy -= dy * step;
        autoPanned = true;
        fitted = false;
        drag(mouseX, mouseY);
        fireView();
    }

    // 把 AWT Canvas 绑定到 libGDX 输入与渲染循环。
    public void attach(Canvas target) {
        canvas = target;
        target.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override public void mouseExited(java.awt.event.MouseEvent e) { hover = null; }
        });
    }

    // ---- 标尺 / 参考线 API（标尺在 Swing EDT 上调用，读写均在 EDT，无需同步） ----

    public void addViewListener(Runnable listener) {
        viewListeners.add(listener);
    }

    private void fireView() {
        for (Runnable listener : viewListeners) listener.run();
    }

    public float scaleValue() {
        return scale;
    }

    /** 画布的 Swing 显示尺寸（逻辑像素），标尺按此长度绘制。 */
    public int displayWidth() {
        return canvas == null ? 0 : canvas.getWidth();
    }

    public int displayHeight() {
        return canvas == null ? 0 : canvas.getHeight();
    }

    /** GL 物理像素尺寸（native surface）。标尺据此把 GL 域 scale 换算成自身的 Swing 逻辑像素。 */
    public int glWidth() {
        return Gdx.graphics == null ? 0 : Gdx.graphics.getWidth();
    }

    public int glHeight() {
        return Gdx.graphics == null ? 0 : Gdx.graphics.getHeight();
    }

    public float centerX() {
        return cx;
    }

    public float centerY() {
        return cy;
    }

    public int pointerX() {
        return mouseX;
    }

    public int pointerY() {
        return mouseY;
    }

    public boolean guidesVisible() {
        return guidesVisible;
    }

    public void setGuidesVisible(boolean visible) {
        guidesVisible = visible;
        fireView();
    }

    public List<Float> guides(int axis) {
        return axis == 0 ? vGuides : hGuides;
    }

    public void addGuide(int axis, float value) {
        guides(axis).add(value);
        fireView();
    }

    public void clearGuides() {
        vGuides.clear();
        hGuides.clear();
        dragGuideAxis = dragGuideIndex = -1;
        dragGuideTargets = Collections.emptyList();
        fireView();
    }

    /**
     * 用给定坐标整体替换某一方向的参考线（axis：0 = 垂直 X，1 = 水平 Y），
     * 供「参考线位置」弹窗统一应用精确坐标；null / 非有限值会被忽略。
     */
    public void setGuides(int axis, List<Float> values) {
        List<Float> target = guides(axis);
        target.clear();
        if (values != null)
            for (Float value : values)
                if (value != null && Float.isFinite(value)) target.add(value);
        dragGuideAxis = dragGuideIndex = -1;
        dragGuideTargets = Collections.emptyList();
        fireView();
    }

    public void setGuideForRuler(int axis, int index, float value) {
        if (snapping && !ctrl() && scene != null)
            value = Arrange.Snap.snapValue(value, guideCandidates(axis), 7f / scale);
        setGuide(axis, index, value);
        fireView();
    }

    /**
     * 拖动参考线时的吸附候选值：画布左/中/右（或下/中/上）以及所有可见节点的舞台包围盒
     * 左/中/右（或下/中/上）。参考线本身始终是世界/舞台坐标，不依赖父容器旋转。
     */
    private List<Float> guideCandidates(int axis) {
        List<Float> values = new ArrayList<>();
        if (scene == null) return values;
        float w = scene.doc.width, h = scene.doc.height;
        values.add(0f);
        values.add(axis == 0 ? w / 2f : h / 2f);
        values.add(axis == 0 ? w : h);
        for (Actor a : scene.actors.values()) {
            if (scope != null && !scope.contains(scene.nodes.get(a))) continue;
            if (a == scene.root || !a.isVisible() || a.getParent() == null) continue;
            float min = Float.POSITIVE_INFINITY, max = Float.NEGATIVE_INFINITY;
            for (int i = 0; i < 4; i++) {
                Vector2 p = a.localToStageCoordinates(new Vector2((i & 1) == 0 ? 0 : a.getWidth(),
                        i < 2 ? 0 : a.getHeight()));
                float v = axis == 0 ? p.x : p.y;
                min = Math.min(min, v);
                max = Math.max(max, v);
            }
            if (min <= max) {
                values.add(min);
                values.add((min + max) / 2f);
                values.add(max);
            }
        }
        return values;
    }

    public void removeGuideForRuler(int axis, int index) {
        removeGuide(axis, index);
        fireView();
    }

    private void setGuide(int axis, int index, float value) {
        if (index >= 0 && index < guides(axis).size()) guides(axis).set(index, value);
    }

    private void removeGuide(int axis, int index) {
        if (index >= 0 && index < guides(axis).size()) guides(axis).remove(index);
    }

    /** 找出屏幕坐标处命中的参考线 [axis, index]，阈值 8 像素。 */
    private int[] guideAt(int sx, int sy) {
        float px = 8f / scale;
        Vector2 p = world(sx, sy);
        int axis = -1, index = -1;
        float best = px;
        for (int i = 0; i < vGuides.size(); i++) {
            float d = Math.abs(vGuides.get(i) - p.x);
            if (d < best) {
                best = d;
                axis = 0;
                index = i;
            }
        }
        for (int i = 0; i < hGuides.size(); i++) {
            float d = Math.abs(hGuides.get(i) - p.y);
            if (d < best) {
                best = d;
                axis = 1;
                index = i;
            }
        }
        return axis < 0 ? null : new int[]{axis, index};
    }

    /** 把 GL 像素坐标转换为世界坐标，供标尺使用。 */
    public Vector2 toWorld(int sx, int sy) {
        return world(sx, sy);
    }

    public Node pick(Actor actor, Vector2 point) {
        if (scope != null && actor == scene.root) actor = scope.actor;
        return pick(actor, point, new Vector2(), null);
    }

    /** 按反向绘制顺序列出命中对象，包含父组，跳过根画布。 */
    List<Node> hits(Vector2 point) {
        List<Node> result = new ArrayList<>();
        pick(scope == null ? scene.root : scope.actor, point, new Vector2(), result);
        return result;
    }

    private Node pick(Actor actor, Vector2 point, Vector2 local, List<Node> hits) {
        boolean boundary = scope != null && actor == scope.actor;
        if (!actor.isVisible() && !boundary) return null;
        if (actor instanceof Group) {
            Group group = (Group) actor;
            for (int i = group.getChildren().size - 1; i >= 0; i--) {
                Node result = pick(group.getChild(i), point, local, hits);
                if (result != null) return result;
            }
        }
        if (boundary) return null;
        Vector2 v = actor.stageToLocalCoordinates(local.set(point));
        if (!(v.x >= 0 && v.y >= 0 && v.x < actor.getWidth() && v.y < actor.getHeight())) return null;
        Node node = scene.nodes.get(actor);
        if (node == null || locked.test(node)) return null;
        if (hits == null) return node;
        if (node.parent != null) hits.add(node);
        return null;
    }

    private Rectangle box(int x, int y) {
        Vector2 a = world(pressX, pressY), b = world(x, y);
        return new Rectangle(Math.min(a.x, b.x), Math.min(a.y, b.y), Math.abs(a.x - b.x), Math.abs(a.y - b.y));
    }

    List<Node> enclosed(Rectangle rect) {
        List<Node> result = new ArrayList<>();
        collect(editRoot(), rect, new Vector2(), result);
        return result;
    }

    /** 四角都进入框才选中。整组被框住时不重复选中后代。 */
    private void collect(Node n, Rectangle rect, Vector2 v, List<Node> result) {
        Actor a = scene.actors.get(n);
        if (a == null || (!a.isVisible() && n != editRoot())) return;
        if (n != editRoot() && !locked.test(n) && a.getWidth() > 0 && a.getHeight() > 0) {
            boolean inside = true;
            for (int i = 0; i < 4; i++) {
                v.set(i % 2 * a.getWidth(), i / 2 * a.getHeight());
                if (!rect.contains(a.localToStageCoordinates(v))) {
                    inside = false;
                    break;
                }
            }
            if (inside) {
                result.add(n);
                return;
            }
        }
        for (Node child : n.children) collect(child, rect, v, result);
    }

    // 屏幕坐标转成画布世界坐标，考虑缩放和平移。
    private Vector2 world(int x, int y) {
        return new Vector2(cx + (x - Gdx.graphics.getWidth() * .5f) / scale, cy - (y - Gdx.graphics.getHeight() * .5f) / scale);
    }

    public boolean isolated() { return scope != null; }

    public Node editRoot() { return scope == null ? scene.doc.root : scope.root; }

    public boolean inScope(Node n) { return scope == null || scope.contains(n); }

    public void isolate(Node group) {
        Actor actor = scene.actors.get(group);
        if (!(actor instanceof Group) || group.parent == null || !"Group".equals(group.kind())) return;
        if (scope == null) fullView = snapshot();
        scope = new GroupScope(group, (Group)actor);
        selected = group;
        multi.clear();
        fit();
    }

    public void leaveGroup() {
        if (scope == null) return;
        scope = null;
        hover = null;
        Page view = fullView;
        fullView = null;
        if (view.fitted) fit();
        else {
            cx = view.x;
            cy = view.y;
            zoom(view.scale);
        }
    }

    public void focusSelection() {
        hover = null;
        zoomStart = 0;
        if (scene == null || selected == null || selected == editRoot() || device != null) {
            fit();
            return;
        }
        Actor a = scene.actors.get(selected);
        if (a == null) return;
        Vector2 center = a.localToStageCoordinates(new Vector2(a.getWidth() / 2, a.getHeight() / 2));
        fromX = cx;
        fromY = cy;
        focusX = center.x;
        focusY = center.y;
        focusStart = System.nanoTime();
        fitted = false;
    }

    // 缩放画布使整张布局适应当前窗口。
    public void fit() {
        hover = null;
        if (scene == null) return;
        if (scope != null) {
            Rectangle box = scope.bounds();
            cx = box.x + box.width / 2;
            cy = box.y + box.height / 2;
            zoom(Math.min((Gdx.graphics.getWidth() - 80) / Math.max(32f, box.width),
                    (Gdx.graphics.getHeight() - 80) / Math.max(32f, box.height)));
            fitted = true;
            return;
        }
        cx = scene.doc.width / 2;
        cy = scene.doc.height / 2;
        Rectangle rect = device == null ? new Rectangle(0, 0, scene.doc.width, scene.doc.height)
                : device.bounds(scene.doc.width, scene.doc.height);
        zoom(Math.min((Gdx.graphics.getWidth() - 48) / rect.width, (Gdx.graphics.getHeight() - 48) / rect.height));
        fitted = true;
    }

    // 连续滚动时在目标倍率上累积，取当前指针下的世界坐标作为新动画的固定点。
    void wheel(float amount, float x, float y, long now) {
        fitted = false;
        focusStart = 0;
        zoomTarget = clampZoom((float) ((zoomStart == 0 ? scale : zoomTarget) * Math.pow(1.13, -amount)));
        zoomFrom = scale;
        offsetX = x;
        offsetY = y;
        pivotX = cx + x / scale;
        pivotY = cy + y / scale;
        zoomStart = now;
    }

    void advanceZoom(long now) {
        if (zoomStart == 0) return;
        float t = ease(now - zoomStart, 110);
        scale = t >= 1 ? zoomTarget : lerp(zoomFrom, zoomTarget, t);
        cx = pivotX - offsetX / scale;
        cy = pivotY - offsetY / scale;
        if (t >= 1) zoomStart = 0;
        zoomText.accept(Math.round(scale * 100) + "%");
        fireView();
    }

    private static float clampZoom(float value) {
        return Math.max(.01f, Math.min(8, value));
    }

    // 按倍率设置画布缩放，保持中心点不变。
    public void zoom(float value) {
        focusStart = zoomStart = 0;
        fitted = false;
        scale = clampZoom(value);
        zoomText.accept(Math.round(scale * 100) + "%");
        fireView();
    }

    /** 撤销栈中的操作引用具体 Actor。标签切换保留原场景，仍只使用一个 Stage。 */
    public static final class Page {
        public final PreviewScene scene;
        public final History history;
        public final Node selected;
        public final List<Node> multi;
        public final float scale, x, y;
        public final boolean fitted;
        public final List<Float> vertical, horizontal;
        private final DeviceFrame device;
        // 不保存 Group Actor，冷标签重建场景后通过文档节点取回新的实例。
        private final Node group;
        private final Page fullView;

        public Page layoutView() { return fullView == null ? this : fullView; }
        public boolean isolated() { return group != null; }

        private Page(Board board) {
            scene = board.scene;
            history = board.history;
            selected = board.selected;
            multi = new ArrayList<>(board.multi);
            scale = board.scale;
            x = board.cx;
            y = board.cy;
            fitted = board.fitted;
            device = board.device;
            group = board.scope == null ? null : board.scope.root;
            fullView = board.fullView;
            vertical = new ArrayList<>(board.vGuides);
            horizontal = new ArrayList<>(board.hGuides);
        }

        public Page(PreviewScene scene, History history, Node selected, List<Node> multi, boolean fitted,
                    float scale, float x, float y, List<Float> vertical, List<Float> horizontal) {
            this.scene = scene;
            this.history = history;
            this.selected = selected;
            this.multi = multi;
            this.fitted = fitted;
            this.scale = scale;
            this.x = x;
            this.y = y;
            this.vertical = vertical;
            this.horizontal = horizontal;
            this.device = null;
            this.group = null;
            this.fullView = null;
        }
    }

    // 关闭窗口时即使释放任务尚未进入下一帧，也能一并销毁离屏标签的 GL 资源。
    private static final int PREVIEW_CACHE_SIZE = 3;
    private final java.util.Map<PreviewScene, History> parked = new java.util.LinkedHashMap<>();

    public Page snapshot() {
        return new Page(this);
    }

    /** 恢复工作区时，后台页只登记文档，第一次激活才加载纹理。 */
    public void restorePage(Page page) {
        if (scene != page.scene) {
            parked.put(page.scene, page.history);
            return;
        }
        selected = page.selected;
        multi.clear();
        multi.addAll(page.multi);
        applyView(page);
    }

    public void open(LayoutDocument doc, Path base, Runnable ready) {
        openPage(doc, base, false, null, ready);
    }

    public void openPage(LayoutDocument doc, Path base, boolean keepPrevious, Page view, Runnable ready) {
        jobs.add(() -> {
            PreviewScene next = new PreviewScene(doc, base);
            try {
                next.create();
            } catch (RuntimeException e) {
                next.dispose();
                throw e;
            }
            // 解析成功后才替换旧场景，加载失败时仍能继续编辑。
            mount(next, new History(), keepPrevious, view);
            ready.run();
        });
    }

    public void resumePage(Page page, Runnable ready) {
        jobs.add(() -> {
            if (parked.get(page.scene) != page.history) throw new IllegalStateException("布局标签已关闭");
            if (page.scene.root == null) {
                try {
                    page.scene.create();
                } catch (RuntimeException ex) {
                    page.scene.releasePreview();
                    throw ex;
                }
            }
            parked.remove(page.scene);
            mount(page.scene, page.history, true, page);
            selected = page.selected;
            multi.addAll(page.multi);
            ready.run();
        });
    }

    private void mount(PreviewScene next, History edits, boolean keepPrevious, Page view) {
        finish(false);
        scope = null;
        fullView = null;
        hover = highlighted = null;
        panButton = dragGuideAxis = dragGuideIndex = -1;
        dragGuideTargets = Collections.emptyList();
        cursor(Cursor.DEFAULT_CURSOR);
        stage.clear();
        if (scene != null) {
            if (keepPrevious) parked.put(scene, history);
            else scene.dispose();
        }
        trimPreviews();
        scene = next;
        history = edits;
        stage.addActor(scene.root);
        selected = next.doc.root;
        multi.clear();
        applyView(view);
        pageStart = System.nanoTime();
    }

    private void applyView(Page view) {
        vGuides.clear();
        hGuides.clear();
        device = view == null ? null : view.device;
        if (view != null) {
            vGuides.addAll(view.vertical);
            hGuides.addAll(view.horizontal);
        }
        if (view != null && view.isolated()) {
            Actor actor = scene == view.scene ? scene.actors.get(view.group) : null;
            if (actor instanceof Group) {
                scope = new GroupScope(view.group, (Group)actor);
                fullView = view.fullView;
            } else {
                // 从磁盘重载时文档身份已经改变，回到完整布局的相机位置。
                view = view.layoutView();
            }
        }
        if (view == null || view.fitted) fit();
        else {
            cx = view.x;
            cy = view.y;
            zoom(view.scale);
        }
    }

    // 仅回收可从文档无损重建的旧预览。撤销和重做闭包引用的 Actor 必须保持原身份。
    private void trimPreviews() {
        PreviewScene oldest = null;
        int count = 0;
        for (java.util.Map.Entry<PreviewScene, History> entry : parked.entrySet()) {
            History h = entry.getValue();
            if (entry.getKey().root == null || h.dirty() || h.canUndo() || h.canRedo()) continue;
            if (oldest == null) oldest = entry.getKey();
            if (++count > PREVIEW_CACHE_SIZE) {
                oldest.releasePreview();
                break;
            }
        }
    }

    public void releasePage(Page page) {
        jobs.add(() -> {
            if (scene == page.scene) {
                stage.clear();
                scene.dispose();
                scene = null;
                history = new History();
                multi.clear();
                selected = highlighted = hover = null;
            } else if (parked.remove(page.scene) != null) page.scene.dispose();
        });
    }

    /** 把 Swing 画布落点换算成 GL 世界坐标并命中场景节点。 */
    private Node pickAt(java.awt.Point drop) {
        if (scene == null || drop == null || canvas == null || canvas.getParent() == null) return null;
        Vector2 point = world(drop.x * Gdx.graphics.getWidth() / Math.max(1, canvas.getParent().getWidth()),
                drop.y * Gdx.graphics.getHeight() / Math.max(1, canvas.getParent().getHeight()));
        return pick(scene.root, point);
    }

    /** 屏幕落点下的文字节点；供资源库把 .fnt 拖到已有 Label 上换字体。 */
    public Node labelAt(java.awt.Point drop) {
        Node hit = pickAt(drop);
        return hit != null && scene.actors.get(hit) instanceof com.badlogic.gdx.scenes.scene2d.ui.Label ? hit : null;
    }

    /** 屏幕落点下的图片节点；供资源库把纹理拖到已有图片上换纹理。 */
    public Node imageAt(java.awt.Point drop) {
        Node hit = pickAt(drop);
        return hit != null && Artwork.replaceable(scene, hit) ? hit : null;
    }

    public void insert(AssetIndex.Art art, java.awt.Point drop, Consumer<Node> ready) {
        if (scene == null || device != null) return;
        PreviewScene current = scene;
        Node parent = selected;
        Vector2 point = drop == null ? null : world(drop.x * Gdx.graphics.getWidth() / Math.max(1, canvas.getParent().getWidth()),
                drop.y * Gdx.graphics.getHeight() / Math.max(1, canvas.getParent().getHeight()));
        jobs.add(() -> {
            if (current == scene && !blocked) {
                if (!scene.actors.containsKey(parent)) return;
                Node n = scene.insert(parent, art, point == null ? null : point.x, point == null ? null : point.y);
                history.insert(scene, n);
                ready.accept(n);
            }
        });
    }

    @Override
    public void create() {
        Gdx.input.setInputProcessor(input);
        shapes = new ShapeRenderer();
        stage = new Stage(new ScreenViewport());
    }

    @Override
    public void resize(int width, int height) {
        zoomStart = 0;
        stage.getViewport().update(width, height);
        if (fitted) fit();
        fireView();
    }

    // ---- 画布背景配色（深色编辑器主题：工作区冷调渐变 + 立体画板 + 自适应网格） ----
    private static final float[] BACKDROP_TOP = {.090f, .112f, .154f};
    private static final float[] BACKDROP_BOTTOM = {.038f, .047f, .067f};
    private static final float[] PAGE_TOP = {.156f, .199f, .278f};
    private static final float[] PAGE_BOTTOM = {.101f, .128f, .180f};

    @Override
    // 每帧绘制布局、选中框、参考线与操作反馈。
    public void render() {
        while (!jobs.isEmpty()) {
            try {
                jobs.remove().run();
            } catch (RuntimeException e) {
                e.printStackTrace();
                failure.accept(e.getMessage() == null ? e.toString() : e.getMessage());
            }
        }
        ScreenUtils.clear(0.031f, 0.039f, 0.055f, 1);
        if (activePreview != null) {
            // 预览在独立 FrameBuffer 中渲染并回读给 Swing 弹窗；这里结束后恢复主画布的视口与混合状态
            try {
                activePreview.render(Gdx.graphics.getDeltaTime());
            } catch (RuntimeException ex) {
                ex.printStackTrace();
            }
            Gdx.gl.glViewport(0, 0, Math.max(1, Gdx.graphics.getWidth()), Math.max(1, Gdx.graphics.getHeight()));
            Gdx.gl.glDisable(GL20.GL_SCISSOR_TEST);
            Gdx.gl.glEnable(GL20.GL_BLEND);
            Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        }
        if (scene == null || Gdx.graphics.getWidth() <= 0 || Gdx.graphics.getHeight() <= 0) return;
        long now = System.nanoTime();
        advanceZoom(now);
        advanceDrag(Gdx.graphics.getDeltaTime());
        if (geometryDirty) {
            geometryDirty = false;
            live.run();
        }
        if (focusStart != 0) {
            float t = ease(now - focusStart, 180);
            cx = lerp(fromX, focusX, t);
            cy = lerp(fromY, focusY, t);
            if (t >= 1) focusStart = 0;
            fireView();
        }
        if (highlighted != selected) {
            highlighted = selected;
            selectionStart = now;
        }
        OrthographicCamera camera = (OrthographicCamera) stage.getCamera();
        camera.zoom = 1 / scale;
        camera.position.set(cx, cy, 0);
        camera.update();
        float w = scene.doc.width, h = scene.doc.height, px = 1 / scale;
        float dx = Gdx.graphics.getWidth() * px / 2, dy = Gdx.graphics.getHeight() * px / 2;
        shapes.setProjectionMatrix(camera.combined);
        Rectangle frame = device == null ? null : device.bounds(w, h);
        // 画板区域：编辑模式与 Fit 预览是整张文档；其余预览只显示设备框内的区域
        Rectangle page = frame == null || device.mode == DeviceFrame.Mode.Fit
                ? new Rectangle(0, 0, w, h) : frame;
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
        try {
            shapes.begin(ShapeRenderer.ShapeType.Filled);
            drawBackdrop(cx - dx, cy - dy, dx * 2, dy * 2);
            drawPageBackground(page, px, frame == null);
            shapes.end();
            if (frame == null) drawPageOutline(page, px);
            // Do not advance actions. The editor shows the design state, before game logic.
            if (frame != null) {
                Rectangle screen = new Rectangle(
                        (page.x - cx) * scale + Gdx.graphics.getWidth() / 2f, (page.y - cy) * scale + Gdx.graphics.getHeight() / 2f,
                        page.width * scale, page.height * scale);
                if (ScissorStack.pushScissors(screen)) {
                    try {
                        stage.draw();
                    } finally {
                        ScissorStack.popScissors();
                    }
                }
                shapes.begin(ShapeRenderer.ShapeType.Line);
                shapes.setColor(.28f, .94f, .79f, 1);
                shapes.rect(frame.x, frame.y, frame.width, frame.height);
                shapes.end();
                // 预览模式同样绘制选中框，让点选节点有可见反馈（不绘制拖动/旋转手柄）
                drawSelection(px, false);
                drawGuides(px, dx, dy);
                return;
            }
            if (scope == null) stage.draw();
            else scope.draw(scene.root, stage::draw);
            drawSelection(px, true);
            drawGuides(px, dx, dy);
        } finally {
            Gdx.gl.glDisable(GL20.GL_BLEND);
        }
    }

    static float ease(long elapsedNanos, int millis) {
        float left = 1f - Math.min(1f, Math.max(0f, elapsedNanos / (millis * 1000000f)));
        return 1f - left * left * left;
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    /** 自下而上（bottom → top）的线性渐变：用若干色带近似，避免额外 shader。 */
    private void drawGradient(float x, float y, float width, float height, float[] bottom, float[] top, int bands) {
        float bh = height / bands;
        for (int i = 0; i < bands; i++) {
            float t = (i + .5f) / bands;
            float y0 = y + i * bh, y1 = i == bands - 1 ? y + height : y0 + bh;
            shapes.setColor(lerp(bottom[0], top[0], t), lerp(bottom[1], top[1], t), lerp(bottom[2], top[2], t), 1f);
            shapes.rect(x, y0, width, y1 - y0);
        }
    }

    /** 顶部柔光：底部透明、顶部 alpha，二次衰减，叠加在渐变上更有空气感。 */
    private void drawTopLight(float x, float y, float width, float height, float r, float g, float b, float alpha, int bands) {
        float bh = height / bands;
        for (int i = 0; i < bands; i++) {
            float t = (i + .5f) / bands; // i 从下往上递增：底部 alpha≈0，顶部最强
            float y0 = y + i * bh, y1 = i == bands - 1 ? y + height : y0 + bh;
            shapes.setColor(r, g, b, alpha * t * t);
            // 半透明色带不能互相重叠，否则重叠处 alpha 叠加会出现一条条亮线
            shapes.rect(x, y0, width, y1 - y0);
        }
    }

    /** 工作区背景：深色纵向渐变 + 顶部偏冷的柔光。 */
    private void drawBackdrop(float x, float y, float width, float height) {
        drawGradient(x, y, width, height, BACKDROP_BOTTOM, BACKDROP_TOP, 48);
        drawTopLight(x, y + height * .35f, width, height * .65f, .42f, .66f, .96f, .05f, 24);
    }

    /** 画板：外发光与投影 → 渐变底色与顶部柔光 →（编辑模式）自适应网格。 */
    private void drawPageBackground(Rectangle page, float px, boolean decorate) {
        // 冷色外发光：越靠近画板越亮，分层叠加形成柔和光晕
        shapes.setColor(.36f, .62f, .92f, .018f);
        for (int i = 7; i >= 1; i--) {
            float grow = i * 4.5f * px;
            shapes.rect(page.x - grow, page.y - grow, page.width + grow * 2, page.height + grow * 2);
        }
        // 底部投影：略向下偏移、逐层收窄，让画板浮起来
        shapes.setColor(.018f, .026f, .046f, .07f);
        for (int i = 8; i >= 1; i--) {
            float grow = i * 3.2f * px;
            shapes.rect(page.x - grow, page.y - grow - i * 1.4f * px, page.width + grow * 2, page.height + grow * 2);
        }
        drawGradient(page.x, page.y, page.width, page.height, PAGE_BOTTOM, PAGE_TOP, 42);
        drawTopLight(page.x, page.y + page.height * .52f, page.width, page.height * .48f, .56f, .76f, 1f, .045f, 20);
        if (decorate) drawGrid(page, px);
    }

    /**
     * 自适应网格：间距随缩放调整，保证屏幕上始终约 20px 起步；
     * 细线、每 4 格的粗线与粗线交点的小亮点分三层绘制，保持克制不抢内容。
     */
    private void drawGrid(Rectangle page, float px) {
        float step = 8f;
        while (step * scale < 26f) step *= 2f;
        float x0 = page.x, x1 = page.x + page.width, y0 = page.y, y1 = page.y + page.height;
        int ix0 = (int) Math.ceil(x0 / step - 1e-3f), ix1 = (int) Math.floor(x1 / step + 1e-3f);
        int iy0 = (int) Math.ceil(y0 / step - 1e-3f), iy1 = (int) Math.floor(y1 / step + 1e-3f);
        float lw = px; // 1 个物理像素
        for (int pass = 0; pass < 2; pass++) {
            boolean major = pass == 1;
            shapes.setColor(.62f, .74f, .92f, major ? .065f : .028f);
            for (int i = ix0; i <= ix1; i++) {
                if ((Math.floorMod(i, 4) == 0) != major) continue;
                float x = i * step;
                shapes.rect(x - lw * .5f, y0, lw, y1 - y0);
            }
            for (int j = iy0; j <= iy1; j++) {
                if ((Math.floorMod(j, 4) == 0) != major) continue;
                float y = j * step;
                shapes.rect(x0, y - lw * .5f, x1 - x0, lw);
            }
        }
        float dot = px * 1.8f;
        shapes.setColor(.58f, .80f, 1f, .24f);
        for (int i = ix0; i <= ix1; i++) {
            if (Math.floorMod(i, 4) != 0) continue;
            float x = i * step;
            if (x <= x0 || x >= x1) continue;
            for (int j = iy0; j <= iy1; j++) {
                if (Math.floorMod(j, 4) != 0) continue;
                float y = j * step;
                if (y <= y0 || y >= y1) continue;
                shapes.rect(x - dot * .5f, y - dot * .5f, dot, dot);
            }
        }
    }

    /** 画板描边与四角取景标注。 */
    private void drawPageOutline(Rectangle page, float px) {
        shapes.begin(ShapeRenderer.ShapeType.Line);
        shapes.setColor(.40f, .52f, .68f, .9f);
        shapes.rect(page.x, page.y, page.width, page.height);
        float inset = px * 2f;
        float len = Math.min(20f * px, Math.min(page.width, page.height) * .2f);
        if (len > px) {
            shapes.setColor(.45f, .72f, 1f, .6f);
            float l = page.x + inset, r = page.x + page.width - inset;
            float b = page.y + inset, t = page.y + page.height - inset;
            shapes.line(l, b + len, l, b);
            shapes.line(l, b, l + len, b);
            shapes.line(r - len, b, r, b);
            shapes.line(r, b, r, b + len);
            shapes.line(l, t - len, l, t);
            shapes.line(l, t, l + len, t);
            shapes.line(r - len, t, r, t);
            shapes.line(r, t, r, t - len);
        }
        shapes.end();
    }

    private void drawInteraction() {
        if (boxing && moved(mouseX, mouseY)) {
            Rectangle r = box(mouseX, mouseY);
            Gdx.gl.glEnable(GL20.GL_BLEND);
            Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
            shapes.begin(ShapeRenderer.ShapeType.Filled);
            shapes.setColor(.26f, .75f, 1, .16f);
            shapes.rect(r.x, r.y, r.width, r.height);
            shapes.end();
            shapes.begin(ShapeRenderer.ShapeType.Line);
            shapes.setColor(.36f, .82f, 1, 1);
            shapes.rect(r.x, r.y, r.width, r.height);
            if (boxDirty) {
                boxDirty = false;
                boxPreview.clear();
                collect(editRoot(), r, new Vector2(), boxPreview);
            }
            for (Node n : boxPreview) {
                Actor actor = scene.actors.get(n);
                if (actor != null) outline(actor, 0, 0);
            }
            shapes.end();
        } else if (copying && preview != null) {
            // 原节点不动，松开后再创建一次副本，避免拖动过程中加载资源。
            Group parent = gesture.actor.getParent();
            Vector2 delta = parent.localToStageCoordinates(new Vector2(preview.x - gesture.start.x,
                    preview.y - gesture.start.y)).sub(parent.localToStageCoordinates(new Vector2()));
            shapes.begin(ShapeRenderer.ShapeType.Line);
            shapes.setColor(1, .8f, .28f, 1);
            for (Node n : multi.isEmpty() ? Collections.singleton(selected) : multi) {
                Actor actor = scene.actors.get(n);
                if (actor != null) outline(actor, delta.x, delta.y);
            }
            shapes.end();
        } else if (hover != null && hover != selected && !multi.contains(hover) && !blocked && !locked.test(hover)) {
            Actor a = scene.actors.get(hover);
            if (a == null || a == scene.root || !a.isVisible()) return;
            shapes.begin(ShapeRenderer.ShapeType.Line);
            shapes.setColor(.44f, .73f, .91f, 1);
            outline(a, 0, 0);
            shapes.end();
        }
    }

    // 框选预览可能覆盖数百节点，复用两个顶点，避免逐帧创建整套手柄。
    private final Vector2 edgeStart = new Vector2(), edgeEnd = new Vector2();

    private void outline(Actor actor, float dx, float dy) {
        actor.localToStageCoordinates(edgeStart.setZero()).add(dx, dy);
        for (int i = 2; i <= 8; i += 2) {
            edgeEnd.set(actor.getWidth() * Gesture.U[i % 8], actor.getHeight() * Gesture.V[i % 8]);
            actor.localToStageCoordinates(edgeEnd).add(dx, dy);
            shapes.line(edgeStart, edgeEnd);
            edgeStart.set(edgeEnd);
        }
    }

    private void drawGap(Group parent, Arrange.Snap.Gap gap, boolean horizontal, float px) {
        if (gap == null) return;
        shapes.setColor(1, .78f, .3f, 1);
        for (int i = 0; i < 2; i++) {
            float start = i == 0 ? gap.first : gap.second;
            Vector2 a = horizontal ? new Vector2(start, gap.cross) : new Vector2(gap.cross, start);
            Vector2 b = horizontal ? new Vector2(start + gap.length, gap.cross) : new Vector2(gap.cross, start + gap.length);
            parent.localToStageCoordinates(a);
            parent.localToStageCoordinates(b);
            Vector2 tick = b.cpy().sub(a).nor().rotate90(1).scl(5 * px);
            shapes.line(a, b);
            shapes.line(a.x - tick.x, a.y - tick.y, a.x + tick.x, a.y + tick.y);
            shapes.line(b.x - tick.x, b.y - tick.y, b.x + tick.x, b.y + tick.y);
        }
    }

    /** 绘制选中节点（及多选）的边框；handles=true 时附带拖动/旋转手柄。 */
    private void drawSelection(float px, boolean handles) {
        drawInteraction();
        long now = System.nanoTime();
        if (pageStart != 0) {
            float t = ease(now - pageStart, 160);
            if (t >= 1) pageStart = 0;
            else {
                Gdx.gl.glEnable(GL20.GL_BLEND);
                Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
                shapes.begin(ShapeRenderer.ShapeType.Filled);
                shapes.setColor(.04f, .07f, .1f, .45f * (1 - t));
                shapes.rect(0, 0, scene.doc.width, scene.doc.height);
                shapes.end();
            }
        }
        shapes.begin(ShapeRenderer.ShapeType.Line);
        shapes.setColor(.48f, .7f, 1, 1);
        for (Node n : multi) {
            Actor extra = scene.actors.get(n);
            if (extra == null || n == selected) continue;
            outline(extra, 0, 0);
        }
        Actor a = scene.actors.get(selected);
        if (handles && gesture != null && a != null && a.hasParent()) {
            Group parent = a.getParent();
            if (moveAxis != 0 && preview != null) {
                Pose start = gesture.start;
                Vector2 from = parent.localToStageCoordinates(start.point(start.ax, start.ay));
                Vector2 to = parent.localToStageCoordinates(preview.point(preview.ax, preview.ay));
                shapes.setColor(.38f, .79f, 1, 1);
                shapes.line(from, to);
                shapes.circle(from.x, from.y, 4 * px, 12);
            }
            shapes.setColor(1, .49f, .74f, 1);
            // 吸附到参考线时不画品红辅助线，直接由该参考线变为金色高亮表示命中
            if (!Float.isNaN(snap.x) && snap.xGuide < 0)
                shapes.line(parent.localToStageCoordinates(new Vector2(snap.x, -1000)),
                        parent.localToStageCoordinates(new Vector2(snap.x, parent.getHeight() + 1000)));
            if (!Float.isNaN(snap.y) && snap.yGuide < 0)
                shapes.line(parent.localToStageCoordinates(new Vector2(-1000, snap.y)),
                        parent.localToStageCoordinates(new Vector2(parent.getWidth() + 1000, snap.y)));
            drawGap(parent, snap.gapX, true, px);
            drawGap(parent, snap.gapY, false, px);
        }
        if (a != null && a != scene.root) {
            Vector2[] corners = Gesture.handles(a, px);
            float pulse = 1 - ease(now - selectionStart, 220);
            shapes.setColor(.28f + .72f * pulse, .94f, .79f + .21f * pulse, 1);
            for (int i = 0; i < 8; i += 2) shapes.line(corners[i], corners[(i + 2) % 8]);
            if (handles && selected != editRoot()) {
                Gesture.spaceHandles(corners, px);
                shapes.line(corners[5], corners[Gesture.ROTATE]);
                shapes.end();
                shapes.begin(ShapeRenderer.ShapeType.Filled);
                int hot = gesture != null ? gesture.handle : panButton >= 0 || mouseX < 0 ? Gesture.MOVE
                        : nearestHandle(corners, cx + (mouseX - glWidth() * .5f) * px,
                                cy - (mouseY - glHeight() * .5f) * px, px);
                for (int i = 0; i < 8; i++) {
                    float radius = (i == hot ? 6 : 4 + 1.5f * pulse) * px;
                    if (i == hot) shapes.setColor(1f, 1f, 1f, 1f);
                    shapes.rect(corners[i].x - radius, corners[i].y - radius, 2 * radius, 2 * radius);
                    if (i == hot) shapes.setColor(.28f + .72f * pulse, .94f, .79f + .21f * pulse, 1);
                }
                Vector2 r = corners[Gesture.ROTATE], origin = corners[Gesture.ANCHOR];
                if (hot == Gesture.ROTATE) shapes.setColor(1f, 1f, 1f, 1f);
                shapes.circle(r.x, r.y, (hot == Gesture.ROTATE ? 9 : 7) * px, 20);
                shapes.setColor(.08f, .12f, .16f, 1);
                shapes.circle(r.x, r.y, 4 * px, 16);
                shapes.setColor(1, .73f, .27f, 1);
                shapes.circle(origin.x, origin.y, 6 * px, 16);
            }
        }
        shapes.end();
    }

    /** 在场景之上绘制参考线（青色虚线，拖动中或节点吸附命中时用金色）。 */
    private void drawGuides(float px, float dx, float dy) {
        if (!guidesVisible || (vGuides.isEmpty() && hGuides.isEmpty())) return;
        shapes.begin(ShapeRenderer.ShapeType.Line);
        float dash = 9f * px, gap = 6f * px, period = dash + gap;
        float x0 = cx - dx, x1 = cx + dx, y0 = cy - dy, y1 = cy + dy;
        for (int pass = 0; pass < 2; pass++) {
            List<Float> values = pass == 0 ? vGuides : hGuides;
            int snapped = pass == 0 ? snap.xGuide : snap.yGuide;
            for (int i = 0; i < values.size(); i++) {
                float v = values.get(i);
                boolean active = (dragGuideAxis == pass && dragGuideIndex == i) || (gesture != null && snapped == i);
                // 金色（拖动中 / 被吸附命中）或青色（常态）
                shapes.setColor(active ? 1f : .28f, active ? .73f : .94f, active ? .27f : .79f, 1f);
                if (pass == 0) {
                    for (float y = y0; y < y1; y += period)
                        shapes.line(v, y, v, Math.min(y + dash, y1));
                } else {
                    for (float x = x0; x < x1; x += period)
                        shapes.line(x, v, Math.min(x + dash, x1), v);
                }
            }
        }
        shapes.end();
    }

    @Override
    public void dispose() {
        if (activePreview != null) {
            activePreview.dispose();
            activePreview = null;
        }
        if (scene != null) scene.dispose();
        for (PreviewScene preview : parked.keySet()) preview.dispose();
        parked.clear();
        if (stage != null) stage.dispose();
        if (shapes != null) shapes.dispose();
    }
}
