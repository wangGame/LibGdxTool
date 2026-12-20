package com.kw.gdx.layout.asset;
import com.kw.gdx.layout.asset.AssetFolders;
import com.kw.gdx.layout.asset.AssetIndex;
import com.kw.gdx.layout.asset.ImageImport;
import com.kw.gdx.layout.asset.ResourceTree;


import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import javax.imageio.ImageIO;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.TreePath;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/** 资源文件夹：在项目内新建（子）文件夹、空文件夹登记进索引与目录树、图片拖入文件夹、仅允许删除空文件夹。 */
public class AssetFolderTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();

    private static Path image(Path file, int w, int h, Color color) throws Exception {
        Files.createDirectories(file.getParent());
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setColor(color);
        g.fillRect(0, 0, w, h);
        g.dispose();
        ImageIO.write(img, "png", file.toFile());
        return file;
    }

    private static String error(Runnable action) {
        try {
            action.run();
            fail("应当拒绝该操作");
            return null;
        } catch (IllegalArgumentException ex) {
            return ex.getMessage();
        }
    }

    @Test
    public void createsNestedFoldersAndKeepsEmptyFoldersInIndexAndTree() throws Exception {
        Path root = Files.createDirectories(temp.newFolder("proj").toPath().resolve("assets"));
        AssetIndex index = new AssetIndex(root);
        assertTrue(index.folders.isEmpty());
        assertEquals("新建文件夹", AssetFolders.suggest(index, root));

        Path home = AssetFolders.create(index, root, " 首页 ");
        assertEquals(root.resolve("首页"), home);
        assertTrue(Files.isDirectory(home));
        assertTrue(index.folders.contains(Path.of("首页")));
        assertEquals("已有文件夹不占用默认名", "新建文件夹", AssetFolders.suggest(index, root));
        AssetFolders.create(index, root, "新建文件夹");
        assertEquals("默认名被占用后自动编号", "新建文件夹 2", AssetFolders.suggest(index, root));

        // 在已选中的文件夹内继续建子文件夹
        Path battle = AssetFolders.create(index, home, "battle");
        assertEquals(root.resolve("首页").resolve("battle"), battle);
        assertTrue(Files.isDirectory(battle));
        assertTrue(index.folders.contains(Path.of("首页")));
        assertTrue(index.folders.contains(root.relativize(battle)));

        assertTrue(error(() -> AssetFolders.create(index, root, "首页")).contains("文件夹已存在"));
        assertTrue(error(() -> AssetFolders.create(index, home, "battle")).contains("文件夹已存在"));

        // 同名文件不能被当作文件夹覆盖
        Files.writeString(root.resolve("readme.txt"), "x");
        assertTrue(error(() -> AssetFolders.create(index, root, "readme.txt")).contains("同名文件已存在"));

        // 非法名称逐个拒绝
        for (String bad : Arrays.asList("", "   ", ".", "..", "a/b", "a\\b", "a:b", "bad*", "bad?", "bad.", "CON", "lpt1.txt")) {
            String message = error(() -> AssetFolders.create(index, root, bad));
            assertNotNull("应拒绝名称 [" + bad + "]", message);
            assertFalse(message.isEmpty());
        }
        // 名称前后空格自动去掉；未指定上级目录时建在资源根目录
        assertEquals(root.resolve("trimmed"), AssetFolders.create(index, root, "  trimmed  "));
        assertEquals(root.resolve("根目录下"), AssetFolders.create(index, null, "根目录下"));

        // 上级目录不在项目内 / 不是目录 / 未打开项目
        Path outside = Files.createDirectories(temp.newFolder("outside").toPath());
        assertTrue(error(() -> AssetFolders.create(index, outside, "x")).contains("项目资源目录"));
        assertTrue(error(() -> AssetFolders.create(index, root.resolve("readme.txt"), "x")).contains("目标目录不存在"));
        assertTrue(error(() -> AssetFolders.create(null, root, "x")).contains("项目"));

        // 重新扫描项目后空文件夹仍然保留并进入目录树
        AssetIndex reopened = new AssetIndex(root);
        assertTrue("空文件夹应随项目重新扫描保留", reopened.folders.contains(Path.of("首页")));
        assertTrue(reopened.folders.contains(root.relativize(battle)));

        List<Object> picked = new ArrayList<>();
        ResourceTree nav = new ResourceTree(picked::add);
        nav.open(reopened.files, reopened.folders);
        TreePath homePath = findPath(nav.tree, Path.of("首页"));
        assertNotNull("空文件夹应显示在目录树中", homePath);
        nav.tree.expandPath(homePath);
        TreePath battlePath = findPath(nav.tree, root.relativize(battle));
        assertNotNull("空子文件夹应显示在目录树中", battlePath);
        nav.tree.setSelectionPath(battlePath);
        assertEquals(root.relativize(battle), picked.get(picked.size() - 1));

        // 刷新目录树时新文件夹出现且保留原选中
        Path page = Path.of("page2");
        List<Path> folders = new ArrayList<>(reopened.folders);
        folders.add(page);
        nav.reload(new ArrayList<>(reopened.files), folders);
        assertEquals("刷新后应保留原文件夹选中", root.relativize(battle), picked.get(picked.size() - 1));
        assertNotNull("刷新后应新增空文件夹节点", findPath(nav.tree, page));
    }

    @Test
    public void importsImagesIntoCreatedFolderAndDeletesOnlyEmptyFolders() throws Exception {
        Path root = Files.createDirectories(temp.newFolder("proj").toPath().resolve("assets"));
        AssetIndex index = new AssetIndex(root);
        Path home = AssetFolders.create(index, root, "pages");
        Path page = AssetFolders.create(index, home, "home");
        Path outside = temp.newFolder("downloads").toPath();
        Path a = image(outside.resolve("bg.png"), 6, 4, Color.RED);
        Path b = image(outside.resolve("btn.png"), 5, 5, Color.BLUE);

        ImageImport.Result result = ImageImport.importImages(index, Arrays.asList(a, b), page);
        assertEquals(page, result.folder);
        assertEquals(2, result.items.size());
        assertTrue(Files.isRegularFile(page.resolve("bg.png")));
        assertTrue(Files.isRegularFile(page.resolve("btn.png")));
        assertTrue("导入后应登记进所在文件夹的资源路径", index.files.contains(Path.of("pages/home/bg.png")));
        assertTrue(index.files.contains(Path.of("pages/home/btn.png")));
        assertTrue(index.textures().stream().anyMatch(art -> art.region == null && art.file.equals(page.resolve("bg.png"))));

        // 有图片的文件夹不能删除
        assertFalse(AssetFolders.isEmpty(page));
        assertTrue(error(() -> AssetFolders.removeEmpty(index, page)).contains("空文件夹"));
        assertTrue(Files.isDirectory(page));

        // 含子文件夹的父目录同样非空
        Path parent = AssetFolders.create(index, root, "emptyParent");
        Path child = AssetFolders.create(index, parent, "child");
        assertTrue(error(() -> AssetFolders.removeEmpty(index, parent)).contains("空文件夹"));
        AssetFolders.removeEmpty(index, child);
        assertFalse(Files.exists(child));
        assertFalse(index.folders.contains(Path.of("emptyParent/child")));
        assertTrue("父文件夹仍保留", index.folders.contains(Path.of("emptyParent")));
        AssetFolders.removeEmpty(index, parent);
        assertFalse(Files.exists(parent));
        assertFalse(index.folders.contains(Path.of("emptyParent")));

        // 根目录 / 项目外目录 / 不存在的目录不能删除
        assertTrue(error(() -> AssetFolders.removeEmpty(index, root)).contains("根目录"));
        assertTrue(error(() -> AssetFolders.removeEmpty(index, outside)).contains("项目资源目录"));
        assertTrue(error(() -> AssetFolders.removeEmpty(index, root.resolve("missing"))).contains("不存在"));
        assertTrue(error(() -> AssetFolders.removeEmpty(null, page)).contains("项目"));
        assertTrue(error(() -> AssetFolders.removeEmpty(index, root.resolve("pages/home/bg.png"))).contains("不存在"));

        // 重新扫描后：新建的空文件夹与已放图的文件夹都仍然存在
        AssetIndex reopened = new AssetIndex(root);
        assertTrue(reopened.folders.contains(Path.of("pages/home")));
        assertTrue(reopened.files.contains(Path.of("pages/home/bg.png")));
        assertFalse(reopened.folders.contains(Path.of("emptyParent")));
    }

    private static TreePath findPath(javax.swing.JTree tree, Object key) {
        for (int i = 0; i < tree.getRowCount(); i++) {
            TreePath path = tree.getPathForRow(i);
            Object node = path == null ? null : path.getLastPathComponent();
            if (node instanceof DefaultMutableTreeNode && java.util.Objects.equals(((DefaultMutableTreeNode) node).getUserObject(), key))
                return path;
        }
        return null;
    }
}
