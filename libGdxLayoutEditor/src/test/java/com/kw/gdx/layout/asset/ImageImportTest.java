package com.kw.gdx.layout.asset;
import com.kw.gdx.layout.asset.AssetIndex.Art;
import com.kw.gdx.layout.asset.AtlasManifest.Atlas;

import com.kw.gdx.layout.asset.AssetIndex;
import com.kw.gdx.layout.asset.AtlasManifest;
import com.kw.gdx.layout.asset.ImageImport;
import com.kw.gdx.layout.asset.ResourceTree;
import com.kw.gdx.layout.ui.Library;



import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import javax.imageio.ImageIO;
import javax.swing.tree.DefaultMutableTreeNode;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/** 系统资源管理器拖入图片：复制 / 重名编号 / 已有复用、项目内图片与合图生成贴图处理、文件拖放解析与树刷新。 */
public class ImageImportTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();

    private static Path image(Path file, int w, int h, Color color) throws IOException {
        Files.createDirectories(file.getParent());
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setColor(color);
        g.fillRect(0, 0, w, h);
        g.dispose();
        ImageIO.write(img, "png", file.toFile());
        return file;
    }

    private AssetIndex index(Path root) throws IOException {
        Files.createDirectories(root);
        return new AssetIndex(root);
    }

    @Test
    public void importsExternalImagesIntoProjectAndReusesOrRenames() throws Exception {
        Path root = Files.createDirectories(temp.newFolder("proj").toPath().resolve("assets"));
        Path dest = Files.createDirectories(root.resolve("images"));
        AssetIndex index = index(root);
        Path outside = temp.newFolder("downloads").toPath();
        Path a = image(outside.resolve("a.png"), 4, 3, Color.RED);
        Path b = image(outside.resolve("b.jpg"), 5, 2, Color.BLUE);
        Path note = Files.writeString(outside.resolve("note.txt"), "not an image");

        ImageImport.Result first = ImageImport.importImages(index, Arrays.asList(a, b, note), dest);
        assertEquals(dest, first.folder);
        assertEquals(2, first.items.size());
        assertEquals(1, first.skipped.size());
        assertTrue(first.skipped.get(0).contains("note.txt"));
        ImageImport.Item ia = first.items.get(0), ib = first.items.get(1);
        assertEquals(dest.resolve("a.png"), ia.target);
        assertEquals(dest.resolve("b.jpg"), ib.target);
        assertTrue(ia.copied);
        assertFalse(ia.existing);
        assertFalse(ib.existing);
        assertArrayEquals(Files.readAllBytes(a), Files.readAllBytes(ia.target));
        assertArrayEquals(Files.readAllBytes(b), Files.readAllBytes(ib.target));
        assertTrue("导入后应登记进资源列表", index.files.contains(root.relativize(ia.target)));
        assertTrue(index.files.contains(root.relativize(ib.target)));
        assertTrue(index.textures().stream().anyMatch(art -> art.region == null && art.file.equals(ia.target)));
        assertTrue(index.textures().stream().anyMatch(art -> art.region == null && art.file.equals(ib.target)));

        // 相同内容再次拖入：复用已有文件，不再复制
        int count = index.files.size();
        ImageImport.Result again = ImageImport.importImages(index, Arrays.asList(a, b, a), dest);
        assertEquals("重复源应去重", 2, again.items.size());
        for (ImageImport.Item item : again.items) {
            assertFalse("相同内容不应重复复制", item.copied);
            assertTrue("相同内容应复用已有目标", item.existing);
        }
        assertEquals(ia.target, again.items.get(0).target);
        assertEquals(count, index.files.size());

        // 同名但内容不同：自动编号，不覆盖原图
        Path other = temp.newFolder("other").toPath();
        Path a2 = image(other.resolve("a.png"), 7, 7, Color.GREEN);
        ImageImport.Result renamed = ImageImport.importImages(index, Arrays.asList(a2), dest);
        assertEquals(1, renamed.items.size());
        ImageImport.Item item = renamed.items.get(0);
        assertTrue(item.copied);
        assertFalse(item.existing);
        assertEquals(dest.resolve("a_1.png"), item.target);
        assertArrayEquals(Files.readAllBytes(a2), Files.readAllBytes(item.target));
        assertArrayEquals("原图不应被覆盖", Files.readAllBytes(a), Files.readAllBytes(ia.target));
        assertTrue(index.files.contains(root.relativize(item.target)));

        Path a3 = image(other.resolve("a.png"), 8, 6, Color.YELLOW);
        ImageImport.Result renamedAgain = ImageImport.importImages(index, Arrays.asList(a3), dest);
        assertEquals(dest.resolve("a_2.png"), renamedAgain.items.get(0).target);
    }

    @Test
    public void usesInProjectImagesWithoutCopyAndRejectsGeneratedAtlasOutputs() throws Exception {
        Path root = Files.createDirectories(temp.newFolder("proj2").toPath().resolve("assets"));
        Path pic = Files.createDirectories(root.resolve("pic"));
        Path c = image(pic.resolve("c.png"), 10, 8, Color.RED);
        Path cocos = Files.createDirectories(root.resolve("cocos"));
        Path manifest = AtlasManifest.destination(cocos, "ui");
        AtlasManifest.create(manifest);
        AtlasManifest.add(manifest, c, root);
        AtlasManifest.Atlas atlas = AtlasManifest.read(manifest);
        AssetIndex index = index(root);
        assertTrue("索引应标记合图生成贴图", index.generated.contains(root.relativize(atlas.page)));
        assertTrue(index.generated.contains(root.relativize(atlas.plist)));

        Path manual = image(pic.resolve("manual.png"), 6, 5, Color.BLUE);
        Path dest = Files.createDirectories(root.resolve("dest"));
        ImageImport.Result result = ImageImport.importImages(index,
                Arrays.asList(c, atlas.page, atlas.plist, manual, pic), dest);

        assertEquals("项目内图片直接使用，不复制", 2, result.items.size());
        ImageImport.Item ic = result.items.get(0), im = result.items.get(1);
        assertEquals(c, ic.target);
        assertFalse(ic.copied);
        assertTrue(ic.existing);
        assertEquals(manual, im.target);
        assertFalse(im.copied);
        assertTrue("索引扫描后新增的项目内图片也应登记", index.files.contains(root.relativize(manual)));
        assertTrue(index.files.contains(root.relativize(c)));
        assertEquals("项目内图片不应被复制到目标目录", 0, countFiles(dest));
        assertEquals("应跳过生成贴图、plist 与文件夹", 3, result.skipped.size());
        String skipped = String.join(" | ", result.skipped);
        assertTrue(skipped, skipped.contains("合图生成贴图 ui.png"));
        assertTrue(skipped, skipped.contains("非图片 ui.plist"));
        assertTrue(skipped, skipped.contains("文件夹 pic"));
    }

    @Test
    public void invalidDestinationAndMissingProjectAreRejected() throws Exception {
        Path root = Files.createDirectories(temp.newFolder("proj3").toPath().resolve("assets"));
        AssetIndex index = index(root);
        Path outside = temp.newFolder("outside").toPath();
        Path a = image(outside.resolve("a.png"), 2, 2, Color.RED);
        try {
            ImageImport.importImages(index, Arrays.asList(a), outside);
            fail("项目外目录应被拒绝");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("项目资源目录"));
        }
        try {
            ImageImport.importImages(null, Arrays.asList(a), root);
            fail("未打开项目应被拒绝");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("项目"));
        }
    }

    @Test
    public void parsesSystemFileListDragAndResolvesFolders() throws Exception {
        Path root = Files.createDirectories(temp.newFolder("proj4").toPath().resolve("assets"));
        Path images = Files.createDirectories(root.resolve("images"));
        Path file = image(images.resolve("a.png"), 3, 3, Color.RED);
        AssetIndex index = index(root);

        Transferable drag = new Transferable() {
            @Override
            public DataFlavor[] getTransferDataFlavors() {
                return new DataFlavor[]{DataFlavor.javaFileListFlavor};
            }

            @Override
            public boolean isDataFlavorSupported(DataFlavor flavor) {
                return DataFlavor.javaFileListFlavor.equals(flavor);
            }

            @Override
            public Object getTransferData(DataFlavor flavor) throws UnsupportedFlavorException {
                if (!isDataFlavorSupported(flavor)) throw new UnsupportedFlavorException(flavor);
                return Arrays.asList(file.toFile(), root.resolve("not-file").toFile());
            }
        };
        List<Path> files = Library.droppedFiles(drag);
        assertNotNull(files);
        assertEquals(2, files.size());
        assertEquals(file.toAbsolutePath().normalize(), files.get(0));
        assertNull("普通对象拖放不应识别为系统文件", Library.droppedFiles(new Library.ArtTransfer(
                new AssetIndex.Art(file, file, null, 0, 0, 0, 0, false))));
        assertNull(Library.droppedFiles(null));

        assertEquals(images, Library.folderOf(index, root.relativize(images)));
        assertEquals(images, Library.folderOf(index, root.relativize(file)));
        assertNull("分类不是目录", Library.folderOf(index, ResourceTree.Category.ALL));
        assertNull("项目外路径不接受", Library.folderOf(index, Path.of("../outside")));
    }

    @Test
    public void resourceTreeReloadPreservesSelectionAndAddsNewFolders() throws Exception {
        List<Object> picked = new ArrayList<>();
        ResourceTree nav = new ResourceTree(picked::add);
        Path images = Path.of("images");
        Path atlas = Path.of("cocos/ui.atlas.json");
        Path root = Files.createDirectories(temp.newFolder("proj5").toPath().resolve("assets"));
        Path imageFile = image(root.resolve("images/a.png"), 2, 2, Color.RED);
        List<Path> files = new ArrayList<>();
        files.add(root.relativize(imageFile));
        files.add(atlas);
        nav.open(files);
        javax.swing.tree.TreePath imageDir = null;
        for (int row = 0; row < nav.tree.getRowCount(); row++) {
            javax.swing.tree.TreePath path = nav.tree.getPathForRow(row);
            Object node = path == null ? null : path.getLastPathComponent();
            if (node instanceof DefaultMutableTreeNode && images.equals(((DefaultMutableTreeNode) node).getUserObject())) {
                imageDir = path;
                break;
            }
        }
        assertNotNull("应显示 images 目录节点", imageDir);
        nav.tree.setSelectionPath(imageDir);
        assertEquals(images, picked.get(picked.size() - 1));
        int before = picked.size();

        Path added = Path.of("cocos/new/a.png");
        List<Path> more = new ArrayList<>(files);
        more.add(added);
        nav.reload(more);
        assertEquals("刷新后应保留原目录选中并重新通知", images, picked.get(picked.size() - 1));
        assertTrue("刷新时不应重置回全部分类", picked.size() > before);
        AtomicReference<Boolean> found = new AtomicReference<>(false);
        walk((DefaultMutableTreeNode) nav.tree.getModel().getRoot(), node -> {
            if (Path.of("cocos/new").equals(node.getUserObject())) found.set(true);
        });
        assertTrue("新增目录应出现在资源树中", found.get());
    }

    private static void walk(DefaultMutableTreeNode node, java.util.function.Consumer<DefaultMutableTreeNode> visitor) {
        visitor.accept(node);
        for (int i = 0; i < node.getChildCount(); i++)
            walk((DefaultMutableTreeNode) node.getChildAt(i), visitor);
    }

    private static long countFiles(Path dir) throws IOException {
        try (java.util.stream.Stream<Path> stream = Files.list(dir)) {
            return stream.filter(Files::isRegularFile).count();
        }
    }
}
