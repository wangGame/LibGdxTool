package com.kw.gdx.layout;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.InputAdapter;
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
import com.kw.gdx.layout.LayoutDocument.Node;

import java.awt.Canvas;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * LwjglCanvas pumps the GL context on Swing's event thread. Queue all GL work until render().
 */
final class Board extends ApplicationAdapter {
    final java.util.Set<Node> multi = new java.util.LinkedHashSet<>();
    final Arrange.Snap snap = new Arrange.Snap();
    private final ArrayDeque<Runnable> jobs = new ArrayDeque<>();
    private final Consumer<Node> selection;
    private final Consumer<String> failure;
    private final Consumer<String> zoomText;
    private final java.util.Map<Node, Pose> companions = new java.util.LinkedHashMap<>();
    PreviewScene scene;
    Node selected;
    Consumer<Node> toggle;
    boolean snapping = true;
    boolean linkedScale = true;
    DeviceFrame device;
    History history = new History();
    Runnable live = () -> {
    }, committed = () -> {
    };
    java.util.function.IntConsumer shortcut = key -> {
    };
    boolean blocked;
    java.util.function.BooleanSupplier validate = () -> true;
    private ShapeRenderer shapes;
    private Stage stage;
    private Canvas canvas;
    private float scale = 1, cx, cy;
    private boolean fitted = true;
    private Gesture gesture;
    private Pose preview;
    private int pressX, pressY;

    // 标尺与参考线：坐标均为布局的世界坐标，v=垂直线(x 固定)，h=水平线(y 固定)
    private final List<Float> vGuides = new ArrayList<>();
    private final List<Float> hGuides = new ArrayList<>();
    private final List<Runnable> viewListeners = new ArrayList<>();
    private boolean guidesVisible = true;
    private int dragGuideAxis = -1, dragGuideIndex = -1; // 0=v, 1=h
    private int mouseX = -1, mouseY = -1; // GL 像素坐标，供标尺指针标记使用

    private final InputAdapter input = new InputAdapter() {
        int lastX, lastY;

        @Override
        public boolean touchDown(int x, int y, int pointer, int button) {
            lastX = x;
            lastY = y;
            mouseX = x;
            mouseY = y;
            fireView();
            if (!blocked && scene != null && button == Input.Buttons.LEFT) {
                pressX = x;
                pressY = y;
                // 参考线拖动优先于节点选择：Alt + 左键靠近参考线
                if (Gdx.input.isKeyPressed(Input.Keys.ALT_LEFT) || Gdx.input.isKeyPressed(Input.Keys.ALT_RIGHT)) {
                    int[] hit = guideAt(x, y);
                    if (hit != null) {
                        dragGuideAxis = hit[0];
                        dragGuideIndex = hit[1];
                        return true;
                    }
                }
                begin(world(x, y));
            }
            return true;
        }

        @Override
        public boolean keyDown(int key) {
            if (key == Input.Keys.ESCAPE) {
                finish(false);
            } else if ((key == Input.Keys.FORWARD_DEL || ctrl()) && !blocked && scene != null) {
                shortcut.accept(key);
            }
            return true;
        }

        @Override
        public boolean touchUp(int x, int y, int pointer, int button) {
            if (dragGuideAxis >= 0) {
                // 拖出画布范围即删除
                if (x < 0 || y < 0 || x > Gdx.graphics.getWidth() || y > Gdx.graphics.getHeight()) {
                    removeGuide(dragGuideAxis, dragGuideIndex);
                }
                dragGuideAxis = dragGuideIndex = -1;
                fireView();
                return true;
            }
            if (gesture != null && button == Input.Buttons.LEFT) {
                drag(x, y);
                finish(true);
            }
            return true;
        }

        @Override
        public boolean touchDragged(int x, int y, int pointer) {
            mouseX = x;
            mouseY = y;
            if (dragGuideAxis >= 0) {
                Vector2 p = world(x, y);
                setGuide(dragGuideAxis, dragGuideIndex, dragGuideAxis == 0 ? p.x : p.y);
                fireView();
                return true;
            }
            if (gesture != null) {
                drag(x, y);
                fireView();
                return true;
            }
            if (scene == null || !(Gdx.input.isButtonPressed(Input.Buttons.MIDDLE) ||
                    Gdx.input.isButtonPressed(Input.Buttons.RIGHT))) {
                return false;
            }
            fitted = false;
            cx -= (x - lastX) / scale;
            cy += (y - lastY) / scale;
            lastX = x;
            lastY = y;
            fireView();
            return true;
        }

        @Override
        public boolean mouseMoved(int x, int y) {
            mouseX = x;
            mouseY = y;
            fireView();
            return false;
        }

        @Override
        public boolean scrolled(float amountX, float amountY) {
            if (scene == null || gesture != null) return false;
            int x = Gdx.input.getX(), y = Gdx.input.getY();
            Vector2 before = world(x, y);
            zoom((float) (scale * Math.pow(1.13, -amountY)));
            Vector2 after = world(x, y);
            cx += before.x - after.x;
            cy += before.y - after.y;
            return true;
        }
    };

    Board(Consumer<Node> selection, Consumer<String> failure, Consumer<String> zoomText) {
        this.selection = selection;
        this.failure = failure;
        this.zoomText = zoomText;
    }

    void enqueue(Runnable action) {
        jobs.add(action);
    }

    void finish(boolean accept) {
        if (gesture == null) return;
        Gesture g = gesture;
        gesture = null;
        snap.clear();
        if (preview == null) {
            companions.clear();
            return;
        }
        if (accept && preview != null) {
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

    private void commitDrag(Node node, Actor actor, Pose start, Pose end) {
        if (end.x != start.x) end.x = Pose.hundredths(end.x).floatValue();
        if (end.y != start.y) end.y = Pose.hundredths(end.y).floatValue();
        history.edit(node, actor, start, end);
    }

    private boolean shift() {
        return Gdx.input.isKeyPressed(Input.Keys.SHIFT_LEFT) || Gdx.input.isKeyPressed(Input.Keys.SHIFT_RIGHT);
    }

    private boolean ctrl() {
        return Gdx.input.isKeyPressed(Input.Keys.CONTROL_LEFT) || Gdx.input.isKeyPressed(Input.Keys.CONTROL_RIGHT);
    }

    private void begin(Vector2 point) {
        finish(true);
        if (!validate.getAsBoolean()) return;
        // 分辨率预览(device != null)只影响渲染（设备框/裁剪），不再禁用交互：
        // 预览下同样可以点选与拖动，关掉弹窗后编辑体验一致，避免"只能点不能拖"。
        Actor a = scene.actors.get(selected);
        int handle = Gesture.MOVE;
        boolean pinned = false;
        if (a != null && a != scene.root) {
            Vector2[] handles = Gesture.handles(a, 1 / scale);
            boolean alt = Gdx.input.isKeyPressed(Input.Keys.ALT_LEFT) || Gdx.input.isKeyPressed(Input.Keys.ALT_RIGHT);
            if (alt) handle = Gesture.ANCHOR;
            else {
                float best = 10 / scale;
                for (int i = 0; i <= Gesture.ROTATE; i++) {
                    float distance = handles[i].dst(point);
                    if (distance < best) {
                        best = distance;
                        handle = i;
                    }
                }
            }
            Vector2 local = a.stageToLocalCoordinates(point.cpy());
            pinned = ctrl() && local.x >= 0 && local.y >= 0 && local.x <= a.getWidth() && local.y <= a.getHeight();
        }
        if (handle == Gesture.MOVE && !pinned) {
            Node hit = pick(scene.root, point);
            if (shift() && hit != null && hit.parent != null) {
                toggle.accept(hit);
                return;
            }
            if (multi.size() > 1 && multi.contains(hit) && multi.stream().allMatch(n -> n.parent == hit.parent)) {
                for (Node n : multi)
                    if (n != selected) companions.put(n, new Pose(n, scene.actors.get(n)));
            } else selection.accept(hit == null ? scene.doc.root : hit);
            a = scene.actors.get(selected);
        }
        if (a != null && a != scene.root)
            gesture = new Gesture(selected, a, point, handle, shift(), linkedScale);
    }

    private void drag(int x, int y) {
        if (preview == null && Math.abs(x - pressX) < 4 && Math.abs(y - pressY) < 4) return;
        preview = gesture.update(world(x, y), shift());
        snap.clear();
        if (snapping && companions.isEmpty() && gesture.handle == Gesture.MOVE && !ctrl() &&
                (preview.x != gesture.start.x || preview.y != gesture.start.y))
            snap.move(scene, gesture.node, preview, 7 / scale);
        preview.apply(gesture.node, gesture.actor);
        companions.forEach((n, p) -> scene.actors.get(n).setPosition(p.x + (preview.x - gesture.start.x), p.y + (preview.y - gesture.start.y)));
        live.run();
    }

    void attach(Canvas target) {
        canvas = target;
    }

    // ---- 标尺 / 参考线 API（标尺在 Swing EDT 上调用，读写均在 EDT，无需同步） ----

    void addViewListener(Runnable listener) {
        viewListeners.add(listener);
    }

    private void fireView() {
        for (Runnable listener : viewListeners) listener.run();
    }

    float scaleValue() {
        return scale;
    }

    /** 画布的 Swing 显示尺寸（逻辑像素），标尺按此长度绘制。 */
    int displayWidth() {
        return canvas == null ? 0 : canvas.getWidth();
    }

    int displayHeight() {
        return canvas == null ? 0 : canvas.getHeight();
    }

    /** GL 物理像素尺寸（native surface）。标尺据此把 GL 域 scale 换算成自身的 Swing 逻辑像素。 */
    int glWidth() {
        return Gdx.graphics == null ? 0 : Gdx.graphics.getWidth();
    }

    int glHeight() {
        return Gdx.graphics == null ? 0 : Gdx.graphics.getHeight();
    }

    float centerX() {
        return cx;
    }

    float centerY() {
        return cy;
    }

    int pointerX() {
        return mouseX;
    }

    int pointerY() {
        return mouseY;
    }

    boolean guidesVisible() {
        return guidesVisible;
    }

    void setGuidesVisible(boolean visible) {
        guidesVisible = visible;
        fireView();
    }

    List<Float> guides(int axis) {
        return axis == 0 ? vGuides : hGuides;
    }

    void addGuide(int axis, float value) {
        guides(axis).add(value);
        fireView();
    }

    void clearGuides() {
        vGuides.clear();
        hGuides.clear();
        dragGuideAxis = dragGuideIndex = -1;
        fireView();
    }

    void setGuideForRuler(int axis, int index, float value) {
        setGuide(axis, index, value);
        fireView();
    }

    void removeGuideForRuler(int axis, int index) {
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
    Vector2 toWorld(int sx, int sy) {
        return world(sx, sy);
    }

    private Node pick(Actor actor, Vector2 point) {
        if (!actor.isVisible()) return null;
        if (actor instanceof Group) {
            Group group = (Group) actor;
            for (int i = group.getChildren().size - 1; i >= 0; i--) {
                Node result = pick(group.getChild(i), point);
                if (result != null) return result;
            }
        }
        Vector2 v = actor.stageToLocalCoordinates(point.cpy());
        return v.x >= 0 && v.y >= 0 && v.x < actor.getWidth() && v.y < actor.getHeight() ? scene.nodes.get(actor) : null;
    }

    private Vector2 world(int x, int y) {
        return new Vector2(cx + (x - Gdx.graphics.getWidth() * .5f) / scale, cy - (y - Gdx.graphics.getHeight() * .5f) / scale);
    }

    void focusSelection() {
        if (scene == null || selected == null || selected.parent == null || device != null) {
            fit();
            return;
        }
        Actor a = scene.actors.get(selected);
        Vector2 center = a.localToStageCoordinates(new Vector2(a.getWidth() / 2, a.getHeight() / 2));
        cx = center.x;
        cy = center.y;
        fitted = false;
    }

    void fit() {
        if (scene == null) return;
        cx = scene.doc.width / 2;
        cy = scene.doc.height / 2;
        Rectangle rect = device == null ? new Rectangle(0, 0, scene.doc.width, scene.doc.height)
                : device.bounds(scene.doc.width, scene.doc.height);
        zoom(Math.min((Gdx.graphics.getWidth() - 48) / rect.width, (Gdx.graphics.getHeight() - 48) / rect.height));
        fitted = true;
    }

    void zoom(float value) {
        fitted = false;
        scale = Math.max(.01f, Math.min(8, value));
        zoomText.accept(Math.round(scale * 100) + "%");
        fireView();
    }

    void open(LayoutDocument doc, Path base, Runnable ready) {
        jobs.add(() -> {
            PreviewScene next = new PreviewScene(doc, base);
            try {
                next.create();
            } catch (RuntimeException e) {
                next.dispose();
                throw e;
            }
            stage.clear();
            if (scene != null) scene.dispose();
            scene = next;
            history = new History();
            stage.addActor(scene.root);
            selected = doc.root;
            multi.clear();
            fit();
            ready.run();
        });
    }

    void insert(AssetIndex.Art art, java.awt.Point drop, Consumer<Node> ready) {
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
        stage.getViewport().update(width, height);
        if (fitted) fit();
        fireView();
    }

    @Override
    public void render() {
        while (!jobs.isEmpty()) {
            try {
                jobs.remove().run();
            } catch (RuntimeException e) {
                e.printStackTrace();
                failure.accept(e.getMessage() == null ? e.toString() : e.getMessage());
            }
        }
        ScreenUtils.clear(0f, 0f, 0f, 1);
        if (scene == null || Gdx.graphics.getWidth() <= 0 || Gdx.graphics.getHeight() <= 0) return;
        OrthographicCamera camera = (OrthographicCamera) stage.getCamera();
        camera.zoom = 1 / scale;
        camera.position.set(cx, cy, 0);
        camera.update();
        float w = scene.doc.width, h = scene.doc.height, px = 1 / scale;
        shapes.setProjectionMatrix(camera.combined);
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        shapes.setColor(.142f, .165f, .205f, 1);
        Rectangle frame = device == null ? null : device.bounds(w, h);
        if (frame == null) {
            shapes.rect(0, 0, w, h);
        } else if (device.mode == DeviceFrame.Mode.Fit) {
            shapes.setColor(0, 0, 0, 1);
            shapes.rect(frame.x, frame.y, frame.width, frame.height);
            shapes.setColor(.142f, .165f, .205f, 1);
            shapes.rect(0, 0, w, h);
        } else {
            shapes.rect(frame.x, frame.y, frame.width, frame.height);
        }
        shapes.setColor(.21f, .243f, .295f, 1);
        float dx = Gdx.graphics.getWidth() * px / 2, dy = Gdx.graphics.getHeight() * px / 2;
        float step = 24 * px;
        int firstX = Math.max(0, (int) ((cx - dx) / step)), firstY = Math.max(0, (int) ((cy - dy) / step));
        int lastX = (int) (Math.min(w, cx + dx) / step), lastY = (int) (Math.min(h, cy + dy) / step);
        if (device == null) {
            for (int x = firstX; x <= lastX; x++) {
                for (int y = firstY; y <= lastY; y++) {
                    shapes.rect(x * step, y * step, px, px);
                }
            }
        }
        shapes.end();
        // Do not advance actions. The editor shows the design state, before game logic.
        if (frame != null) {
            Rectangle clip = device.mode == DeviceFrame.Mode.Fit ?
                    new Rectangle(0, 0, w, h) : frame;
            Rectangle screen = new Rectangle(
                    (clip.x - cx) * scale + Gdx.graphics.getWidth() / 2f, (clip.y - cy) * scale + Gdx.graphics.getHeight() / 2f,
                    clip.width * scale, clip.height * scale);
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
        stage.draw();
        shapes.begin(ShapeRenderer.ShapeType.Line);
        shapes.setColor(.36f, .42f, .51f, 1);
        shapes.rect(0, 0, w, h);
        shapes.end();
        drawSelection(px, true);
        drawGuides(px, dx, dy);
    }

    /** 绘制选中节点（及多选）的边框；handles=true 时附带拖动/旋转手柄。 */
    private void drawSelection(float px, boolean handles) {
        shapes.begin(ShapeRenderer.ShapeType.Line);
        shapes.setColor(.48f, .7f, 1, 1);
        for (Node n : multi) {
            Actor extra = scene.actors.get(n);
            if (extra == null || n == selected) continue;
            Vector2[] corners = Gesture.handles(extra, px);
            for (int i = 0; i < 8; i += 2) shapes.line(corners[i], corners[(i + 2) % 8]);
        }
        Actor a = scene.actors.get(selected);
        if (handles && gesture != null && a != null && a.hasParent()) {
            Group parent = a.getParent();
            shapes.setColor(1, .49f, .74f, 1);
            if (!Float.isNaN(snap.x))
                shapes.line(parent.localToStageCoordinates(new Vector2(snap.x, -1000)),
                        parent.localToStageCoordinates(new Vector2(snap.x, parent.getHeight() + 1000)));
            if (!Float.isNaN(snap.y))
                shapes.line(parent.localToStageCoordinates(new Vector2(-1000, snap.y)),
                        parent.localToStageCoordinates(new Vector2(parent.getWidth() + 1000, snap.y)));
        }
        if (a != null && a != scene.root) {
            Vector2[] corners = Gesture.handles(a, px);
            shapes.setColor(.28f, .94f, .79f, 1);
            for (int i = 0; i < 8; i += 2) shapes.line(corners[i], corners[(i + 2) % 8]);
            if (handles) {
                shapes.line(corners[5], corners[Gesture.ROTATE]);
                shapes.end();
                shapes.begin(ShapeRenderer.ShapeType.Filled);
                for (int i = 0; i < 8; i++)
                    shapes.rect(corners[i].x - 4 * px, corners[i].y - 4 * px, 8 * px, 8 * px);
                Vector2 r = corners[Gesture.ROTATE], origin = corners[Gesture.ANCHOR];
                shapes.circle(r.x, r.y, 7 * px, 20);
                shapes.setColor(.08f, .12f, .16f, 1);
                shapes.circle(r.x, r.y, 4 * px, 16);
                shapes.setColor(1, .73f, .27f, 1);
                shapes.circle(origin.x, origin.y, 6 * px, 16);
            }
        }
        shapes.end();
    }

    /** 在场景之上绘制参考线（青色虚线，拖动中的线用金色）。 */
    private void drawGuides(float px, float dx, float dy) {
        if (!guidesVisible || (vGuides.isEmpty() && hGuides.isEmpty())) return;
        shapes.begin(ShapeRenderer.ShapeType.Line);
        float dash = 9f * px, gap = 6f * px, period = dash + gap;
        float x0 = cx - dx, x1 = cx + dx, y0 = cy - dy, y1 = cy + dy;
        for (int pass = 0; pass < 2; pass++) {
            List<Float> values = pass == 0 ? vGuides : hGuides;
            for (int i = 0; i < values.size(); i++) {
                float v = values.get(i);
                boolean active = dragGuideAxis == pass && dragGuideIndex == i;
                // 金色（拖动中）或青色（常态）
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
        if (scene != null) scene.dispose();
        if (stage != null) stage.dispose();
        if (shapes != null) shapes.dispose();
    }
}
