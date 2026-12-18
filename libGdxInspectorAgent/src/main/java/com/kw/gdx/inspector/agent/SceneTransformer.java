package com.kw.gdx.inspector.agent;

import static org.objectweb.asm.Opcodes.ACC_PRIVATE;
import static org.objectweb.asm.Opcodes.ACC_STATIC;
import static org.objectweb.asm.Opcodes.ACC_SYNTHETIC;
import static org.objectweb.asm.Opcodes.ALOAD;
import static org.objectweb.asm.Opcodes.ASM9;
import static org.objectweb.asm.Opcodes.FRETURN;
import static org.objectweb.asm.Opcodes.F_SAME;
import static org.objectweb.asm.Opcodes.IFEQ;
import static org.objectweb.asm.Opcodes.ILOAD;
import static org.objectweb.asm.Opcodes.INVOKESTATIC;
import static org.objectweb.asm.Opcodes.RETURN;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;

import java.lang.instrument.ClassFileTransformer;
import java.security.ProtectionDomain;

/**
 * Observe the original call sites without modifying the game or its framework on disk.
 */
final class SceneTransformer implements ClassFileTransformer {
    private static final String MANAGER = "com/badlogic/gdx/assets/AssetManager";
    private static final String TEXTURE = "com/badlogic/gdx/graphics/Texture";
    private static final String RESOURCES = "com/kw/gdx/inspector/agent/ResourceMonitor";
    private static final String STAGE = "com/badlogic/gdx/scenes/scene2d/Stage";
    private static final String BACKEND = "com/badlogic/gdx/backends/lwjgl/LwjglApplication";
    private static final String GRAPHICS = "com/badlogic/gdx/backends/lwjgl/LwjglGraphics";
    private static final String INPUT = "com/badlogic/gdx/backends/lwjgl/DefaultLwjglInput";
    private static final String DISPLAY = "org/lwjgl/opengl/Display";
    private static final String HOOKS = "com/kw/gdx/inspector/agent/FrameHooks";

    @Override
    public byte[] transform(ClassLoader loader, String name, Class<?> type, ProtectionDomain domain, byte[] bytes) {
        if (!MANAGER.equals(name) && !TEXTURE.equals(name) && !BACKEND.equals(name) && !GRAPHICS.equals(name) && !INPUT.equals(name) && !TraceVisitor.supports(name))
            return null;
        try {
            ClassReader reader = new ClassReader(bytes);
            ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
            reader.accept(new ClassVisitor(ASM9, writer) {
                private boolean wrapSwap;

                @Override
                public void visitEnd() {
                    if (wrapSwap) {
                        MethodVisitor v = super.visitMethod(ACC_PRIVATE | ACC_STATIC | ACC_SYNTHETIC,
                                "inspectorSwap", "(Z)V", null, null);
                        Label done = new Label();
                        v.visitCode();
                        v.visitMethodInsn(INVOKESTATIC, HOOKS, "swap", "()Z", false);
                        v.visitJumpInsn(IFEQ, done);
                        v.visitVarInsn(ILOAD, 0);
                        v.visitMethodInsn(INVOKESTATIC, DISPLAY, "update", "(Z)V", false);
                        v.visitLabel(done);
                        v.visitFrame(F_SAME, 0, null, 0, null);
                        v.visitInsn(RETURN);
                        v.visitMaxs(0, 0);
                        v.visitEnd();
                    }
                    super.visitEnd();
                }

                @Override
                public MethodVisitor visitMethod(int flags, String method, String desc, String sig, String[] errors) {
                    MethodVisitor next = super.visitMethod(flags, method, desc, sig, errors);
                    boolean manager = MANAGER.equals(name);
                    boolean texture = TEXTURE.equals(name);
                    if ("<init>".equals(method) && (manager || (texture && desc.equals("(IILcom/badlogic/gdx/graphics/TextureData;)V")))) {
                        return new MethodVisitor(ASM9, next) {
                            @Override
                            public void visitInsn(int op) {
                                if (op == RETURN) {
                                    mv.visitVarInsn(ALOAD, 0);
                                    mv.visitMethodInsn(INVOKESTATIC, RESOURCES, manager ? "manager" : "created",
                                            "(L" + name + ";)V", false);
                                }
                                super.visitInsn(op);
                            }
                        };
                    }
                    if (texture && "dispose".equals(method) && "()V".equals(desc)) {
                        return new MethodVisitor(ASM9, next) {
                            @Override
                            public void visitMethodInsn(int op, String owner, String call, String d, boolean itf) {
                                super.visitMethodInsn(op, owner, call, d, itf);
                                if ("delete".equals(call) && "()V".equals(d)) {
                                    mv.visitVarInsn(ALOAD, 0);
                                    mv.visitMethodInsn(INVOKESTATIC, RESOURCES, "deleted", "(L" + TEXTURE + ";)V", false);
                                }
                            }
                        };
                    }
                    if (GRAPHICS.equals(name) && method.equals("getDeltaTime") && desc.equals("()F")) {
                        return new MethodVisitor(ASM9, next) {
                            @Override
                            public void visitInsn(int opcode) {
                                if (opcode == FRETURN)
                                    mv.visitMethodInsn(INVOKESTATIC, HOOKS, "delta", "(F)F", false);
                                super.visitInsn(opcode);
                            }
                        };
                    }
                    if (TraceVisitor.supports(name) && (flags & ACC_STATIC) == 0)
                        next = new TraceVisitor(next, name, method, desc);
                    if (!"()V".equals(desc) || (flags & ACC_STATIC) != 0) return next;
                    if (STAGE.equals(name) && "draw".equals(method)) {
                        return new MethodVisitor(ASM9, next) {
                            @Override
                            public void visitCode() {
                                super.visitCode();
                                mv.visitVarInsn(ALOAD, 0);
                                mv.visitMethodInsn(INVOKESTATIC, HOOKS, "stage", "(L" + STAGE + ";)V", false);
                            }
                        };
                    }
                    if (INPUT.equals(name) && method.equals("processEvents") || STAGE.equals(name) && method.equals("act")) {
                        return new MethodVisitor(ASM9, next) {
                            @Override
                            public void visitMethodInsn(int op, String owner, String call, String d, boolean itf) {
                                if (owner.equals("java/lang/Math") && call.equals("min") && d.equals("(FF)F"))
                                    mv.visitMethodInsn(INVOKESTATIC, HOOKS, "limit", "(F)F", false);
                                if (owner.equals("com/badlogic/gdx/InputEventQueue") && call.equals("drain")
                                        && d.equals("(Lcom/badlogic/gdx/InputProcessor;)V"))
                                    mv.visitMethodInsn(INVOKESTATIC, HOOKS, "input",
                                            "(Lcom/badlogic/gdx/InputProcessor;)Lcom/badlogic/gdx/InputProcessor;", false);
                                super.visitMethodInsn(op, owner, call, d, itf);
                            }
                        };
                    }
                    if (!BACKEND.equals(name) || !"mainLoop".equals(method)) return next;
                    return new MethodVisitor(ASM9, next) {
                        @Override
                        public void visitMethodInsn(int op, String owner, String call, String descriptor, boolean itf) {
                            boolean listener = "com/badlogic/gdx/ApplicationListener".equals(owner) && "()V".equals(descriptor);
                            if (listener && "render".equals(call)) {
                                mv.visitMethodInsn(INVOKESTATIC, HOOKS, "render", "(Lcom/badlogic/gdx/ApplicationListener;)V", false);
                            } else if (DISPLAY.equals(owner) && "update".equals(call) && "(Z)V".equals(descriptor)) {
                                wrapSwap = true;
                                mv.visitMethodInsn(INVOKESTATIC, BACKEND, "inspectorSwap", descriptor, false);
                            } else {
                                if (listener && "dispose".equals(call))
                                    mv.visitMethodInsn(INVOKESTATIC, HOOKS, "dispose", "()V", false);
                                super.visitMethodInsn(op, owner, call, descriptor, itf);
                            }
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
