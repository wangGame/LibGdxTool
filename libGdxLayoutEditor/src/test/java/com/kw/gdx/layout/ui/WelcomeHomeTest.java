package com.kw.gdx.layout.ui;
import com.kw.gdx.layout.LayoutStudio;
import com.kw.gdx.layout.ui.Style;
import com.kw.gdx.layout.ui.WelcomePanel;
import com.kw.gdx.layout.util.RecentProjects;


import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.awt.event.MouseEvent;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import javax.swing.SwingUtilities;

/** 启动首页：最近项目记录、首页展示与打开 / 提示 / 移除，以及创建项目的目录校验。 */
public class WelcomeHomeTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();

    private static void click(java.awt.Component target, int x, int y) {
        target.dispatchEvent(new MouseEvent(target, MouseEvent.MOUSE_CLICKED, System.currentTimeMillis(),
                0, x, y, 1, false, MouseEvent.BUTTON1));
    }

    @Test
    public void recentProjectsPersistOrderLimitAndRemoval() throws Exception {
        Path home = temp.getRoot().toPath();
        Path store = home.resolve("cfg/recent.json");
        RecentProjects recent = new RecentProjects(store);
        assertTrue("首次启动没有最近项目", recent.entries().isEmpty());
        assertFalse(Files.exists(store));

        Path alpha = Files.createDirectories(home.resolve("projects/alpha"));
        Path beta = Files.createDirectories(home.resolve("projects/beta"));
        recent.record(alpha);
        Thread.sleep(3);
        recent.record(beta);
        assertEquals(2, recent.entries().size());
        assertEquals("beta", recent.entries().get(0).name);
        assertEquals(beta.toAbsolutePath().normalize(), recent.entries().get(0).directory);
        assertEquals("alpha", recent.entries().get(1).name);
        assertTrue("记录应写到磁盘", Files.isRegularFile(store));

        RecentProjects reloaded = new RecentProjects(store);
        assertEquals(2, reloaded.entries().size());
        assertEquals("beta", reloaded.entries().get(0).name);
        assertEquals("alpha", reloaded.entries().get(1).name);
        reloaded.record(alpha);
        assertEquals("重复打开同一目录应移到最前而不是重复记录", 2, reloaded.entries().size());
        assertEquals("alpha", reloaded.entries().get(0).name);
        assertTrue(reloaded.entries().get(0).openedAt >= reloaded.entries().get(1).openedAt);

        for (int i = 0; i < RecentProjects.LIMIT + 3; i++)
            reloaded.record(Files.createDirectories(home.resolve("bulk/p" + i)));
        assertEquals(RecentProjects.LIMIT, reloaded.entries().size());
        assertEquals("p" + (RecentProjects.LIMIT + 2), reloaded.entries().get(0).name);
        assertEquals("p3", reloaded.entries().get(reloaded.entries().size() - 1).name);

        Path newest = reloaded.entries().get(0).directory;
        assertTrue(reloaded.remove(newest));
        assertFalse(reloaded.remove(newest));
        assertEquals(RecentProjects.LIMIT - 1, new RecentProjects(store).entries().size());

        Files.write(store, "{broken".getBytes(StandardCharsets.UTF_8));
        RecentProjects broken = new RecentProjects(store);
        assertTrue("记录损坏时按空列表处理", broken.entries().isEmpty());
        broken.record(alpha);
        assertEquals(1, new RecentProjects(store).entries().size());
    }

    @Test
    public void missingDirectoriesAreStillListedButFlagged() throws Exception {
        Path home = temp.getRoot().toPath();
        Path gone = Files.createDirectories(home.resolve("gone"));
        RecentProjects recent = new RecentProjects(home.resolve("recent.json"));
        recent.record(gone);
        assertTrue(recent.entries().get(0).exists());
        Files.delete(gone);
        assertFalse(new RecentProjects(home.resolve("recent.json")).entries().get(0).exists());
    }

    @Test
    public void recentTimeLabels() {
        ZoneId zone = ZoneId.of("Asia/Shanghai");
        ZonedDateTime now = ZonedDateTime.of(2026, 12, 20, 15, 30, 0, 0, zone);
        long n = now.toInstant().toEpochMilli();
        assertEquals("刚刚", RecentProjects.when(n - 20_000L, n, zone));
        assertEquals("5 分钟前", RecentProjects.when(n - 5 * 60_000L, n, zone));
        assertEquals("今天 09:05", RecentProjects.when(now.withHour(9).withMinute(5).toInstant().toEpochMilli(), n, zone));
        assertEquals("昨天 23:10", RecentProjects.when(
                now.minusDays(1).withHour(23).withMinute(10).toInstant().toEpochMilli(), n, zone));
        assertEquals("12月18日", RecentProjects.when(
                now.minusDays(2).withHour(8).withMinute(0).toInstant().toEpochMilli(), n, zone));
        assertEquals("2025年12月31日", RecentProjects.when(
                ZonedDateTime.of(2025, 12, 31, 8, 0, 0, 0, zone).toInstant().toEpochMilli(), n, zone));
    }

    @Test
    public void welcomePanelShowsRecentsOpensOnClickAndHandlesMissingAndEmpty() throws Exception {
        Path home = temp.getRoot().toPath();
        Path alpha = Files.createDirectories(home.resolve("projects/alpha"));
        Path beta = Files.createDirectories(home.resolve("projects/beta"));
        Path gone = Files.createDirectories(home.resolve("projects/gone"));
        RecentProjects recent = new RecentProjects(home.resolve("recent.json"));
        recent.record(alpha);
        recent.record(beta);
        recent.record(gone);
        Files.delete(gone);

        List<Path> opened = Collections.synchronizedList(new ArrayList<>());
        AtomicInteger creates = new AtomicInteger(), opens = new AtomicInteger();
        SwingUtilities.invokeAndWait(() -> {
            WelcomePanel panel = new WelcomePanel(recent, creates::incrementAndGet, opens::incrementAndGet, opened::add);
            panel.setSize(900, 620);
            panel.doLayout();
            assertEquals(3, panel.list.getModel().getSize());
            assertEquals("gone", panel.list.getModel().getElementAt(0).name);
            assertEquals("beta", panel.list.getModel().getElementAt(1).name);
            assertEquals("alpha", panel.list.getModel().getElementAt(2).name);
            assertEquals("3 个项目", panel.count.getText());
            assertTrue("有最近项目时显示列表", panel.scroller.isVisible());
            assertFalse("有最近项目时隐藏空状态", panel.emptyBox.isVisible());

            panel.create.doClick();
            panel.open.doClick();
            assertEquals(1, creates.get());
            assertEquals(1, opens.get());

            panel.list.setSize(700, 68 * 3);
            panel.list.doLayout();
            // 目录已不存在的条目：点击只提示，不触发打开
            click(panel.list, 30, 20);
            assertTrue("缺失目录不应触发打开", opened.isEmpty());
            assertTrue("首页提示目录不存在", panel.hint.getText().contains("项目目录不存在"));
            assertEquals(Style.GOLD, panel.hint.getForeground());
            // 点击第二条（beta）打开项目
            click(panel.list, 30, 68 + 20);
            assertEquals(Collections.singletonList(beta), opened);
            assertTrue(panel.hint.getText().contains("正在打开"));
            assertEquals(Style.DIM, panel.hint.getForeground());

            // 移除记录后刷新：列表变短；清空后显示空状态
            recent.remove(gone);
            recent.remove(alpha);
            panel.refresh();
            assertEquals(1, panel.list.getModel().getSize());
            assertEquals("beta", panel.list.getModel().getElementAt(0).name);
            assertEquals("1 个项目", panel.count.getText());
            recent.remove(beta);
            panel.refresh();
            assertEquals(0, panel.list.getModel().getSize());
            assertEquals("", panel.count.getText());
            assertFalse("没有最近项目时隐藏列表", panel.scroller.isVisible());
            assertTrue("没有最近项目时显示空状态", panel.emptyBox.isVisible());
            panel.message("", false);
            assertEquals(" ", panel.hint.getText());
            panel.doLayout();
        });
        assertTrue("移除应写回磁盘", new RecentProjects(home.resolve("recent.json")).entries().isEmpty());
    }

    @Test
    public void projectDestinationValidatesNameAndLocation() throws Exception {
        Path home = temp.getRoot().toPath();
        Path created = LayoutStudio.projectDestination(home.toString(), "  新项目  ");
        assertEquals(home.toAbsolutePath().normalize().resolve("新项目"), created);
        for (String bad : new String[]{"", "  ", ".", "..", "a/b", "a\\b", "a:b", "名字.", "a*b", "a?b", "a\"b", "a<b", "a>b", "a|b"}) {
            try {
                LayoutStudio.projectDestination(home.toString(), bad);
                fail("应拒绝项目名称: " + bad);
            } catch (IllegalArgumentException expected) {
                assertNotNull(expected.getMessage());
            }
        }
        try {
            LayoutStudio.projectDestination("  ", "ok");
            fail("应要求存放位置");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("存放位置"));
        }
        Path file = Files.write(home.resolve("plain.txt"), new byte[]{1});
        try {
            LayoutStudio.projectDestination(file.toString(), "ok");
            fail("存放位置是文件时应拒绝");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("不是目录"));
        }
    }

    @Test
    public void prepareProjectFolderCreatesOnlyEmptyDirectories() throws Exception {
        Path home = temp.getRoot().toPath();
        Path fresh = home.resolve("fresh-project");
        LayoutStudio.prepareProjectFolder(fresh);
        assertTrue(Files.isDirectory(fresh));

        Path empty = Files.createDirectories(home.resolve("empty-project"));
        LayoutStudio.prepareProjectFolder(empty);
        assertTrue(Files.isDirectory(empty));

        Path used = Files.createDirectories(home.resolve("used-project"));
        Files.write(used.resolve("keep.json"), "{}".getBytes(StandardCharsets.UTF_8));
        try {
            LayoutStudio.prepareProjectFolder(used);
            fail("非空目录不能作为新项目目录");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("不为空"));
        }

        Path file = Files.write(home.resolve("taken"), new byte[]{1});
        try {
            LayoutStudio.prepareProjectFolder(file);
            fail("同名文件应被拒绝");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("同名文件"));
        }
        assertTrue(Files.isRegularFile(file));
    }
}
