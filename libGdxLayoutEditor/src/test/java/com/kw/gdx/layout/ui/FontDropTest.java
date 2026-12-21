package com.kw.gdx.layout.ui;
import com.kw.gdx.layout.asset.AssetIndex.Art;

import com.kw.gdx.layout.canvas.Board;
import com.kw.gdx.layout.canvas.PreviewScene;
import com.kw.gdx.layout.core.LayoutDocument;
import com.kw.gdx.layout.ui.Library;
import com.kw.gdx.layout.ui.PropertiesPanel;



import org.junit.Test;

import javax.swing.JComboBox;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.TransferHandler;
import java.awt.Point;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.StringSelection;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.lang.reflect.Field;
import java.nio.file.Paths;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.*;

/** 资源库 → 属性面板字体栏的拖放链路（headless，不启动 GL 窗口）。 */
public class FontDropTest {

    private static Art art(String name) {
        return new Art(Paths.get("assets", "font", name), Paths.get("assets", "font", name),
                null, 0, 0, 0, 0, false);
    }

    @Test
    public void artTransferCarriesObjectAndKeepsStringFlavor() throws Exception {
        Art font = art("inter-regular-30.fnt");
        Library.ArtTransfer transfer = new Library.ArtTransfer(font);
        DataFlavor[] flavors = transfer.getTransferDataFlavors();
        assertEquals(3, flavors.length);
        assertTrue(transfer.isDataFlavorSupported(Library.ARTS_FLAVOR));
        assertTrue(transfer.isDataFlavorSupported(Library.ART_FLAVOR));
        assertTrue(transfer.isDataFlavorSupported(DataFlavor.stringFlavor));
        assertSame(font, transfer.getTransferData(Library.ART_FLAVOR));
        assertEquals("inter-regular-30.fnt", transfer.getTransferData(DataFlavor.stringFlavor));
        assertFalse(transfer.isDataFlavorSupported(DataFlavor.javaFileListFlavor));
        try {
            transfer.getTransferData(DataFlavor.javaFileListFlavor);
            fail("unsupported flavor should be rejected");
        } catch (UnsupportedFlavorException expected) {
            // expected
        }
    }

    @Test
    public void onlyLibraryFontAssetsAreAccepted() {
        Art font = art("inter-bold-20.fnt");
        assertSame(font, PropertiesPanel.fontFrom(new Library.ArtTransfer(font)));
        assertNull(PropertiesPanel.fontFrom(new Library.ArtTransfer(art("hero.png"))));
        assertNull(PropertiesPanel.fontFrom(new StringSelection("inter-bold-20.fnt")));
        assertNull(PropertiesPanel.fontFrom(null));
    }

    @Test
    public void labelAtIsSafeWithoutScene() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Board board = new Board(n -> {}, s -> {}, s -> {});
            assertNull(board.labelAt(null));
            assertNull(board.labelAt(new Point(10, 10)));
        });
    }

    @Test
    public void fontLineAcceptsDroppedFontAndFiresCallback() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Board board = new Board(n -> {}, s -> {}, s -> {});
            board.scene = new PreviewScene(LayoutDocument.blank(), Paths.get("."));
            board.scene.create();
            PropertiesPanel panel = new PropertiesPanel(board, s -> {});

            JComboBox<?> combo;
            JPanel fontLine;
            try {
                Field font = PropertiesPanel.class.getDeclaredField("font");
                font.setAccessible(true);
                combo = (JComboBox<?>) font.get(panel);
                Field line = PropertiesPanel.class.getDeclaredField("fontLine");
                line.setAccessible(true);
                fontLine = (JPanel) line.get(panel);
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
            assertNotNull("属性面板应有字体下拉框", combo);
            assertNotNull("字体下拉框应安装 TransferHandler", combo.getTransferHandler());
            assertNotNull("字体下拉框应有 DropTarget", combo.getDropTarget());
            assertNotNull("字体行应安装 TransferHandler", fontLine.getTransferHandler());
            panel.add(fontLine); // 模拟 refresh() 把字体行挂到面板上
            combo.setEnabled(true);

            Art font = art("inter-bold-20.fnt");
            AtomicReference<Art> received = new AtomicReference<>();
            panel.fontDrop = received::set;
            TransferHandler handler = combo.getTransferHandler();
            TransferHandler.TransferSupport support =
                    new TransferHandler.TransferSupport(combo, new Library.ArtTransfer(font));
            assertTrue(handler.importData(support));
            assertSame(font, received.get());

            received.set(null);
            assertFalse("非字体资源不应被导入", handler.importData(
                    new TransferHandler.TransferSupport(combo,
                            new Library.ArtTransfer(art("hero.png")))));
            assertNull(received.get());
        });
    }

}
