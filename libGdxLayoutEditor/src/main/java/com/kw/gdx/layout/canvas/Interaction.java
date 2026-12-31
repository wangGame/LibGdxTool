package com.kw.gdx.layout.canvas;

import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.kw.gdx.layout.codegen.BindingCode;
import com.kw.gdx.layout.codegen.LayoutCodeGen;
import com.kw.gdx.layout.core.CodeGenMarks;
import com.kw.gdx.layout.core.CodeGenMarks.Event;
import com.kw.gdx.layout.core.CodeGenMarks.Settings;
import com.kw.gdx.layout.core.CodeGenMarks.Trigger;
import com.kw.gdx.layout.core.LayoutAnim;
import com.kw.gdx.layout.core.LayoutDocument.Node;
import com.kw.gdx.layout.core.Pose;
import com.kw.gdx.layout.core.Prefab;

import java.util.*;
import java.util.function.Consumer;

/** 只接收预览专用的场景副本。触摸交给 Scene2D，业务方法只记入日志。 */
final class Interaction {
    final Map<Actor, String> buttons = new LinkedHashMap<>();
    private final Map<String, Actor> targets = new HashMap<>();
    private final Map<Actor, List<LayoutAnim.Clip>> animations = new LinkedHashMap<>();
    private final Map<Actor, LayoutAnim.Initial> initial = new IdentityHashMap<>();
    private final List<Actor> autoplay = new ArrayList<>();
    private final List<Runnable> restore = new ArrayList<>();
    private final Consumer<String> log;
    private final Group root;

    Interaction(PreviewScene scene, Consumer<String> log) {
        this.log = log;
        root = scene.root;
        LayoutCodeGen.Options options = LayoutCodeGen.defaults(scene.doc);
        Prefab.walk(scene.doc.root, node -> {
            Actor actor = scene.actors.get(node);
            if (actor == null) throw new IllegalArgumentException("无法加载节点 " + node);
            if (node.parent == null) return;
            targets.put(node.name, actor);
            List<LayoutAnim.Clip> clips = LayoutAnim.read(node.data);
            if (clips.isEmpty()) return;
            LayoutAnim.Initial pose = new LayoutAnim.Initial(new Pose(node, actor));
            options.animations.put(node.name, LayoutAnim.actionExpr(clips, pose, 0));
            animations.put(actor, clips);
            initial.put(actor, pose);
        });
        BindingCode.inspect(scene.doc, options).requireValid();
        Prefab.walk(scene.doc.root, node -> {
            Actor actor = scene.actors.get(node);
            actor.clearActions();
            actor.clearListeners();
            if (node.parent == null) return;
            remember(actor);
            if (!CodeGenMarks.marked(node)) return;
            Settings config = CodeGenMarks.read(node);
            if (config.animation) autoplay.add(actor);
            if (!config.events.isEmpty()) bind(node, actor, config);
        });
        reset();
    }

    private void remember(Actor actor) {
        float x = actor.getX(), y = actor.getY(), sx = actor.getScaleX(), sy = actor.getScaleY();
        float angle = actor.getRotation(), alpha = actor.getColor().a;
        boolean visible = actor.isVisible();
        boolean transform = actor instanceof Group && ((Group)actor).isTransform();
        restore.add(() -> {
            actor.clearActions();
            actor.setPosition(x, y);
            actor.setScale(sx, sy);
            actor.setRotation(angle);
            actor.getColor().a = alpha;
            actor.setVisible(visible);
            if (actor instanceof Group) ((Group)actor).setTransform(transform);
        });
    }

    void reset() {
        restore.forEach(Runnable::run);
        log.accept("已就绪    " + buttons.size() + " 个交互节点");
        if (buttons.isEmpty()) log.accept("在属性面板「事件绑定」中添加交互");
        for (Actor actor : autoplay) {
            play(actor);
            log.accept("初始化播放    " + actor.getName());
        }
    }

    boolean advance(float delta) {
        for (Actor actor : animations.keySet()) if (actor.hasActions()) {
            root.act(delta);
            return true;
        }
        return false;
    }

    private void play(Actor actor) {
        if (actor instanceof Group) ((Group)actor).setTransform(true);
        actor.addAction(LayoutAnim.previewAction(animations.get(actor), initial.get(actor)));
    }

    private void bind(Node node, Actor actor, Settings config) {
        buttons.put(actor, node.name);
        actor.setTouchable(Touchable.enabled);
        actor.addListener(new ClickListener() {
            @Override public boolean touchDown(InputEvent event, float x, float y, int pointer, int button) {
                if (!super.touchDown(event, x, y, pointer, button)) return false;
                fire(Trigger.DOWN, event);
                return true;
            }

            @Override public void clicked(InputEvent event, float x, float y) {
                fire(Trigger.CLICK, event);
            }

            @Override public void touchUp(InputEvent event, float x, float y, int pointer, int button) {
                super.touchUp(event, x, y, pointer, button);
                fire(Trigger.UP, event);
            }

            private void fire(Trigger trigger, InputEvent input) {
                Event event = config.events.get(trigger);
                if (event == null || input.isTouchFocusCancel()) return;
                String label = node.name + "  ·  " + trigger.label + " → ";
                if (event.action == CodeGenMarks.Action.CALLBACK) {
                    String name = event.value.isEmpty() ? BindingCode.defaultMethod(node.name, trigger) : event.value;
                    log.accept(label + name + "()  [模拟]");
                    return;
                }
                Actor target = targets.get(event.value);
                switch (event.action) {
                    case PLAY: play(target); break;
                    case SHOW: target.setVisible(true); break;
                    case HIDE: target.setVisible(false); break;
                    case TOGGLE: target.setVisible(!target.isVisible()); break;
                    default: throw new IllegalStateException(event.action.name());
                }
                log.accept(label + event.action.label + "  " + event.value);
            }
        });
    }
}
