package com.kw.gdx.layout;

import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.utils.JsonValue;
import com.kw.gdx.layout.LayoutDocument.Node;

import java.util.*;

/** One entry per gesture, including the exact previous JSON fields, even when absent. */
final class History {
    private static final class Entry {
        long before,after;
        Node node;
        Runnable undo,redo;
        boolean insertion;
    }

    private final Deque<Entry> past = new ArrayDeque<>(), future = new ArrayDeque<>();
    private long revision, sequence, saved;

    boolean dirty() { return revision != saved; }
    boolean canUndo() { return !past.isEmpty(); }
    boolean canRedo() { return !future.isEmpty(); }
    void markSaved() { saved = revision; }

    void record(Node node,boolean insertion,Runnable undo,Runnable redo) {
        Entry e = new Entry();
        e.node=node; e.insertion=insertion; e.undo=undo; e.redo=redo;
        if (batch!=null) { batch.add(e); return; }
        e.before=revision;
        e.after=revision=++sequence;
        past.push(e);
        if (past.size()>200) past.removeLast();
        future.clear();
    }

    private List<Entry> batch;

    void together(Node selection, boolean insertion, Runnable action) {
        List<Entry> steps=new ArrayList<>();
        batch=steps;
        try { action.run(); }
        catch (RuntimeException ex) {
            for (int i=steps.size()-1;i>=0;i--) steps.get(i).undo.run();
            throw ex;
        } finally { batch=null; }
        if (!steps.isEmpty()) record(selection,insertion,() -> {
            for (int i=steps.size()-1;i>=0;i--) steps.get(i).undo.run();
        },() -> steps.forEach(e -> e.redo.run()));
    }

    void insert(PreviewScene scene,Node n) {
        Actor actor = scene.actors.get(n);
        Group parent = actor.getParent();
        Map<Node,Actor> subtree=new IdentityHashMap<>();
        Prefab.walk(n,child -> subtree.put(child,scene.actors.get(child)));
        record(n,true,() -> {
            actor.remove();
            scene.doc.detach(n);
            subtree.forEach((child,a) -> { scene.actors.remove(child); scene.nodes.remove(a); });
        },() -> {
            scene.doc.attach(n);
            parent.addActor(actor);
            subtree.forEach((child,a) -> { scene.actors.put(child,a); scene.nodes.put(a,child); });
        });
    }

    void edit(Node n,Actor actor,Pose before,Pose after) {
        Map<String,JsonValue> next=after.changes(n.data,before);
        if (next.isEmpty()) { before.apply(n,actor); return; }
        Map<String,JsonValue> previous=new LinkedHashMap<>();
        for (String key:next.keySet()) previous.put(key,n.data.get(key));
        Runnable redo=() -> apply(n,actor,after,next);
        redo.run();
        record(n,false,() -> apply(n,actor,before,previous),redo);
    }

    private static void apply(Node node,Actor actor,Pose pose,Map<String,JsonValue> fields) {
        fields.forEach((key,value) -> {
            node.data.remove(key);
            if (value!=null) node.data.addChild(key,value);
        });
        pose.apply(node,actor);
    }

    Node step(boolean redo) {
        Entry entry=(redo ? future : past).pop();
        (redo ? entry.redo : entry.undo).run();
        (redo ? past : future).push(entry);
        revision=redo ? entry.after : entry.before;
        return entry.insertion && !redo ? entry.node.parent : entry.node;
    }
}
