package com.kw.gdx.layout;
import com.kw.gdx.layout.core.LayoutAnim.Mode;
import com.kw.gdx.layout.edit.LayerOrder.Move;

import com.kw.gdx.layout.PreviewCheck;
import com.kw.gdx.layout.asset.AssetIndex;
import com.kw.gdx.layout.asset.AtlasExport;
import com.kw.gdx.layout.canvas.Artwork;
import com.kw.gdx.layout.canvas.Board;
import com.kw.gdx.layout.canvas.DeviceFrame;
import com.kw.gdx.layout.canvas.PreviewScene;
import com.kw.gdx.layout.core.History;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.LayoutDocument.Node;
import com.kw.gdx.layout.core.LayoutFile;
import com.kw.gdx.layout.core.Pose;
import com.kw.gdx.layout.core.Prefab;
import com.kw.gdx.layout.edit.Arrange;
import com.kw.gdx.layout.edit.LayerOrder;
import com.kw.gdx.layout.ui.AuditReport;
import com.kw.gdx.layout.ui.LayoutBrowser;
import com.kw.gdx.layout.ui.RuntimeDiff;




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
    private final List<Path> copies=new ArrayList<>();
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
        AuditReport audit=new AuditReport(index.projectRoot(),LayoutDocument.read(current).resourceBase(),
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

    private void checkAtlas(PreviewScene scene) throws Exception {
        Path output=scratch.resolve("packed");
        String before=scene.doc.json.toString();
        try {
            byte[] copy=new LayoutFile(scene.doc,scratch).encode(output);
            if(AtlasExport.write(copy,output,"ui.json")!=1 || !before.equals(scene.doc.json.toString()))
                throw new IllegalStateException("Packing mutated source");
            PreviewScene packed=new PreviewScene(LayoutDocument.read(output.resolve("ui.json")),output);
            try {
                packed.create();
                stage.addActor(packed.root);
                stage.draw();
                if(!packed.warnings.isEmpty()) throw new IllegalStateException("Packed layout failed "+packed.warnings);
                Prefab.walk(packed.doc.root,n -> {
                    if("NinePatch".equals(n.kind())) {
                        if(!"images.atlas".equals(n.data.get("FileData").getString("Plist")))
                            throw new IllegalStateException("Missing packed reference");
                        Artwork.originalSize(packed,new History(),n);
                    }
                });
            } finally { stage.clear(); packed.dispose(); }
        } finally {
            Files.deleteIfExists(output.resolve("images_1.png"));
            Files.deleteIfExists(output.resolve("images.atlas"));
            Files.deleteIfExists(output.resolve("ui.json"));
            Files.deleteIfExists(output);
        }
    }

    private void checkEdits() throws Exception {
        Path copy=scratch.resolve("check.json");
        Path blank=scratch.resolve("blank.json");
        LayoutBrowser.createScene(blank,800,600);
        PreviewScene empty=new PreviewScene(LayoutDocument.read(blank),scratch);
        try {
            empty.create();
            if(empty.root.getWidth()!=800 || empty.root.getHeight()!=600)
                throw new IllegalStateException("Blank scene size lost");
        } finally { empty.dispose(); Files.deleteIfExists(blank); }
        float textWidth=0,textHeight=0;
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
                Pose orig=new Pose(picture,first.actors.get(picture));
                Pose resized=new Pose(orig);
                resized.w+=31;
                resized.sx=2;
                history.edit(picture,first.actors.get(picture),orig,resized);
                Artwork.originalSize(first,history,picture);
                Pose restored=new Pose(picture,first.actors.get(picture));
                if(restored.w!=region.getRegionWidth() || restored.sx!=1 ||
                    restored.x+restored.ax*restored.w!=resized.x+resized.ax*resized.w)
                    throw new IllegalStateException("Original size lost pivot");
                history.step(false);
                history.step(false);
                Artwork.patch(true,region.getRegionWidth(),region.getRegionHeight(),0,0,0,0)
                    .forEach((key,value) -> picture.data.addChild(key,value));
                if(font!=null) {
                    LayoutDocument.Node text=first.insert(group,AssetIndex.regions(font).get(0),null,null);
                    if(alternate!=null) {
                        Artwork.replaceFont(first,history,text,alternate);
                        history.step(false);
                        history.step(true);
                    }
                    com.badlogic.gdx.scenes.scene2d.Actor labelActor=first.actors.get(text);
                    Pose base=new Pose(text,labelActor),scaled=new Pose(base);
                    scaled.sx=2;
                    scaled.scaleFrom(base,true,false);
                    textWidth=base.w*2;
                    textHeight=base.h*2;
                    if(scaled.w!=textWidth || scaled.h!=textHeight || scaled.sy!=2 ||
                        scaled.point(base.ax,base.ay).dst(base.point(base.ax,base.ay))>.001f)
                        throw new IllegalStateException("Linked font scaling lost bounds or anchor");
                    history.edit(text,labelActor,base,scaled);
                    Pose independent=new Pose(scaled);
                    independent.sy=3;
                    independent.scaleFrom(scaled,false,true);
                    if(independent.w!=textWidth || independent.h!=base.h*3)
                        throw new IllegalStateException("Independent font scaling changed wrong dimensions");
                    history.step(false);
                    history.step(true);
                    int count=history.delete(first,text,new LinkedHashSet<>(Arrays.asList(picture,text)));
                    if(count!=2 || !group.children.isEmpty()) throw new IllegalStateException("Delete failed");
                    history.step(false);
                    if(first.actors.get(text)!=labelActor || first.actors.get(picture)==null)
                        throw new IllegalStateException("Deleted text/image was not restored");
                    Arrange pair=new Arrange(first,Arrays.asList(picture,text));
                    pair.align(history,1);
                    pair.group(history);
                    history.step(false);
                    history.step(true);
                }
            }
            if(image!=null) checkAtlas(first);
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
                    Pose restoredFont=new Pose(label,second.actors.get(label));
                    if(restoredFont.sx!=2 || restoredFont.sy!=2 || restoredFont.w!=textWidth || restoredFont.h!=textHeight)
                        throw new IllegalStateException("Saved font bounds or scale changed on reload");
                    if(!(second.actors.get(label) instanceof com.badlogic.gdx.scenes.scene2d.ui.Label)
                        || !scratch.resolve(label.resource()).normalize().equals(alternate==null?font:alternate))
                        throw new IllegalStateException("Missing bitmap font");
                }
            }
            System.out.println("Edited layout round-trip OK");
            com.kw.gdx.inspector.protocol.Snapshot sample=new com.kw.gdx.inspector.protocol.Snapshot();
            sample.selected=1;
            sample.transform.x=112;
            sample.transform.y=-70;
            RuntimeDiff diff=new RuntimeDiff(group,second.actors.get(group),sample);
            History sync=new History();
            sync.edit(group,second.actors.get(group),diff.before,
                diff.pull(EnumSet.of(com.kw.gdx.inspector.protocol.Edit.Field.X)));
            Path synced=scratch.resolve("synced.json");
            try {
                new LayoutFile(second.doc,scratch).save(synced,false);
                PreviewScene reload=new PreviewScene(LayoutDocument.read(synced),scratch);
                try {
                    reload.create();
                    LayoutDocument.Node syncedGroup=reload.doc.root.children.get(0);
                    Pose pose=new Pose(syncedGroup,reload.actors.get(syncedGroup));
                    if(pose.x!=112 || pose.y!=p.y || pose.rotation!=p.rotation)
                        throw new IllegalStateException("Selective runtime sync did not round-trip");
                } finally { reload.dispose(); }
            } finally { Files.deleteIfExists(synced); }
            sync.step(false);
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
                clone.data.get("ZOrder").set(10,null);
                LayerOrder.move(second,edits,clone,Collections.singleton(clone),LayerOrder.Move.BACK,-1);
                Path layers=scratch.resolve("layers.json");
                try {
                    new LayoutFile(second.doc,scratch).save(layers,false);
                    PreviewScene reopened=new PreviewScene(LayoutDocument.read(layers),scratch);
                    try {
                        reopened.create();
                        if(!clone.name.equals(reopened.root.getChild(0).getName()) ||
                            !group.name.equals(reopened.root.getChild(1).getName()))
                            throw new IllegalStateException("Saved draw order changed on reload");
                    } finally { reopened.dispose(); }
                } finally { Files.deleteIfExists(layers); }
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
            Path copy=scratch.resolve("preview-"+copies.size()+".json");
            copies.add(copy);
            new LayoutFile(doc,doc.resourceBase()).save(copy,false);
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
            for(Path copy:copies) Files.deleteIfExists(copy);
            Files.deleteIfExists(scratch.resolve("check.json"));
            Files.deleteIfExists(scratch);
        } catch (java.io.IOException e) { throw new IllegalStateException(e); }
        System.out.println("Layouts rendered=" + count + " errors=" + errors + " warnings=" + warnings);
        if (errors > 0 || !files.isEmpty()) throw new IllegalStateException("Preview check failed");
    }
}
