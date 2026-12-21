package com.kw.gdx.layout;
import com.kw.gdx.layout.LayoutStudio;
import com.kw.gdx.layout.canvas.Artwork;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.core.LayoutDocument.Node;



import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.badlogic.gdx.utils.JsonValue;

import javax.swing.JCheckBox;

import org.junit.Test;

public class EditorInfoTest {
    @Test
    public void patchToggleReadsCurrentScale9StateInsteadOfAlwaysChecking() {
        LayoutDocument doc = LayoutDocument.blank();
        JCheckBox root = Artwork.patchToggle(doc.root, 80, 50);
        assertFalse("未设置 Scale9Enable 时九宫格开关应保持未勾选", root.isSelected());
        assertTrue(root.getText().contains("80 × 50"));

        Node image = doc.insert(doc.root, "bg", "images/bg.png", "", 0, 0, 80, 50);
        assertFalse("普通图片打开九宫格时不应默认勾选", Artwork.patchToggle(image, 80, 50).isSelected());

        image.data.addChild("Scale9Enable", new JsonValue(true));
        assertTrue("已启用九宫格的节点打开时应为勾选状态", Artwork.patchToggle(image, 80, 50).isSelected());

        image.data.get("Scale9Enable").set(false);
        assertFalse("显式关闭九宫格的节点打开时应为未勾选", Artwork.patchToggle(image, 80, 50).isSelected());
    }

    @Test
    public void selectionInfoSummarizesRootMultiAndNodeGeometry() {
        LayoutDocument doc = LayoutDocument.blank();
        Node group = doc.insert(doc.root, "panel", null, "", 100, 50, 300, 160);
        assertEquals("根节点   1080 × 1920",
                LayoutStudio.selectionInfo(doc.root, doc.root, 1, doc.width, doc.height, null));
        assertEquals("未选中", LayoutStudio.selectionInfo(null, doc.root, 1, doc.width, doc.height, null));
        assertEquals("多选 3 项", LayoutStudio.selectionInfo(group, doc.root, 3, doc.width, doc.height, null));
        assertEquals("普通节点显示类型、名称与位置尺寸", "Group  panel   300 × 160 @ 100, 50",
                LayoutStudio.selectionInfo(group, doc.root, 1, doc.width, doc.height, new float[]{100, 50, 300, 160}));

        Node longName = doc.insert(group, "very_long_name_1234567890", "images/bg.png", "", 12, 24, 80, 50);
        assertEquals("过长的节点名应截断", "Image  very_long_name_12…   80 × 50 @ 12, 24",
                LayoutStudio.selectionInfo(longName, doc.root, 1, doc.width, doc.height, new float[]{12, 24, 80, 50}));
        assertEquals("没有几何信息时只显示类型和名称", "Group  panel",
                LayoutStudio.selectionInfo(group, doc.root, 1, doc.width, doc.height, null));
    }
}
