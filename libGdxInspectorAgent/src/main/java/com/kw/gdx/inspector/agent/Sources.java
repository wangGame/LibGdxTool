package com.kw.gdx.inspector.agent;

import com.badlogic.gdx.scenes.scene2d.InputEvent;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.io.IOException;
import java.io.InputStream;

final class Sources {
    // Resolve the override without calling it. ClassValue avoids retaining game class loaders.
    private static final ClassValue<String> callbacks = new ClassValue<String>() {
        @Override
        protected String computeValue(Class<?> type) {
            try {
                Class<?> owner = type.getMethod("clicked", InputEvent.class, float.class, float.class).getDeclaringClass();
                String resource = "/" + owner.getName().replace('.', '/') + ".class";
                try (InputStream in = owner.getResourceAsStream(resource)) {
                    if (in == null) return owner.getName() + ".clicked";
                    String[] file = {owner.getName()};
                    int[] line = {-1};
                    new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
                        @Override
                        public void visitSource(String source, String debug) {
                            if (source != null) file[0] = source;
                        }

                        @Override
                        public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                            if (!name.equals("clicked") || !desc.equals("(Lcom/badlogic/gdx/scenes/scene2d/InputEvent;FF)V"))
                                return null;
                            return new MethodVisitor(Opcodes.ASM9) {
                                @Override
                                public void visitLineNumber(int number, Label start) {
                                    if (line[0] < 0) line[0] = number;
                                }
                            };
                        }
                    }, ClassReader.SKIP_FRAMES);
                    return file[0] + (line[0] < 0 ? "" : ":" + line[0]);
                }
            } catch (IOException | ReflectiveOperationException | RuntimeException |
                     LinkageError ignored) {
                return type.getName() + ".clicked";
            }
        }
    };

    static String caller() {
        String first = null;
        for (StackTraceElement frame : new Throwable().getStackTrace()) {
            String name = frame.getClassName();
            if (name.equals("com.badlogic.gdx.graphics.Texture") || name.equals(ResourceMonitor.class.getName())
                    || name.equals(Sources.class.getName()) || name.equals(TraceLog.class.getName())
                    || name.startsWith(TraceLog.class.getName() + "$") || name.equals("com.badlogic.gdx.scenes.scene2d.Actor"))
                continue;
            String location = frame.getMethodName() + "  (" + (frame.getFileName() == null ? name : frame.getFileName())
                    + (frame.getLineNumber() > 0 ? ":" + frame.getLineNumber() : "") + ")";
            if (first == null) first = location;
            if (!name.startsWith("com.badlogic.gdx.") && !name.startsWith("com.kw.gdx.listener.")) {
                return first.equals(location) ? first : first + "\n    ← " + location;
            }
        }
        return first == null ? "无源码信息" : first;
    }

    static String clicked(Class<?> type) {
        return callbacks.get(type);
    }
}
