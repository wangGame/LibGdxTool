package com.kw.gdx.layout;

import com.badlogic.gdx.*;
import com.badlogic.gdx.backends.lwjgl.*;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.utils.viewport.FitViewport;

import java.nio.file.*;
import java.nio.file.Files;
import java.util.*;

public final class PreviewCheck extends ApplicationAdapter {
    private final Queue<Path> files = new ArrayDeque<>();
    private int count, errors, warnings;
    private Stage stage;
    private Path scratch;
    private Path image;

    public static void main(String[] args) throws Exception {
        AssetIndex index = new AssetIndex(Paths.get(args[0]));
        PreviewCheck test = new PreviewCheck();
        for (Path asset:index.files) {
            if (asset.toString().toLowerCase(Locale.ROOT).endsWith(".png")) {
                test.image=index.root.resolve(asset);
                break;
            }
        }
        for (Path path : index.layouts) test.files.add(index.root.resolve(path));
        if (test.files.isEmpty()) throw new IllegalArgumentException("No layouts found");
        Files.createDirectories(Paths.get("build"));
        test.scratch=Files.createTempDirectory(Paths.get("build").toAbsolutePath(),"layout-check-");
        LwjglApplicationConfiguration.disableAudio = true;
        LwjglApplicationConfiguration config = new LwjglApplicationConfiguration();
        config.width = 270;
        config.height = 480;
        config.forceExit = false;
        config.title = "Layout Studio - preview check";
        new LwjglApplication(test,config);
    }

    @Override public void create() {
        stage = new Stage(new FitViewport(1080,1920));
        try { checkEdits(); }
        catch (Exception e) { errors++; e.printStackTrace(); }
    }

    private void checkEdits() throws Exception {
        Path copy=scratch.resolve("check.json");
        PreviewScene first=new PreviewScene(LayoutDocument.blank(),scratch);
        try {
            first.create();
            LayoutDocument.Node group=first.insert(first.doc.root,null,null,null);
            com.badlogic.gdx.scenes.scene2d.Actor actor=first.actors.get(group);
            History history=new History();
            Pose before=new Pose(group,actor);
            Pose after=new Pose(before);
            after.name="EditedGroup";
            after.w=333; after.h=212;
            after.sx=-1.5f; after.sy=.6f;
            after.x=21; after.y=82;
            after.ax=.25f; after.ay=.75f;
            after.rotation=28;
            after.rgba="AB1122CC";
            history.edit(group,actor,before,after);
            history.step(false);
            history.step(true);
            if (image!=null) first.insert(group,AssetIndex.regions(image).get(0),null,null);
            new LayoutFile(first.doc,scratch).save(copy,false);
        } finally { first.dispose(); }
        PreviewScene second=new PreviewScene(LayoutDocument.read(copy),scratch);
        try {
            second.create();
            stage.addActor(second.root);
            stage.draw();
            LayoutDocument.Node group=second.doc.root.children.get(0);
            Pose p=new Pose(group,second.actors.get(group));
            if (!"EditedGroup".equals(p.name) || p.w!=333 || p.h!=212 || p.x!=21 || p.y!=82 ||
                p.sx!=-1.5f || p.sy!=.6f || p.ax!=.25f || p.ay!=.75f || p.rotation!=28 ||
                !p.rgba.equals("AB1122CC") || !second.warnings.isEmpty() ||
                group.children.size()!=(image==null?0:1))
                throw new IllegalStateException("Saved transform or resources did not round-trip: "+second.warnings);
            System.out.println("Edited layout round-trip OK");
        } finally { stage.clear(); second.dispose(); }
    }
    @Override public void render() {
        if (files.isEmpty()) { Gdx.app.exit(); return; }
        Path file = files.remove();
        PreviewScene preview = null;
        try {
            LayoutDocument doc = LayoutDocument.read(file);
            // Save As into a separate folder and render the copy with the actual game parser.
            Path copy=scratch.resolve("check.json");
            new LayoutFile(doc,file.getParent()).save(copy,true);
            doc=LayoutDocument.read(copy);
            preview = new PreviewScene(doc, scratch);
            preview.create();
            stage.addActor(preview.root);
            stage.draw();
            if (preview.actors.size() != nodes(doc.root)) throw new IllegalStateException("Incomplete scene tree");
            count++;
            if (!preview.warnings.isEmpty()) {
                warnings += preview.warnings.size();
                System.out.println("WARN " + file + " " + preview.warnings);
            }
        } catch (Exception e) {
            errors++;
            System.out.println("FAIL " + file + " " + e);
            if (errors == 1) e.printStackTrace();
        } finally {
            stage.clear();
            if (preview != null) preview.dispose();
        }
    }
    private static int nodes(LayoutDocument.Node node) {
        int count = 1;
        for (LayoutDocument.Node child : node.children) count += nodes(child);
        return count;
    }

    @Override public void dispose() {
        stage.dispose();
        try {
            Files.deleteIfExists(scratch.resolve("check.json"));
            Files.deleteIfExists(scratch);
        } catch (java.io.IOException e) { throw new IllegalStateException(e); }
        System.out.println("Layouts rendered=" + count + " errors=" + errors + " warnings=" + warnings);
        if (errors > 0 || !files.isEmpty()) throw new IllegalStateException("Preview check failed");
    }
}
