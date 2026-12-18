package com.kw.gdx.inspector.agent;

import static org.objectweb.asm.Opcodes.ALOAD;
import static org.objectweb.asm.Opcodes.ASM9;
import static org.objectweb.asm.Opcodes.DUP;
import static org.objectweb.asm.Opcodes.DUP2;
import static org.objectweb.asm.Opcodes.ICONST_0;
import static org.objectweb.asm.Opcodes.ICONST_1;
import static org.objectweb.asm.Opcodes.ILOAD;
import static org.objectweb.asm.Opcodes.INVOKEINTERFACE;
import static org.objectweb.asm.Opcodes.INVOKESTATIC;
import static org.objectweb.asm.Opcodes.IRETURN;
import static org.objectweb.asm.Opcodes.POP;

import org.objectweb.asm.MethodVisitor;

/**
 * All injections preserve the original operand stack and control flow, including early returns.
 */
final class TraceVisitor extends MethodVisitor {
    private static final String BASE = "com/badlogic/gdx/scenes/scene2d/";
    private static final String ACTOR = BASE + "Actor", STAGE = BASE + "Stage";
    private static final String A = "L" + ACTOR + ";", E = "L" + BASE + "Event;";
    private static final String LOG = "com/kw/gdx/inspector/agent/TraceLog";
    private static final String L = "L" + BASE + "EventListener;", ACTION = "L" + BASE + "Action;";
    private static final String INPUT = "L" + BASE + "InputEvent;";
    private final String method, desc;
    private final boolean actor, stage;

    TraceVisitor(MethodVisitor next, String owner, String method, String desc) {
        super(ASM9, next);
        this.method = method;
        this.desc = desc;
        actor = ACTOR.equals(owner);
        stage = STAGE.equals(owner);
    }

    static boolean supports(String name) {
        return ACTOR.equals(name) || STAGE.equals(name) || (BASE + "utils/ClickListener").equals(name)
                || "com/kw/gdx/listener/MClickListener".equals(name);
    }

    private void hook(String name, String signature) {
        mv.visitMethodInsn(INVOKESTATIC, LOG, name, signature, false);
    }

    private void pair() {
        mv.visitVarInsn(ALOAD, 0);
        mv.visitVarInsn(ALOAD, 1);
    }

    @Override
    public void visitCode() {
        super.visitCode();
        if (!actor) return;
        if (method.equals("fire") && desc.equals("(" + E + ")Z")) {
            pair();
            hook("fire", "(" + A + E + ")V");
        } else if (method.equals("notify") && desc.equals("(" + E + "Z)Z")) {
            pair();
            mv.visitVarInsn(ILOAD, 2);
            hook("visit", "(" + A + E + "Z)V");
        } else if (method.equals("clearListeners") && desc.equals("()V")) {
            mv.visitVarInsn(ALOAD, 0);
            hook("clearListeners", "(" + A + ")V");
        }
    }

    @Override
    public void visitInsn(int opcode) {
        if (actor && opcode == IRETURN && desc.equals("(" + L + ")Z")
                && (method.equals("removeListener") || method.equals("removeCaptureListener"))) {
            mv.visitInsn(DUP);
            pair();
            mv.visitInsn(method.equals("removeListener") ? ICONST_0 : ICONST_1);
            hook("removed", "(Z" + A + L + "Z)V");
        }
        super.visitInsn(opcode);
    }

    @Override
    public void visitMethodInsn(int opcode, String owner, String call, String signature, boolean itf) {
        if ((stage || (actor && method.equals("notify"))) && opcode == INVOKEINTERFACE
                && owner.equals(BASE + "EventListener") && call.equals("handle") && signature.equals("(" + E + ")Z")) {
            hook(stage ? "focus" : "dispatch", "(" + L + E + ")Z");
            return;
        }
        if (actor && owner.equals(BASE + "Action") && call.equals("setActor") && signature.equals("(" + A + ")V")
                && (method.equals("act") || method.equals("removeAction") || method.equals("clearActions"))) {
            // Before setActor(null), the action still has its original fields and hasn't returned to its pool.
            mv.visitInsn(DUP2);
            mv.visitInsn(POP);
            mv.visitVarInsn(ALOAD, 0);
            mv.visitLdcInsn(method);
            hook("ended", "(" + ACTION + A + "Ljava/lang/String;)V");
        }
        if (!actor && !stage && method.equals("touchUp") && desc.equals("(" + INPUT + "FFII)V")
                && call.equals("clicked") && signature.equals("(" + INPUT + "FF)V")) {
            pair();
            hook("clicked", "(" + L + INPUT + ")V");
        }
        super.visitMethodInsn(opcode, owner, call, signature, itf);
        // Only observe actual insertions. addCaptureListener also returns true for duplicate registrations.
        if (actor && call.equals("add") && signature.equals("(Ljava/lang/Object;)V")) {
            if (method.equals("addAction") && desc.equals("(" + ACTION + ")V")) {
                pair();
                hook("added", "(" + A + ACTION + ")V");
            } else if ((method.equals("addListener") || method.equals("addCaptureListener")) && desc.equals("(" + L + ")Z")) {
                pair();
                mv.visitInsn(method.equals("addListener") ? ICONST_0 : ICONST_1);
                hook("registered", "(" + A + L + "Z)V");
            }
        }
    }
}
