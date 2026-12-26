package com.kw.gdx.screen;

import com.badlogic.gdx.Screen;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.*;

public class ScreenStackTest {
    public static class TestScreen implements Screen, ScreenArgsAware {
        final String name;
        ScreenParams params;
        int showCount;
        boolean hidden;

        public TestScreen() {
            this("unnamed");
        }

        TestScreen(String name) {
            this.name = name;
        }

        @Override
        public void onParams(ScreenParams params) {
            this.params = params;
        }

        @Override
        public void show() {
            showCount++;
            hidden = false;
        }

        @Override
        public void render(float delta) {
        }

        @Override
        public void resize(int width, int height) {
        }

        @Override
        public void pause() {
        }

        @Override
        public void resume() {
        }

        @Override
        public void hide() {
            hidden = true;
        }

        @Override
        public void dispose() {
        }
    }

    public static class HomeScreen extends TestScreen {
        public HomeScreen() {
            super("home");
        }
    }

    public static class DetailScreen extends TestScreen {
        public DetailScreen() {
            super("detail");
        }
    }

    public static class SettingsScreen extends TestScreen {
        public SettingsScreen() {
            super("settings");
        }
    }

    private static class FakeHost implements ScreenHost {
        Screen current;
        final List<Screen> disposed = new ArrayList<Screen>();

        @Override
        public void show(Screen screen) {
            if (current != null) {
                current.hide();
            }
            current = screen;
            current.show();
        }

        @Override
        public void dispose(Screen screen) {
            disposed.add(screen);
        }

        @Override
        public Screen current() {
            return current;
        }
    }

    private FakeHost host;
    private ScreenStack stack;

    @Before
    public void setUp() {
        host = new FakeHost();
        host.show(new HomeScreen());
        stack = new ScreenStack(host, new ScreenStack.ScreenFactory() {
            @Override
            public Screen create(Class<? extends Screen> type, ScreenParams params) {
                try {
                    return type.getDeclaredConstructor().newInstance();
                } catch (ReflectiveOperationException e) {
                    throw new RuntimeException(e);
                }
            }
        });
    }

    @Test
    public void pushPopPreservesRootAndPassesParams() {
        stack.push(DetailScreen.class, ScreenParams.of("level", 5).put("open", true));
        assertEquals(2, stack.size());
        assertTrue(stack.current() instanceof DetailScreen);
        TestScreen detail = (TestScreen) stack.current();
        assertEquals(5, detail.params.getInt("level", -1));
        assertTrue(detail.params.getBoolean("open", false));
        assertTrue(host.disposed.isEmpty());
        assertTrue(((TestScreen) stack.current()).showCount == 1);

        assertTrue(stack.back());
        assertEquals(1, stack.size());
        assertTrue(stack.current() instanceof HomeScreen);
        assertTrue(host.disposed.contains(detail));
        assertEquals(2, ((TestScreen) stack.current()).showCount);

        assertFalse(stack.pop());
    }

    @Test
    public void replaceDisposesOldScreen() {
        stack.push(DetailScreen.class);
        Screen old = stack.current();
        stack.replace(SettingsScreen.class);
        assertTrue(stack.current() instanceof SettingsScreen);
        assertTrue(host.disposed.contains(old));
        assertEquals(2, stack.size());
    }

    @Test
    public void popToDisposesAllScreensAboveTarget() {
        stack.push(DetailScreen.class);
        Screen detail = stack.current();
        stack.push(SettingsScreen.class);
        Screen settings = stack.current();

        assertTrue(stack.popTo(HomeScreen.class, false));
        assertTrue(stack.current() instanceof HomeScreen);
        assertTrue(host.disposed.contains(detail));
        assertTrue(host.disposed.contains(settings));
        assertEquals(1, stack.size());
        assertFalse(stack.popTo(HomeScreen.class, false));
    }

    @Test
    public void transitionIsDrivenByRender() {
        FadeTransition transition = new FadeTransition(0.5f);
        stack.push(DetailScreen.class, new ScreenParams(), transition);
        assertTrue(stack.hasTransition());
        stack.render(0.25f);
        assertTrue(stack.hasTransition());
        stack.render(0.3f);
        assertFalse(stack.hasTransition());
        assertEquals(0f, FadeTransition.alphaAt(0f), 0.0001f);
        assertEquals(1f, FadeTransition.alphaAt(0.5f), 0.0001f);
        assertEquals(0f, FadeTransition.alphaAt(1f), 0.0001f);
    }

    @Test
    public void clearKeepsCurrentAndDisposesCached() {
        stack.push(DetailScreen.class);
        Screen cached = stack.current();
        stack.push(SettingsScreen.class);
        Screen current = stack.current();
        stack.clear();
        assertFalse(host.disposed.contains(current));
        assertTrue(host.disposed.contains(cached));
        assertEquals(0, stack.size());
    }

    @Test
    public void pushExistingInstanceIsSupported() {
        TestScreen custom = new TestScreen("custom");
        stack.push(custom, ScreenParams.of("from", "instance"), null);
        assertSame(custom, stack.current());
        assertEquals("instance", custom.params.getString("from", ""));
        assertEquals(1, custom.showCount);
    }
}
