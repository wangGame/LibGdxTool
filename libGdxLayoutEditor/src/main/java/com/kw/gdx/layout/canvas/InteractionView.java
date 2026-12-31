package com.kw.gdx.layout.canvas;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.glutils.FrameBuffer;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.utils.BufferUtils;
import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonWriter;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.viewport.StretchViewport;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.ui.Style;

import javax.swing.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.nio.ByteBuffer;
import java.util.function.Consumer;

/** Swing 输入和 Board.render 都运行在 EDT，GL 操作只在 render / dispose 中执行。 */
public final class InteractionView extends JPanel implements OffscreenPreview {
    private final PreviewScene scene;
    private final Consumer<String> log;
    private Stage stage;
    private Interaction session;
    private FrameBuffer buffer;
    private BufferedImage image;
    private ByteBuffer pixels;
    private boolean pressed, dirty = true, outlines = true;
    private Actor pressedButton;
    private String error;
    private long lastFrame;
    private float elapsed;

    public InteractionView(PreviewScene original, Consumer<String> log) {
        this.log = log;
        LayoutDocument doc = original.doc;
        scene = new PreviewScene(new LayoutDocument(doc.file,
                new JsonReader().parse(doc.json.toJson(JsonWriter.OutputType.json))), original.base);
        setBackground(Style.BACK);
        MouseAdapter mouse = new MouseAdapter() {
            @Override public void mousePressed(MouseEvent e) {
                if (!SwingUtilities.isLeftMouseButton(e) || image == null || !area().contains(e.getPoint())) return;
                cancelPress();
                pressed = true;
                pressedButton = buttonAt(e);
                repaint();
                if (!stage.touchDown(x(e), y(e), 0, 0)) {
                    Vector2 p = stage.screenToStageCoordinates(new Vector2(x(e), y(e)));
                    Actor hit = stage.hit(p.x, p.y, true);
                    log.accept(hit == null || hit.getName() == null ? "此处没有绑定事件"
                            : "命中 " + hit.getName() + "，未响应事件");
                }
                dirty = true;
            }
            @Override public void mouseDragged(MouseEvent e) {
                if (pressed) stage.touchDragged(x(e), y(e), 0);
            }
            @Override public void mouseReleased(MouseEvent e) {
                if (!pressed || !SwingUtilities.isLeftMouseButton(e)) return;
                pressed = false;
                pressedButton = null;
                repaint();
                stage.touchUp(x(e), y(e), 0, 0);
                dirty = true;
            }
            @Override public void mouseMoved(MouseEvent e) {
                setCursor(Cursor.getPredefinedCursor(buttonAt(e) == null ? Cursor.DEFAULT_CURSOR : Cursor.HAND_CURSOR));
            }
        };
        addMouseListener(mouse);
        addMouseMotionListener(mouse);
    }

    private Actor buttonAt(MouseEvent e) {
        if (image == null || !area().contains(e.getPoint())) return null;
        Vector2 p = stage.screenToStageCoordinates(new Vector2(x(e), y(e)));
        for (Actor hit = stage.hit(p.x, p.y, true); hit != null; hit = hit.getParent())
            if (session.buttons.containsKey(hit)) return hit;
        return null;
    }

    private Rectangle area() {
        double scale = Math.min((getWidth() - 24d) / scene.doc.width, (getHeight() - 24d) / scene.doc.height);
        int w = Math.max(1, (int)Math.round(scene.doc.width * scale));
        int h = Math.max(1, (int)Math.round(scene.doc.height * scale));
        return new Rectangle((getWidth() - w) / 2, (getHeight() - h) / 2, w, h);
    }

    private int x(MouseEvent e) {
        Rectangle r = area();
        return (int)Math.floor((e.getX() - r.x) * (double)image.getWidth() / r.width);
    }

    private int y(MouseEvent e) {
        Rectangle r = area();
        // Scene2D 用主窗口高度翻转屏幕 Y，而预览的原点在离屏缓冲区左下角。
        return Gdx.graphics.getHeight() - image.getHeight()
                + (int)Math.floor((e.getY() - r.y) * (double)image.getHeight() / r.height);
    }

    public void cancelPress() {
        if (pressed) stage.cancelTouchFocus();
        pressed = false;
        pressedButton = null;
        repaint();
    }

    public void reset() {
        if (session == null) return;
        cancelPress();
        session.reset();
        elapsed = 0;
        dirty = true;
    }

    public void outlines(boolean enabled) {
        outlines = enabled;
        repaint();
    }

    @Override public void render(float delta) {
        if (error != null || getWidth() < 30 || getHeight() < 30) return;
        try {
            if (stage == null) {
                scene.create();
                session = new Interaction(scene, log);
                stage = new Stage(new StretchViewport(scene.doc.width, scene.doc.height));
                stage.addActor(scene.root);
                if (!scene.warnings.isEmpty()) log.accept("资源警告    " + scene.warnings.size() + " 条");
            }
            Rectangle area = area();
            double factor = Math.min(1d, 1400d / Math.max(area.width, area.height));
            int w = Math.max(1, (int)(area.width * factor)), h = Math.max(1, (int)(area.height * factor));
            long now = System.nanoTime();
            elapsed = Math.min(.1f, elapsed + Math.max(0, delta));
            if (!dirty && now - lastFrame < 33_000_000L) return;
            lastFrame = now;
            if (buffer == null || w != buffer.getWidth() || h != buffer.getHeight()) {
                if (buffer != null) buffer.dispose();
                buffer = new FrameBuffer(Pixmap.Format.RGBA8888, w, h, false);
                pixels = BufferUtils.newByteBuffer(w * h * 4).order(java.nio.ByteOrder.BIG_ENDIAN);
                image = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
                stage.getViewport().update(w, h, true);
                dirty = true;
            }
            boolean moving = session.advance(elapsed);
            elapsed = 0;
            if (!dirty && !moving) return;
            buffer.begin();
            try {
                ScreenUtils.clear(.12f, .15f, .20f, 1);
                stage.draw();
                capture(w, h);
            } finally {
                buffer.end();
            }
            dirty = false;
            repaint();
        } catch (RuntimeException ex) {
            error = ex.getMessage() == null ? ex.toString() : ex.getMessage();
            log.accept(error);
            dispose();
            repaint();
        }
    }

    // 复用图像和读取缓冲。静止时不回读，播放时最多约 30 帧/秒。
    private void capture(int w, int h) {
        pixels.clear();
        Gdx.gl.glReadPixels(0, 0, w, h, GL20.GL_RGBA, GL20.GL_UNSIGNED_BYTE, pixels);
        int[] rgb = ((DataBufferInt)image.getRaster().getDataBuffer()).getData();
        for (int y = 0; y < h; y++) {
            int dest = (h - 1 - y) * w;
            for (int x = 0; x < w; x++) {
                int i = (y * w + x) * 4;
                rgb[dest + x] = pixels.getInt(i) >>> 8;
            }
        }
    }

    @Override protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        if (image == null) {
            g.setColor(error == null ? Style.DIM : Style.GOLD);
            g.drawString(error == null ? "正在载入布局…" : "预览未启动，请查看右侧记录", 18, 32);
            return;
        }
        Graphics2D canvas = (Graphics2D)g.create();
        try {
            Rectangle r = area();
            canvas.drawImage(image, r.x, r.y, r.width, r.height, null);
            if (!outlines) return;
            canvas.clip(r);
            canvas.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            canvas.setColor(Style.MINT);
            canvas.setStroke(new BasicStroke(1.5f));
            Vector2 point = new Vector2();
            for (Actor actor : session.buttons.keySet()) {
                if (!actor.ascendantsVisible()) continue;
                Path2D path = new Path2D.Float();
                for (int i = 0; i < 4; i++) {
                    actor.localToStageCoordinates(point.set(i == 1 || i == 2 ? actor.getWidth() : 0, i >= 2 ? actor.getHeight() : 0));
                    float x = r.x + point.x / scene.doc.width * r.width;
                    float y = r.y + (1 - point.y / scene.doc.height) * r.height;
                    if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
                }
                path.closePath();
                if (actor == pressedButton) {
                    canvas.setColor(new Color(Style.MINT.getRGB() & 0x00ffffff | 0x44000000, true));
                    canvas.fill(path);
                    canvas.setColor(Style.MINT);
                }
                canvas.draw(path);
            }
        } finally { canvas.dispose(); }
    }

    @Override public void dispose() {
        cancelPress();
        if (stage != null) stage.dispose();
        if (buffer != null) buffer.dispose();
        scene.dispose();
        stage = null;
        session = null;
        buffer = null;
        pixels = null;
        image = null;
    }
}
