package com.kw.gdx.layout;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.*;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.scenes.scene2d.*;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.viewport.ScreenViewport;
import com.kw.gdx.layout.LayoutDocument.Node;

import java.awt.Canvas;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.InputAdapter;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.function.Consumer;

/** LwjglCanvas pumps the GL context on Swing's event thread. Queue all GL work until render(). */
final class Board extends ApplicationAdapter {
    private final ArrayDeque<Runnable> jobs = new ArrayDeque<>();
    private final Consumer<Node> selection;
    private final Consumer<String> failure;
    private final Consumer<String> zoomText;
    private ShapeRenderer shapes;
    private Stage stage;
    private Canvas canvas;
    private float scale = 1, cx, cy;
    private boolean fitted = true;
    PreviewScene scene;
    Node selected;
    History history=new History();
    Runnable live=() -> {}, committed=() -> {};
    java.util.function.IntConsumer shortcut=key -> {};
    private Gesture gesture;
    private Pose preview;
    boolean blocked;
    java.util.function.BooleanSupplier validate=() -> true;

    void finish(boolean accept) {
        if (gesture==null) return;
        Gesture g=gesture;
        gesture=null;
        if (accept && preview!=null) history.edit(g.node,g.actor,g.start,preview);
        else g.start.apply(g.node,g.actor);
        preview=null;
        committed.run();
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
        Actor a=scene.actors.get(selected);
        int handle=Gesture.MOVE;
        boolean pinned=false;
        if (a!=null && a!=scene.root) {
            Vector2[] handles=Gesture.handles(a,1/scale);
            boolean alt=Gdx.input.isKeyPressed(Input.Keys.ALT_LEFT) || Gdx.input.isKeyPressed(Input.Keys.ALT_RIGHT);
            if (alt) handle=Gesture.ANCHOR;
            else {
                float best=10/scale;
                for (int i=0;i<=Gesture.ROTATE;i++) {
                    float distance=handles[i].dst(point);
                    if (distance<best) { best=distance; handle=i; }
                }
            }
            Vector2 local=a.stageToLocalCoordinates(point.cpy());
            pinned=ctrl() && local.x>=0 && local.y>=0 && local.x<=a.getWidth() && local.y<=a.getHeight();
        }
        if (handle==Gesture.MOVE && !pinned) {
            Node hit=pick(scene.root,point);
            selection.accept(hit==null ? scene.doc.root : hit);
            a=scene.actors.get(selected);
        }
        if (a!=null && a!=scene.root) gesture=new Gesture(selected,a,point,handle,shift());
    }

    private void drag(int x,int y) {
        preview=gesture.update(world(x,y),shift());
        preview.apply(gesture.node,gesture.actor);
        live.run();
    }

    Board(Consumer<Node> selection, Consumer<String> failure, Consumer<String> zoomText) {
        this.selection = selection;
        this.failure = failure;
        this.zoomText = zoomText;
    }

    void attach(Canvas target) { canvas = target; }

    private final InputAdapter input = new InputAdapter() {
        int lastX, lastY;
        @Override public boolean touchDown(int x, int y, int pointer, int button) {
            lastX = x;
            lastY = y;
            if (!blocked && scene!=null && button==Input.Buttons.LEFT) begin(world(x,y));
            return true;
        }
        @Override public boolean keyDown(int key) {
            if (key==Input.Keys.ESCAPE) finish(false);
            else if (ctrl() && !blocked && scene!=null) shortcut.accept(key);
            return true;
        }
        @Override public boolean touchUp(int x,int y,int pointer,int button) {
            if (gesture!=null && button==Input.Buttons.LEFT) {
                drag(x,y);
                finish(true);
            }
            return true;
        }
        @Override public boolean touchDragged(int x, int y, int pointer) {
            if (gesture!=null) { drag(x,y); return true; }
            if (scene == null || !(Gdx.input.isButtonPressed(Input.Buttons.MIDDLE) ||
                Gdx.input.isButtonPressed(Input.Buttons.RIGHT))) return false;
            fitted = false;
            cx -= (x-lastX)/scale;
            cy += (y-lastY)/scale;
            lastX = x;
            lastY = y;
            return true;
        }
        @Override public boolean scrolled(float amountX, float amountY) {
            if (scene == null || gesture!=null) return false;
            int x = Gdx.input.getX(), y = Gdx.input.getY();
            Vector2 before = world(x,y);
            zoom((float)(scale * Math.pow(1.13,-amountY)));
            Vector2 after = world(x,y);
            cx += before.x - after.x;
            cy += before.y - after.y;
            return true;
        }
    };

    private Node pick(Actor actor, Vector2 point) {
        if (!actor.isVisible()) return null;
        if (actor instanceof Group) {
            Group group = (Group)actor;
            for (int i = group.getChildren().size - 1; i >= 0; i--) {
                Node result = pick(group.getChild(i), point);
                if (result != null) return result;
            }
        }
        Vector2 v = actor.stageToLocalCoordinates(point.cpy());
        return v.x >= 0 && v.y >= 0 && v.x < actor.getWidth() && v.y < actor.getHeight() ? scene.nodes.get(actor) : null;
    }

    private Vector2 world(int x, int y) {
        return new Vector2(cx + (x-Gdx.graphics.getWidth()*.5f)/scale, cy - (y-Gdx.graphics.getHeight()*.5f)/scale);
    }

    void fit() {
        if (scene == null) return;
        cx = scene.doc.width / 2;
        cy = scene.doc.height / 2;
        zoom(Math.min((Gdx.graphics.getWidth()-48)/scene.doc.width, (Gdx.graphics.getHeight()-48)/scene.doc.height));
        fitted = true;
    }

    void zoom(float value) {
        fitted = false;
        scale = Math.max(.01f, Math.min(8, value));
        zoomText.accept(Math.round(scale * 100) + "%");
    }

    void open(LayoutDocument doc, Path base, Runnable ready) {
        jobs.add(() -> {
            PreviewScene next = new PreviewScene(doc, base);
            try { next.create(); }
            catch (RuntimeException e) { next.dispose(); throw e; }
            stage.clear();
            if (scene != null) scene.dispose();
            scene = next;
            history=new History();
            stage.addActor(scene.root);
            selected = doc.root;
            fit();
            ready.run();
        });
    }

    void insert(AssetIndex.Art art, java.awt.Point drop, Consumer<Node> ready) {
        if (scene == null) return;
        PreviewScene current = scene;
        Node parent = selected;
        Vector2 point = drop == null ? null : world(drop.x * Gdx.graphics.getWidth()/Math.max(1,canvas.getParent().getWidth()),
            drop.y * Gdx.graphics.getHeight()/Math.max(1,canvas.getParent().getHeight()));
        jobs.add(() -> {
            if (current == scene && !blocked) {
                Node n=scene.insert(parent,art,point==null ? null : point.x,point==null ? null : point.y);
                history.insert(scene,n);
                ready.accept(n);
            }
        });
    }

    @Override public void create() {
        Gdx.input.setInputProcessor(input);
        shapes = new ShapeRenderer();
        stage = new Stage(new ScreenViewport());
    }

    @Override public void resize(int width, int height) {
        stage.getViewport().update(width, height);
        if (fitted) fit();
    }

    @Override public void render() {
        while (!jobs.isEmpty()) {
            try { jobs.remove().run(); }
            catch (RuntimeException e) {
                e.printStackTrace();
                failure.accept(e.getMessage() == null ? e.toString() : e.getMessage());
            }
        }
        ScreenUtils.clear(.052f, .067f, .09f, 1);
        if (scene == null || Gdx.graphics.getWidth() <= 0 || Gdx.graphics.getHeight() <= 0) return;
        OrthographicCamera camera = (OrthographicCamera)stage.getCamera();
        camera.zoom = 1 / scale;
        camera.position.set(cx, cy, 0);
        camera.update();
        float w = scene.doc.width, h = scene.doc.height, px = 1/scale;
        shapes.setProjectionMatrix(camera.combined);
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        shapes.setColor(.142f, .165f, .205f, 1);
        shapes.rect(0, 0, w, h);
        shapes.setColor(.21f, .243f, .295f, 1);
        float dx = Gdx.graphics.getWidth() * px / 2, dy = Gdx.graphics.getHeight() * px / 2;
        float step = 24 * px;
        int firstX = Math.max(0,(int)((cx-dx)/step)), firstY = Math.max(0,(int)((cy-dy)/step));
        int lastX = (int)(Math.min(w,cx+dx)/step), lastY = (int)(Math.min(h,cy+dy)/step);
        for (int x = firstX; x <= lastX; x++)
            for (int y = firstY; y <= lastY; y++) shapes.rect(x*step,y*step,px,px);
        shapes.end();
        // Do not advance actions. The editor shows the design state, before game logic.
        stage.draw();
        shapes.begin(ShapeRenderer.ShapeType.Line);
        shapes.setColor(.36f, .42f, .51f, 1);
        shapes.rect(0, 0, w, h);
        Actor a = scene.actors.get(selected);
        if (a != null && a != scene.root) {
            Vector2[] handles=Gesture.handles(a,px);
            shapes.setColor(.28f,.94f,.79f,1);
            for (int i=0;i<8;i+=2) shapes.line(handles[i],handles[(i+2)%8]);
            shapes.line(handles[5],handles[Gesture.ROTATE]);
            shapes.end();
            shapes.begin(ShapeRenderer.ShapeType.Filled);
            for (int i=0;i<8;i++) shapes.rect(handles[i].x-4*px,handles[i].y-4*px,8*px,8*px);
            Vector2 r=handles[Gesture.ROTATE], origin=handles[Gesture.ANCHOR];
            shapes.circle(r.x,r.y,7*px,20);
            shapes.setColor(.08f,.12f,.16f,1);
            shapes.circle(r.x,r.y,4*px,16);
            shapes.setColor(1,.73f,.27f,1);
            shapes.circle(origin.x,origin.y,6*px,16);
        }
        shapes.end();
    }

    @Override public void dispose() {
        if (scene != null) scene.dispose();
        if (stage != null) stage.dispose();
        if (shapes != null) shapes.dispose();
    }
}
