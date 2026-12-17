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
    private Path image,font,alternate;

    public static void main(String[] args) throws Exception {
        Thread.setDefaultUncaughtExceptionHandler((thread,ex) -> {
            ex.printStackTrace();
            System.exit(1);
        });
        AssetIndex index = new AssetIndex(Paths.get(args[0]));
        PreviewCheck test = new PreviewCheck();
        for (Path asset:index.files) {
            if (asset.toString().toLowerCase(Locale.ROOT).endsWith(".png")) {
                test.image=index.root.resolve(asset);
                break;
            }
        }
        for (Path asset:index.files) {
            if (!index.invalidFonts.containsKey(asset) && asset.toString().toLowerCase(Locale.ROOT).endsWith(".fnt")) {
                if(test.font==null) test.font=index.root.resolve(asset);
                else { test.alternate=index.root.resolve(asset); break; }
            }
        }
        System.out.println("Unavailable font files="+index.invalidFonts.size()+"  Test fonts="+test.font+"  "+test.alternate);
        for (Path path : index.layouts) test.files.add(index.root.resolve(path));
        if (test.files.isEmpty()) throw new IllegalArgumentException("No layouts found");
        Path current=test.files.element();
        List<Path> others=new ArrayList<>(test.files);
        others.remove(current);
        AuditReport audit=new AuditReport(index.projectRoot(),current.getParent(),
            LayoutDocument.read(current).json.toJson(com.badlogic.gdx.utils.JsonWriter.OutputType.json),
            "",Collections.emptyMap(),others);
        System.out.println("Java files="+audit.sources.files+" referenced names="+audit.sources.hits.size()
            +" resource findings="+(audit.audit.issues.size()+audit.resources.size()));
        for(String issue:audit.audit.issues) System.out.println("AUDIT "+current+" "+issue);
        for(String issue:audit.resources) System.out.println("AUDIT "+issue);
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
            if(image!=null) {
                LayoutDocument.Node picture=first.insert(group,AssetIndex.regions(image).get(0),null,null);
                com.badlogic.gdx.graphics.g2d.TextureRegion region=first.imageRegion(picture);
                Artwork.patch(true,region.getRegionWidth(),region.getRegionHeight(),0,0,0,0)
                    .forEach((key,value) -> picture.data.addChild(key,value));
                if(font!=null) {
                    LayoutDocument.Node text=first.insert(group,AssetIndex.regions(font).get(0),null,null);
                    if(alternate!=null) {
                        Artwork.replaceFont(first,history,text,alternate);
                        history.step(false);
                        history.step(true);
                    }
                    Arrange pair=new Arrange(first,Arrays.asList(picture,text));
                    pair.align(history,1);
                    pair.group(history);
                    history.step(false);
                    history.step(true);
                }
            }
            new LayoutFile(first.doc,scratch).save(copy,false);
        } finally { first.dispose(); }
        Board board=new Board(node -> {},error -> { throw new IllegalStateException(error); },zoom -> {});
        board.create();
        try {
            board.open(LayoutDocument.read(copy),scratch,() -> {});
            board.render();
            String original=board.scene.doc.json.toString();
            for(DeviceFrame.Mode mode:DeviceFrame.Mode.values()) {
                board.device=new DeviceFrame(1080,2400,mode);
                board.fit();
                board.render();
                if(Gdx.gl.glGetError()!=0 || !original.equals(board.scene.doc.json.toString()))
                    throw new IllegalStateException("Device preview failed "+mode);
            }
        } finally {
            board.dispose();
            Gdx.input.setInputProcessor(null);
            stage.getViewport().apply();
        }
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
            if(image!=null) {
                LayoutDocument.Node inner=font==null?group:group.children.get(0);
                com.badlogic.gdx.scenes.scene2d.ui.Image pic=(com.badlogic.gdx.scenes.scene2d.ui.Image)second.actors.get(inner.children.get(0));
                if(!(pic.getDrawable() instanceof com.badlogic.gdx.scenes.scene2d.utils.NinePatchDrawable))
                    throw new IllegalStateException("Missing nine patch");
                if(font!=null) {
                    LayoutDocument.Node label=inner.children.get(1);
                    if(!(second.actors.get(label) instanceof com.badlogic.gdx.scenes.scene2d.ui.Label)
                        || !scratch.resolve(label.resource()).normalize().equals(alternate==null?font:alternate))
                        throw new IllegalStateException("Missing bitmap font");
                }
            }
            System.out.println("Edited layout round-trip OK");
            Path prefab=scratch.resolve("card.prefab");
            try {
                Prefab.save(group,scratch,prefab,false);
                LayoutDocument.Node clone=second.instantiate(prefab,second.doc.root);
                History edits=new History();
                edits.insert(second,clone);
                int size=second.actors.size();
                edits.step(false);
                if(second.actors.size()*2-1!=size || second.doc.root.children.size()!=1)
                    throw new IllegalStateException("Prefab undo left detached nodes");
                edits.step(true);
                stage.draw();
                if(!"EditedGroup_2".equals(clone.name) || second.actors.size()!=size ||
                    !second.warnings.isEmpty() || clone.children.size()!=group.children.size())
                    throw new IllegalStateException("Prefab round trip failed "+second.warnings);
            } finally { Files.deleteIfExists(prefab); }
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
