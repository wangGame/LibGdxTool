package com.kw.gdx.layout.ui;
import com.kw.gdx.layout.asset.AssetIndex;


import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.*;

/** 字体选择器的数据来源：项目内可用 .fnt 的收集、过滤与相对 base 的换算。 */
public class FontChoiceTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();

    @Test public void fontsCollectOnlyValidFntRelativeToBase() throws Exception {
        Path assets = java.nio.file.Files.createDirectories(temp.newFolder("proj").toPath().resolve("assets"));
        AssetIndex index = new AssetIndex(assets);

        // index.files 保存的是相对 root 的路径
        Path regular = Paths.get("cocos/font/regular.fnt");
        Path bold = Paths.get("cocos/font/bold.fnt");
        index.files.add(regular);
        index.files.add(bold);
        index.files.add(Paths.get("cocos/images/bg.png"));
        index.files.add(Paths.get("fonts/outside.fnt"));
        index.invalidFonts.put(bold, "字体缺少贴图");

        Path cocos = index.root.resolve("cocos");
        // base = cocos：文档字体路径相对 cocos，assets 根下的字体换算为 ../
        assertEquals(Arrays.asList("../fonts/outside.fnt", "font/regular.fnt"), index.fonts(cocos));
        // base = assets：路径带上 cocos 前缀
        assertEquals(Arrays.asList("cocos/font/regular.fnt", "fonts/outside.fnt"), index.fonts(index.root));
    }

    @Test public void fontsHandlesNullBaseAndDedupes() throws Exception {
        AssetIndex index = new AssetIndex(Paths.get(".").toAbsolutePath().normalize());
        Path a = Paths.get("font/a.fnt"), b = Paths.get("font/b.fnt");
        index.files.add(a);
        index.files.add(a); // 重复项
        index.files.add(b);
        index.invalidFonts.put(b, "bad");
        assertEquals(Arrays.asList("font/a.fnt"), index.fonts(null));
    }
}
