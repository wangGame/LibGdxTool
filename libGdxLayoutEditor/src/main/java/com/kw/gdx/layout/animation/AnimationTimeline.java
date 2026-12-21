package com.kw.gdx.layout.animation;

import com.kw.gdx.layout.core.LayoutAnim;
import com.kw.gdx.layout.core.LayoutAnim.AnimNode;

import javax.swing.JComponent;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

final class AnimationTimeline extends JComponent {
    interface Move {
        void apply(AnimNode source, AnimNode target, int placement);
    }

    private static final int LABEL = 126, ROW = 27, RULER = 28;
    private final List<Lane> lanes = new ArrayList<>();
    private Lane picked;
    private int pressX, pressY, cursorX, cursorY;
    private boolean resize, dragging;
    private float seconds = 1;

    AnimationTimeline(Consumer<AnimNode> select, Move move, BiConsumer<AnimNode, Float> duration) {
        setToolTipText("拖到分组中间可加入该组，拖到行的上下边缘可调整顺序；拖动动作条右端可调整时长");
        MouseAdapter mouse = new MouseAdapter() {
            @Override public void mousePressed(MouseEvent e) {
                picked = lane(e.getY());
                if (picked == null) return;
                pressX = cursorX = e.getX();
                pressY = cursorY = e.getY();
                select.accept(picked.node);
                resize = picked.node.isStep() && !picked.node.step.separate
                        && Math.abs(pressX - x(picked.start + picked.length)) <= 7;
                repaint();
            }

            @Override public void mouseDragged(MouseEvent e) {
                cursorX = e.getX();
                cursorY = e.getY();
                dragging = picked != null && (dragging || Math.abs(cursorX - pressX) + Math.abs(cursorY - pressY) > 4);
                repaint();
            }

            @Override public void mouseReleased(MouseEvent e) {
                Lane source = picked;
                picked = null;
                if (dragging && source != null) {
                    if (resize) {
                        duration.accept(source.node, Math.max(.01f,
                                Math.round((source.length + (e.getX() - pressX) / scale()) * 100) / 100f));
                    } else {
                        Lane target = lane(e.getY());
                        if (target != null) move.apply(source.node, target.node, placement(target, e.getY()));
                    }
                }
                dragging = false;
                repaint();
            }
        };
        addMouseListener(mouse);
        addMouseMotionListener(mouse);
    }

    void setRoot(AnimNode root) {
        lanes.clear();
        if (root != null) add(root, 0, 0);
        seconds = Math.max(.1f, LayoutAnim.duration(root));
        setPreferredSize(new Dimension(375, RULER + lanes.size() * ROW));
        revalidate();
        repaint();
    }

    private void add(AnimNode node, float start, int depth) {
        lanes.add(new Lane(node, start, LayoutAnim.duration(node), depth));
        if (node.isStep()) return;
        for (AnimNode child : node.children) {
            add(child, start, depth + 1);
            if (node.kind == AnimNode.Kind.SEQUENCE) start += LayoutAnim.duration(child);
        }
    }

    private Lane lane(int y) {
        int row = (y - RULER) / ROW;
        return y < RULER || row >= lanes.size() ? null : lanes.get(row);
    }

    private int placement(Lane target, int y) {
        if (target.depth == 0) return 0;
        int offset = (y - RULER) % ROW;
        if (target.node.isGroup() && offset >= 7 && offset < ROW - 7) return 0;
        return offset < ROW / 2 ? -1 : 1;
    }

    private float scale() {
        return Math.max(1, getWidth() - LABEL - 24) / seconds;
    }

    private int x(float time) {
        return LABEL + Math.round(time * scale());
    }

    @Override protected void paintComponent(Graphics g) {
        g.setColor(new Color(32, 35, 42));
        g.fillRect(0, 0, getWidth(), getHeight());
        for (int tick = 0; tick <= 4; tick++) {
            float time = seconds * tick / 4;
            g.setColor(new Color(64, 69, 82));
            g.drawLine(x(time), RULER, x(time), getHeight());
            g.setColor(Color.LIGHT_GRAY);
            g.drawString(LayoutAnim.seconds(time) + "s", x(time) - 8, 18);
        }
        for (int i = 0; i < lanes.size(); i++) {
            Lane lane = lanes.get(i);
            int y = RULER + i * ROW;
            g.setColor(Color.LIGHT_GRAY);
            g.drawString(lane.node.isGroup() ? lane.node.kind.label : lane.node.step.type.label,
                    7 + Math.min(5, lane.depth) * 12, y + 18);
            int start = x(lane.start);
            int end = x(lane.start + lane.length);
            if (dragging && resize && lane == picked) end += cursorX - pressX;
            g.setColor(lane.node.isStep() ? new Color(92, 153, 226) : new Color(97, 113, 144));
            g.fillRoundRect(start, y + 5, Math.max(4, end - start), ROW - 10, 5, 5);
        }
        Lane target = lane(cursorY);
        if (dragging && !resize && target != null) {
            int y = RULER + lanes.indexOf(target) * ROW;
            int placement = placement(target, cursorY);
            g.setColor(Color.WHITE);
            if (placement == 0) g.drawRect(0, y, getWidth() - 1, ROW - 1);
            else g.drawLine(0, placement < 0 ? y : y + ROW - 1, getWidth(), placement < 0 ? y : y + ROW - 1);
        }
    }

    private static final class Lane {
        final AnimNode node;
        final float start, length;
        final int depth;

        Lane(AnimNode node, float start, float length, int depth) {
            this.node = node;
            this.start = start;
            this.length = length;
            this.depth = depth;
        }
    }
}
