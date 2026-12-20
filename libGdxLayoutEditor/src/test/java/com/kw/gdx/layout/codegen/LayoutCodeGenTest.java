package com.kw.gdx.layout.codegen;
import com.kw.gdx.layout.codegen.LayoutCodeGen;
import com.kw.gdx.layout.core.CodeGenMarks;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.LayoutDocument.Node;




import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.Assert.*;

/** LayoutCodeGen：只为标记过的节点生成 findActor；监听标记输出空点击回调，动画标记输出 addAction。 */
public class LayoutCodeGenTest {

    private static LayoutDocument doc(String children) throws Exception {
        Path dir = Files.createTempDirectory("codegen-test");
        Path file = dir.resolve("NewSelectPeople.layout.json");
        String json = "{Version:\"3.10.0.0\",Name:NewSelectPeople,Content:{Content:{ctype:GameFileData,"
                + "UsedResources:[],AnimationList:[],Animation:{Duration:0,Speed:1,Timelines:[],ctype:TimelineActionData},"
                + "ObjectData:{Name:Root,ctype:SingleNodeObjectData,Size:{X:1080,Y:1920}"
                + (children.isEmpty() ? "" : ",Children:[" + children + "]") + "}}}}";
        Files.write(file, json.getBytes(StandardCharsets.UTF_8));
        return LayoutDocument.read(file);
    }

    private static String node(String name, boolean touch) {
        return "{Name:\"" + name + "\",ctype:\"SpriteObjectData\",TouchEnable:" + touch + ","
                + "Size:{X:100,Y:50},Position:{X:0,Y:0},AnchorPoint:{ScaleX:0.5,ScaleY:0.5}}";
    }

    private static void mark(Node n, boolean animation, boolean listener) {
        CodeGenMarks.set(n, null, animation, listener);
    }

    @Test
    public void onlyMarkedNodesAreGenerated() throws Exception {
        LayoutDocument doc = doc(node("btn_close", false) + "," + node("bg", false)
                + "," + node("btn-go", false));
        // 只标记 btn_close（监听）与 btn-go（动画），bg 不标记
        Node close = doc.root.children.get(0), bg = doc.root.children.get(1), go = doc.root.children.get(2);
        mark(close, false, true);
        mark(go, true, false);
        LayoutCodeGen.Options o = LayoutCodeGen.defaults(doc);
        LayoutCodeGen.Result r = LayoutCodeGen.generate(doc, o);

        assertEquals("NewSelectPeopleDialog", o.className);
        assertEquals("cocos/NewSelectPeople.json", o.cocosPath);
        assertEquals(2, r.nodes);
        assertEquals(1, r.clicks);
        assertEquals(0, r.animations); // 标记了动画但没注入表达式 → TODO

        assertTrue(r.full.contains("Actor btn_close = findActor(\"btn_close\");"));
        assertTrue(r.full.contains("Actor btn_go = findActor(\"btn-go\");"));
        assertFalse(r.full.contains("Actor bg = findActor"));       // 未标记节点不输出
        // 非法标识符转下划线
        assertTrue(r.full.contains("Actor btn_go = findActor(\"btn-go\");"));

        // 监听标记：即使 TouchEnable=false 也生成空点击回调
        assertTrue(r.full.contains("btn_close.setTouchable(Touchable.enabled);"));
        assertTrue(r.full.contains("btn_close.addListener(new DmnOrdinaryButtonListener() {"));
        assertTrue(r.full.contains("public void clicked(InputEvent event, float x, float y)"));
        assertTrue(r.full.contains("super.clicked(event, x, y);"));
        assertTrue(r.full.contains("TODO: btn_close 点击事件"));
        assertFalse(r.full.contains("btn_go.addListener"));

        // 动画标记但没配置：输出 TODO 占位
        assertTrue(r.full.contains("TODO: btn-go 动画调用"));
        assertFalse(r.full.contains("btn_go.addAction"));

        assertTrue(r.snippet.contains("Actor btn_close = findActor(\"btn_close\");"));
        assertFalse(r.snippet.contains("package "));
        assertFalse(r.snippet.contains("public class "));
    }

    @Test
    public void listenerIgnoresTouchFlagAndAnimationUsesExpression() throws Exception {
        LayoutDocument doc = doc(node("a", true) + "," + node("b", false));
        Node a = doc.root.children.get(0), b = doc.root.children.get(1);
        mark(a, false, true);   // 监听标记，TouchEnable=true 无所谓
        mark(b, true, false);   // 动画标记
        LayoutCodeGen.Options o = LayoutCodeGen.defaults(doc);
        o.animations.put("b", "Actions.sequence(\n        Actions.alpha(1f, .3f, Interpolation.sineOut))");
        LayoutCodeGen.Result r = LayoutCodeGen.generate(doc, o);

        assertEquals(2, r.nodes);
        assertEquals(1, r.clicks);
        assertEquals(1, r.animations);
        assertTrue(r.full.contains("b.addAction(Actions.sequence("));
        assertTrue(r.full.contains("Actions.alpha(1f, .3f, Interpolation.sineOut)"));
        assertTrue(r.full.contains("import com.badlogic.gdx.scenes.scene2d.actions.Actions;"));
        assertTrue(r.full.contains("import com.badlogic.gdx.math.Interpolation;"));
        assertTrue(r.snippet.contains("、Actions、Interpolation"));
    }

    @Test
    public void bothMarksOnOneNodeProduceBothCalls() throws Exception {
        LayoutDocument doc = doc(node("both", false));
        mark(doc.root.children.get(0), true, true);
        LayoutCodeGen.Options o = LayoutCodeGen.defaults(doc);
        o.animations.put("both", "Actions.moveBy(10f, 0f, .2f, Interpolation.smooth)");
        LayoutCodeGen.Result r = LayoutCodeGen.generate(doc, o);
        assertEquals(1, r.nodes);
        assertEquals(1, r.clicks);
        assertEquals(1, r.animations);
        assertTrue(r.full.contains("both.addListener(new DmnOrdinaryButtonListener()"));
        assertTrue(r.full.contains("both.addAction(Actions.moveBy"));
    }

    @Test
    public void unmarkedLayoutGeneratesEmptySkeletonWithHint() throws Exception {
        LayoutDocument doc = doc(node("bg", false));
        LayoutCodeGen.Result r = LayoutCodeGen.generate(doc, LayoutCodeGen.defaults(doc));
        assertEquals(0, r.nodes);
        assertEquals(0, r.clicks);
        assertTrue(r.full.contains("public class NewSelectPeopleDialog extends DmnBaseDialog"));
        assertFalse(r.full.contains("import com.badlogic.gdx.scenes.scene2d.InputEvent;"));
        assertTrue(r.full.contains("没有标记任何节点"));
        assertFalse(r.full.contains("Actor bg = findActor"));
    }

    @Test
    public void emptyLayoutStillGeneratesValidSkeleton() throws Exception {
        LayoutDocument doc = doc("");
        LayoutCodeGen.Result r = LayoutCodeGen.generate(doc, LayoutCodeGen.defaults(doc));
        assertEquals(0, r.nodes);
        assertEquals(0, r.clicks);
        assertTrue(r.full.contains("public class NewSelectPeopleDialog extends DmnBaseDialog"));
        assertFalse(r.full.contains("import com.badlogic.gdx.scenes.scene2d.InputEvent;"));
        assertTrue(r.full.contains("没有标记任何节点"));
    }

    @Test
    public void respectsCustomOptionsAndDuplicateNames() throws Exception {
        LayoutDocument doc = doc(node("btn", false) + "," + node("btn", false));
        mark(doc.root.children.get(0), false, true);
        mark(doc.root.children.get(1), false, true);
        LayoutCodeGen.Options o = new LayoutCodeGen.Options();
        o.className = "MyDlg";
        o.packageName = "my.game";
        o.cocosPath = "cocos/ui/my.json";
        o.subCocosPath = "cocos/lv/my.json";
        o.baseClass = "BaseDialog";
        o.baseImport = "com.kw.gdx.view.dialog.base.BaseDialog";
        LayoutCodeGen.Result r = LayoutCodeGen.generate(doc, o);

        assertTrue(r.full.contains("package my.game;"));
        assertTrue(r.full.contains("import com.kw.gdx.view.dialog.base.BaseDialog;"));
        assertTrue(r.full.contains("public class MyDlg extends BaseDialog"));
        assertTrue(r.full.contains("subCocosPath = \"cocos/lv/my.json\""));
        assertTrue(r.full.contains("Actor btn = findActor(\"btn\");"));
        assertTrue(r.full.contains("Actor btn2 = findActor(\"btn\");"));
        assertEquals(2, r.nodes);
        assertEquals(2, r.clicks);
    }

    @Test
    public void identifierAndEscapeHandleSpecialCases() {
        assertEquals("btn_go", LayoutCodeGen.identifier("btn-go"));
        assertEquals("节点_1", LayoutCodeGen.identifier("节点 1"));
        assertEquals("_class", LayoutCodeGen.identifier("class"));
        assertEquals("node", LayoutCodeGen.identifier("!!!"));
        assertEquals("a\\\"b\\\\c", LayoutCodeGen.escape("a\"b\\c"));
        assertEquals("NewSelectPeopleDialog", LayoutCodeGen.dialogName("newSelectPeople.layout.json"));
        assertEquals("Layout123ResetDialog", LayoutCodeGen.dialogName("1_2_3_reset"));
    }
}
