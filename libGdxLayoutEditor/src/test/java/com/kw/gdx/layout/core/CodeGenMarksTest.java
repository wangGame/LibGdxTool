package com.kw.gdx.layout.core;
import com.kw.gdx.layout.core.CodeGenMarks;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.LayoutDocument.Node;




import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.Assert.*;

/** CodeGenMarks：代码生成标记的读写、切换与持久化到节点 JSON。 */
public class CodeGenMarksTest {

    private static Node node() throws Exception {
        Path dir = Files.createTempDirectory("codegen-marks-test");
        Path file = dir.resolve("t.layout.json");
        String json = "{Version:\"3.10.0.0\",Name:t,Content:{Content:{ctype:GameFileData,"
                + "UsedResources:[],AnimationList:[],Animation:{Duration:0,Speed:1,Timelines:[],ctype:TimelineActionData},"
                + "ObjectData:{Name:Root,ctype:SingleNodeObjectData,Size:{X:100,Y:100},Children:["
                + "{Name:\"btn\",ctype:\"SpriteObjectData\",Size:{X:10,Y:10},Position:{X:0,Y:0}}]}}}}";
        Files.write(file, json.getBytes(StandardCharsets.UTF_8));
        return LayoutDocument.read(file).root.children.get(0);
    }

    @Test
    public void unmarkedByDefault() throws Exception {
        Node n = node();
        assertFalse(CodeGenMarks.marked(n));
        assertFalse(CodeGenMarks.animation(n));
        assertFalse(CodeGenMarks.listener(n));
        assertNull(CodeGenMarks.snapshot(n));
    }

    @Test
    public void toggleAnimationAndListenerIndependently() throws Exception {
        Node n = node();
        assertTrue(CodeGenMarks.toggle(n, null, CodeGenMarks.ANIMATION));
        assertTrue(CodeGenMarks.animation(n));
        assertFalse(CodeGenMarks.listener(n));
        assertTrue(CodeGenMarks.marked(n));

        assertTrue(CodeGenMarks.toggle(n, null, CodeGenMarks.LISTENER));
        assertTrue(CodeGenMarks.animation(n));
        assertTrue(CodeGenMarks.listener(n));

        // 再点一次取消动画，监听仍在
        assertTrue(CodeGenMarks.toggle(n, null, CodeGenMarks.ANIMATION));
        assertFalse(CodeGenMarks.animation(n));
        assertTrue(CodeGenMarks.listener(n));
    }

    @Test
    public void setWritesBothFlagsToNodeJson() throws Exception {
        Node n = node();
        assertTrue(CodeGenMarks.set(n, null, true, true));
        String snapshot = CodeGenMarks.snapshot(n);
        assertNotNull(snapshot);
        assertTrue(snapshot.contains("Animation"));
        assertTrue(snapshot.contains("Listener"));
        assertTrue(snapshot.contains("true"));

        // 重复写相同值不产生变化
        assertFalse(CodeGenMarks.set(n, null, true, true));
        assertTrue(CodeGenMarks.set(n, null, false, false));
        assertFalse(CodeGenMarks.marked(n));
    }

    @Test
    public void readsMarksWrittenIntoNodeJson() throws Exception {
        Path dir = Files.createTempDirectory("codegen-marks-read");
        Path file = dir.resolve("t.layout.json");
        // 标记以 CodeGenMarks 字段持久化在节点 JSON 中
        String json = "{Version:\"3.10.0.0\",Name:t,Content:{Content:{ctype:GameFileData,"
                + "UsedResources:[],AnimationList:[],Animation:{Duration:0,Speed:1,Timelines:[],ctype:TimelineActionData},"
                + "ObjectData:{Name:Root,ctype:SingleNodeObjectData,Size:{X:100,Y:100},Children:["
                + "{Name:\"btn\",ctype:\"SpriteObjectData\",Size:{X:10,Y:10},Position:{X:0,Y:0},"
                + "CodeGenMarks:{Animation:true,Listener:true}}]}}}}";
        Files.write(file, json.getBytes(StandardCharsets.UTF_8));
        Node n = LayoutDocument.read(file).root.children.get(0);
        assertTrue(CodeGenMarks.animation(n));
        assertTrue(CodeGenMarks.listener(n));
        assertTrue(CodeGenMarks.marked(n));
    }
}
