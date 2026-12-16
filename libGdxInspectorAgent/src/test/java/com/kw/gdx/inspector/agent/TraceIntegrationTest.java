package com.kw.gdx.inspector.agent;

import org.junit.Test;
import java.io.*;

/** Run actual transformed LibGDX classes in isolation, with the JVM verifier enabled. */
public class TraceIntegrationTest {
    @Test public void realActorAndStageHooks() throws Exception {
        ClassLoader loader = new ClassLoader(getClass().getClassLoader()) {
            private final SceneTransformer transformer = new SceneTransformer();
            @Override protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                if (!name.startsWith("com.badlogic.gdx.scenes.scene2d.") && !name.startsWith("com.kw.gdx.inspector.agent."))
                    return super.loadClass(name, resolve);
                Class<?> existing = findLoadedClass(name);
                if (existing != null) return existing;
                String path = name.replace('.', '/');
                try (InputStream in = getResourceAsStream(path + ".class")) {
                    if (in == null) throw new ClassNotFoundException(name);
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    byte[] buf = new byte[4096];
                    int n;
                    while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
                    byte[] bytes = out.toByteArray();
                    byte[] modified = transformer.transform(this, path, null, null, bytes);
                    if (modified != null) bytes = modified;
                    return defineClass(name, bytes, 0, bytes.length);
                } catch (IOException ex) {
                    throw new ClassNotFoundException(name, ex);
                }
            }
        };
        Runnable scenario = (Runnable)loader.loadClass(TraceScenario.class.getName()).getDeclaredConstructor().newInstance();
        scenario.run();
    }
}
