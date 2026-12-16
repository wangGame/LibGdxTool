package com.kw.gdx.inspector.agent;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;

import java.lang.instrument.ClassFileTransformer;
import java.security.ProtectionDomain;

import static org.objectweb.asm.Opcodes.*;

/** Observe the original call sites without modifying the game or its framework on disk. */
final class SceneTransformer implements ClassFileTransformer {
    private static final String STAGE = "com/badlogic/gdx/scenes/scene2d/Stage";
    private static final String BACKEND = "com/badlogic/gdx/backends/lwjgl/LwjglApplication";
    private static final String HOOKS = "com/kw/gdx/inspector/agent/FrameHooks";

    @Override public byte[] transform(ClassLoader loader, String name, Class<?> type, ProtectionDomain domain, byte[] bytes) {
        if (!BACKEND.equals(name) && !TraceVisitor.supports(name)) return null;
        try {
            ClassReader reader = new ClassReader(bytes);
            ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
            reader.accept(new ClassVisitor(ASM9, writer) {
                @Override public MethodVisitor visitMethod(int flags, String method, String desc, String sig, String[] errors) {
                    MethodVisitor next = super.visitMethod(flags, method, desc, sig, errors);
                    if (!BACKEND.equals(name) && (flags & ACC_STATIC) == 0)
                        next = new TraceVisitor(next, name, method, desc);
                    if (!"()V".equals(desc) || (flags & ACC_STATIC) != 0) return next;
                    if (STAGE.equals(name) && "draw".equals(method)) {
                        return new MethodVisitor(ASM9, next) {
                            @Override public void visitCode() {
                                super.visitCode();
                                mv.visitVarInsn(ALOAD, 0);
                                mv.visitMethodInsn(INVOKESTATIC, HOOKS, "stage", "(L" + STAGE + ";)V", false);
                            }
                        };
                    }
                    if (!BACKEND.equals(name) || !"mainLoop".equals(method)) return next;
                    return new MethodVisitor(ASM9, next) {
                        @Override public void visitMethodInsn(int op, String owner, String call, String descriptor, boolean itf) {
                            boolean listener = "com/badlogic/gdx/ApplicationListener".equals(owner) && "()V".equals(descriptor);
                            boolean render = listener && "render".equals(call);
                            if (render) mv.visitMethodInsn(INVOKESTATIC, HOOKS, "begin", "()V", false);
                            if (listener && "dispose".equals(call)) mv.visitMethodInsn(INVOKESTATIC, HOOKS, "dispose", "()V", false);
                            super.visitMethodInsn(op, owner, call, descriptor, itf);
                            if (render) mv.visitMethodInsn(INVOKESTATIC, HOOKS, "end", "()V", false);
                        }
                    };
                }
            }, 0);
            return writer.toByteArray();
        } catch (RuntimeException | LinkageError e) {
            System.err.println("[Inspector] Cannot instrument " + name + ": " + e);
            return null;
        }
    }
}
