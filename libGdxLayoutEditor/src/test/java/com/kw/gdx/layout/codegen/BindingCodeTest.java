package com.kw.gdx.layout.codegen;

import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.kw.gdx.layout.core.CodeGenMarks;
import com.kw.gdx.layout.core.CodeGenMarks.*;
import com.kw.gdx.layout.core.History;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.LayoutDocument.Node;
import com.kw.gdx.layout.core.LayoutFile;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import javax.tools.ToolProvider;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import static org.junit.Assert.*;

public class BindingCodeTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();
    private final LayoutDocument doc = LayoutDocument.blank();
    private final Node btn = add("homeBtn");
    private final Node panel = add("panel");
    private final LayoutCodeGen.Options options = LayoutCodeGen.defaultsForPath(Paths.get("shop.layout.json"));

    private Node add(String name) {
        return doc.insert(doc.root, name, null, "", 0, 0, 50, 50);
    }

    @Test public void configurationSurvivesUndoSaveAndLegacyFlags() throws Exception {
        CodeGenMarks.set(btn, null, false, true);
        History history = new History();
        Settings config = CodeGenMarks.read(btn);
        assertEquals(Action.CALLBACK, config.events.get(Trigger.CLICK).action);
        config.events.put(Trigger.DOWN, new Event(Action.SHOW, "panel"));
        config.field = true;
        assertTrue(CodeGenMarks.configure(btn, history, config));
        assertFalse(CodeGenMarks.configure(btn, history, config));
        history.step(false);
        assertEquals(1, CodeGenMarks.read(btn).events.size());
        history.step(true);
        CodeGenMarks.toggle(btn, history, CodeGenMarks.ANIMATION);
        Path file = temp.getRoot().toPath().resolve("shop.layout.json");
        new LayoutFile(doc, file.getParent()).save(file, false);
        Settings loaded = CodeGenMarks.read(LayoutDocument.read(file).root.children.get(0));
        assertTrue(loaded.field && loaded.animation);
        assertEquals(2, loaded.events.size());
        assertEquals("panel", loaded.events.get(Trigger.DOWN).value);
        assertEquals(Action.CALLBACK, loaded.events.get(Trigger.CLICK).action);
        CodeGenMarks.configure(btn, history, new Settings());
        assertFalse(CodeGenMarks.marked(btn));
    }

    @Test public void invalidTargetsNeverProducePartialCode() {
        Settings config = new Settings();
        config.events.put(Trigger.CLICK, new Event(Action.CALLBACK, "class"));
        config.events.put(Trigger.DOWN, new Event(Action.HIDE, "gone"));
        config.events.put(Trigger.UP, new Event(Action.PLAY, "panel"));
        CodeGenMarks.configure(btn, null, config);
        add("homeBtn");
        BindingCode result = BindingCode.generate(doc, options);
        assertNull(result.source);
        assertEquals(4, result.errors.size());
        assertTrue(result.errors.toString().contains("gone"));
        assertThrows(IllegalArgumentException.class, result::requireValid);
    }

    @Test public void sharedCallbacksAndCollidingNames() {
        Settings config = new Settings();
        config.events.put(Trigger.CLICK, new Event(Action.CALLBACK, "closeShop"));
        CodeGenMarks.configure(add("go-back"), null, config);
        CodeGenMarks.configure(add("go back"), null, config);
        BindingCode result = BindingCode.generate(doc, options);
        result.requireValid();
        assertEquals(2, result.events);
        assertTrue(result.source.contains("public Actor go_back2;"));
        assertEquals(2, result.example.split("void closeShop\\(").length);
        assertTrue(result.dialog.contains("ui.bind(this);"));
        assertTrue(result.source.contains("new DmnOrdinaryButtonListener()"));
        LayoutCodeGen.Result bundle = LayoutCodeGen.generate(doc, options);
        assertEquals(result.source, bundle.bindingSource);
        assertEquals(result.dialog, bundle.full);
    }

    @Test public void realScene2dRebindRemoveAndDispatch() throws Exception {
        Settings config = new Settings();
        config.events.put(Trigger.DOWN, new Event(Action.HIDE, "panel"));
        config.events.put(Trigger.CLICK, new Event(Action.TOGGLE, "panel"));
        config.events.put(Trigger.UP, new Event(Action.PLAY, "panel"));
        CodeGenMarks.configure(btn, null, config);
        CodeGenMarks.set(panel, null, false, true);
        options.packageName = "example";
        options.listenerClass = "ClickListener";
        options.listenerImport = ClickListener.class.getName();
        options.animations.put("panel", "Actions.fadeIn(0.25f)");
        BindingCode result = BindingCode.generate(doc, options);
        result.requireValid();
        assertTrue(result.source.contains("onPanelClick("));
        Path dir = temp.getRoot().toPath();
        Path source = dir.resolve("ShopBindings.java");
        GeneratedJava.save(source, result.className, result.source, options.cocosPath, true);
        String cp = Paths.get(Actor.class.getProtectionDomain().getCodeSource().getLocation().toURI()).toString();
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null,
                "-encoding", "UTF-8", "-proc:none", "-classpath", cp, "-d", dir.toString(), source.toString()));
        try (URLClassLoader loader = new URLClassLoader(new URL[]{dir.toUri().toURL()}, getClass().getClassLoader())) {
            Class<?> type = loader.loadClass("example.ShopBindings");
            Object ui = type.getConstructor().newInstance();
            Group root = new Group();
            Actor button = new Actor(), target = new Actor();
            button.setName("homeBtn");
            button.setSize(50, 50);
            button.setTouchable(Touchable.disabled);
            target.setName("panel");
            root.addActor(button);
            root.addActor(target);
            ClickListener original = new ClickListener();
            button.addListener(original);
            type.getMethod("bind", Group.class).invoke(ui, root);
            type.getMethod("bind", Group.class).invoke(ui, root);
            assertThrows(InvocationTargetException.class,
                    () -> type.getMethod("bind", Group.class).invoke(ui, new Group()));
            assertSame(button, type.getField("homeBtn").get(ui));
            assertEquals(2, button.getListeners().size);
            assertEquals(Touchable.enabled, button.getTouchable());
            InputEvent e = new InputEvent();
            e.setListenerActor(button);
            ClickListener listener = (ClickListener)button.getListeners().get(1);
            assertTrue(listener.touchDown(e, 1, 2, 0, 0));
            assertFalse(target.isVisible());
            listener.touchUp(e, 1, 2, 0, 0);
            assertTrue(target.isVisible());
            assertEquals(1, target.getActions().size);
            assertTrue(listener.touchDown(e, 1, 2, 0, 0));
            e.setStageX(Integer.MIN_VALUE);
            e.setStageY(Integer.MIN_VALUE);
            listener.touchUp(e, 1, 2, 0, 0);
            assertFalse(target.isVisible());
            assertEquals(1, target.getActions().size);
            target.setVisible(true);
            e.setStageX(1);
            e.setStageY(2);
            type.getMethod("unbind").invoke(ui);
            listener.clicked(e, 1, 2);
            assertTrue(target.isVisible());
            assertEquals(Touchable.disabled, button.getTouchable());
            assertEquals(1, button.getListeners().size);
            assertSame(original, button.getListeners().first());
            assertNull(type.getField("panel").get(ui));
            assertEquals(0, target.getListeners().size);
        }
    }

    @Test public void protectsHandwrittenFilesAndOtherLayouts() throws Exception {
        Path file = temp.getRoot().toPath().resolve("Shop.java");
        GeneratedJava.save(file, "Shop", "first\n", "shop.json", true);
        GeneratedJava.save(file, "Shop", "second\n", "shop.json", true);
        assertTrue(new String(Files.readAllBytes(file), StandardCharsets.UTF_8).endsWith("second\n"));
        assertThrows(IOException.class, () -> GeneratedJava.save(file, "Shop", "x", "other.json", true));
        assertThrows(IOException.class, () -> GeneratedJava.save(file, "Shop", "x", "shop.json", false));
        Files.write(file, "my edits".getBytes(StandardCharsets.UTF_8), StandardOpenOption.APPEND);
        byte[] original = Files.readAllBytes(file);
        assertThrows(IOException.class, () -> GeneratedJava.save(file, "Shop", "x", "shop.json", true));
        assertArrayEquals(original, Files.readAllBytes(file));
    }
}
