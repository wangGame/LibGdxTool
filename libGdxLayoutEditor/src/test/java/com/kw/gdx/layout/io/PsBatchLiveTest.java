package com.kw.gdx.layout.io;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.io.PsBatch;


import org.junit.Test;

import java.nio.file.*;
import java.util.Collections;

import static org.junit.Assert.*;

/**
 * 真实 Photoshop 端到端测试：仅在本机装有 PS 且存在 D:/java/pssd 样本时执行。
 * 用 Assume 优雅跳过，避免在其它环境失败。
 */
public class PsBatchLiveTest {

    @Test
    public void batchSlicesRealPsdWithEffects() throws Exception {
        Path psd = Paths.get("D:/java/pssd/1_2_3_reset.psd");
        org.junit.Assume.assumeTrue("无真实 PSD 样本，跳过", Files.isRegularFile(psd));

        Path psExe;
        try {
            psExe = PsBatch.findPhotoshop();
        } catch (PsBatch.NotFoundException e) {
            org.junit.Assume.assumeNoException("未安装 Photoshop，跳过", e);
            return;
        }

        PsBatch.Result r = PsBatch.run(psExe, Collections.singletonList(psd), 180_000L);
        assertTrue("切图应成功：" + r.log, r.ok);
        assertEquals(1, r.succeeded);
        assertEquals(0, r.failed);
        assertTrue(r.images >= 5);

        Path layout = Paths.get("D:/java/pssd/1_2_3_reset.layout.json");
        assertTrue("应生成布局 JSON", Files.isRegularFile(layout));
        String json = new String(Files.readAllBytes(layout), java.nio.charset.StandardCharsets.UTF_8);
        LayoutDocument doc = LayoutDocument.read(layout);
        assertTrue("应生成节点", doc.root.children.size() > 0);
        // 名字不应是 undefined（历史 bug）
        assertFalse("节点名不应为 undefined", json.contains("\"undefined\""));
    }
}
