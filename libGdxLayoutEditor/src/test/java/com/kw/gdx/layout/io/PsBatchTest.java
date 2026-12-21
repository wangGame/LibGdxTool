package com.kw.gdx.layout.io;
import com.kw.gdx.layout.io.PsBatch;


import org.junit.Test;

import java.nio.file.Path;
import java.nio.file.Paths;

import static org.junit.Assert.*;

/** PsBatch 的纯 Java 可验证部分：结果解析、路径编码、脚本资源、PS 定位。 */
public class PsBatchTest {

    @Test
    public void parseSuccessMarker() {
        PsBatch.Result r = PsBatch.parse("OK|3|0|12|12", "BATCH_START\nPSD_OK a.psd\nBATCH_END");
        assertTrue(r.ok);
        assertEquals(3, r.succeeded);
        assertEquals(0, r.failed);
        assertEquals(12, r.images);
        assertEquals(12, r.nodes);
        assertTrue(r.log.contains("PSD_OK"));
    }

    @Test
    public void parseFailureMarker() {
        PsBatch.Result r = PsBatch.parse("ERROR|2|1|8|8", "PSD_FAIL bad.psd :: error");
        assertFalse(r.ok);
        assertEquals(2, r.succeeded);
        assertEquals(1, r.failed);
    }

    @Test
    public void parseMalformedMarkerIsSafe() {
        PsBatch.Result r = PsBatch.parse("OK", null);
        assertTrue(r.ok);
        assertEquals(0, r.succeeded);
        assertEquals("", r.log);
    }

    @Test
    public void encodePathHandlesChineseAndSpaces() {
        String encoded = PsBatch.encodePath(Paths.get("D:/java/pssd/9_4_1_draw（进游戏教程）.psd"));
        assertTrue("应编码为非 ASCII", encoded.matches("\\p{ASCII}+"));
        assertTrue("盘符与目录结构应保留", encoded.contains("D:/java/pssd/"));
        assertFalse("不应有原始中文", encoded.contains("进游戏教程"));
    }

    @Test
    public void scriptIsPackagedAsResource() {
        byte[] script = PsBatch.readScriptBytes();
        assertNotNull("jsx 必须能从 classpath 或 tools 目录读到", script);
        String text = new String(script, java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(text.contains("psd_batch_config.txt"));
        assertTrue("必须含效果烘焙的关键命令", text.contains("mergeVisible"));
        assertTrue("必须写完成标记", text.contains("writeDone"));
    }

    @Test
    public void findPhotoshopOrReportMissing() {
        try {
            Path ps = PsBatch.findPhotoshop();
            assertNotNull(ps);
            assertTrue(ps.getFileName().toString().equalsIgnoreCase("Photoshop.exe"));
            System.out.println("Found Photoshop: " + ps);
        } catch (PsBatch.NotFoundException expected) {
            assertNotNull(expected.getMessage());
            assertTrue(expected.getMessage().contains("LAYOUT_STUDIO_PS"));
        }
    }

    @Test
    public void lnkTargetParsingFromNone() {
        // 传入不存在的快捷方式应安全返回 null，不抛异常
        assertNull(PsBatch.readLnkTarget(Paths.get("Z:/not-exists/Photoshop.lnk")));
    }
}
