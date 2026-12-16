package com.kw.gdx.inspector.agent;

import org.junit.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.*;
import static org.objectweb.asm.Opcodes.ASM9;

public class SceneTransformerTest {
    private final SceneTransformer transformer = new SceneTransformer();

    @Test public void observesRealDrawAndRender() throws IOException {
        assertEquals(Arrays.asList("stage", "limit"), calls("com/badlogic/gdx/scenes/scene2d/Stage"));
        assertEquals(Arrays.asList("render", "dispose", "swap"),
            calls("com/badlogic/gdx/backends/lwjgl/LwjglApplication"));
        assertEquals(Arrays.asList("delta"), calls("com/badlogic/gdx/backends/lwjgl/LwjglGraphics"));
        assertEquals(Arrays.asList("input"), calls("com/badlogic/gdx/backends/lwjgl/DefaultLwjglInput"));
        assertNotNull(calls("com/badlogic/gdx/scenes/scene2d/Actor"));
        assertTrue(calls("com/badlogic/gdx/assets/AssetManager").contains("manager"));
        assertEquals(Arrays.asList("created", "deleted"), calls("com/badlogic/gdx/graphics/Texture"));
        assertNull(transformer.transform(null, "com/kw/gdx/BaseGame", null, null, null));
    }

    private List<String> calls(String name) throws IOException {
        byte[] original;
        try (InputStream in = getClass().getResourceAsStream("/" + name + ".class")) {
            assertNotNull(in);
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int count;
            while ((count = in.read(buffer)) != -1) bytes.write(buffer, 0, count);
            original = bytes.toByteArray();
        }
        byte[] modified = transformer.transform(null, name, null, null, original);
        assertNotNull(modified);
        List<String> calls = new ArrayList<>();
        new ClassReader(modified).accept(new ClassVisitor(ASM9) {
            @Override public MethodVisitor visitMethod(int flags, String method, String desc, String sig, String[] errors) {
                return new MethodVisitor(ASM9) {
                    @Override public void visitMethodInsn(int op, String owner, String call, String desc, boolean itf) {
                        if (owner.endsWith("/ResourceMonitor") || owner.endsWith("/FrameHooks") ||
                            (owner.equals("com/badlogic/gdx/ApplicationListener") && call.equals("render"))) calls.add(call);
                    }
                };
            }
        }, 0);
        return calls;
    }
}
