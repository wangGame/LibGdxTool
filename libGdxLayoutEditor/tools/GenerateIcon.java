import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import javax.imageio.ImageIO;

/** Draws the Layout Studio icon and writes a PNG plus a multi-size Windows ICO. */
public final class GenerateIcon {
    private static final int SIZE = 512;

    public static void main(String[] args) throws Exception {
        Path out = Paths.get(args[0]);
        Files.createDirectories(out);
        BufferedImage icon = draw();
        Path png = out.resolve("layout-studio.png");
        ImageIO.write(icon, "png", png.toFile());
        writeIco(icon, out.resolve("layout-studio.ico"));
        System.out.println(png);
        System.out.println(out.resolve("layout-studio.ico"));
    }

    private static BufferedImage draw() {
        BufferedImage image = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);

        // Rounded dark tile: the app mark itself, not a square screenshot.
        g.setPaint(new GradientPaint(60, 40, new Color(0x243E68), 470, 480, new Color(0x0A1222)));
        g.fill(roundRect(24, 24, 464, 464, 112));
        g.setColor(new Color(0x43639A));
        g.setStroke(new BasicStroke(4f));
        g.draw(roundRect(26, 26, 460, 460, 110));

        // Layout guides.
        g.setColor(new Color(0x7F, 0xA6, 0xDE, 70));
        g.setStroke(new BasicStroke(3f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 1f, new float[]{10, 14}, 0));
        for (int p : new int[]{128, 256, 384}) {
            g.drawLine(p, 70, p, 442);
            g.drawLine(70, p, 442, p);
        }

        // Three panels: blue header, mint sidebar, gold content.
        panel(g, 70, 84, 202, 108, 22, new Color(0x2E7BFF), new Color(0x62A2FF));
        panel(g, 70, 228, 126, 202, 24, new Color(0x13B79C), new Color(0x4BE3C2));
        panel(g, 226, 228, 218, 202, 24, new Color(0xE9A827), new Color(0xFFD46B));

        // Selection frame with corner handles: the "editor" cue.
        g.setColor(new Color(0xE9FFF8));
        g.setStroke(new BasicStroke(9f));
        g.draw(roundRect(216, 218, 238, 222, 30));
        for (int[] c : new int[][]{{216, 218}, {454, 218}, {216, 440}, {454, 440}}) {
            g.setColor(new Color(0x0B1628));
            g.fillRect(c[0] - 16, c[1] - 16, 32, 32);
            g.setColor(Color.WHITE);
            g.fillRect(c[0] - 12, c[1] - 12, 24, 24);
            g.setColor(new Color(0x2E7BFF));
            g.fillRect(c[0] - 5, c[1] - 5, 10, 10);
        }

        // Small anchor dot, matching the editor's anchor visualization.
        g.setColor(new Color(0x0C182B));
        g.fillOval(329, 321, 26, 26);
        g.setColor(new Color(0xE9FFF8));
        g.fillOval(334, 326, 16, 16);

        g.dispose();
        return image;
    }

    private static void panel(Graphics2D g, int x, int y, int w, int h, int r, Color top, Color bottom) {
        g.setPaint(new GradientPaint(x, y, top, x, y + h, bottom));
        g.fill(roundRect(x, y, w, h, r));
        g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.18f));
        g.setColor(Color.WHITE);
        g.setStroke(new BasicStroke(3f));
        g.draw(roundRect(x + 8, y + 8, w - 16, h - 16, Math.max(4, r - 6)));
        g.setComposite(AlphaComposite.SrcOver);
    }

    private static RoundRectangle2D roundRect(int x, int y, int w, int h, int r) {
        return new RoundRectangle2D.Float(x, y, w, h, r, r);
    }

    /** ICO with classic 32bpp DIB entries (jpackage on Windows cannot read PNG-compressed entries). */
    private static void writeIco(BufferedImage source, Path target) throws IOException {
        int[] sizes = {256, 128, 64, 48, 32, 16};
        byte[][] frames = new byte[sizes.length][];
        for (int i = 0; i < sizes.length; i++) {
            BufferedImage scaled = new BufferedImage(sizes[i], sizes[i], BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = scaled.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.drawImage(source, 0, 0, sizes[i], sizes[i], null);
            g.dispose();
            frames[i] = dibFrame(scaled);
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        le16(out, 0);
        le16(out, 1);
        le16(out, frames.length);
        int offset = 6 + 16 * frames.length;
        for (int i = 0; i < frames.length; i++) {
            int size = sizes[i];
            out.write(size == 256 ? 0 : size);
            out.write(size == 256 ? 0 : size);
            out.write(0);
            out.write(0);
            le16(out, 1);
            le16(out, 32);
            le32(out, frames[i].length);
            le32(out, offset);
            offset += frames[i].length;
        }
        for (byte[] frame : frames) out.write(frame);
        Files.write(target, out.toByteArray());
    }

    private static byte[] dibFrame(BufferedImage image) throws IOException {
        int size = image.getWidth();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        le32(out, 40);                 // BITMAPINFOHEADER size
        le32(out, size);
        le32(out, size * 2);           // color image + AND mask
        le16(out, 1);                  // planes
        le16(out, 32);                 // bits per pixel
        le32(out, 0);                  // BI_RGB
        le32(out, size * size * 4);
        le32(out, 0);
        le32(out, 0);
        le32(out, 0);
        le32(out, 0);
        // BGRA, bottom-up rows.
        for (int y = size - 1; y >= 0; y--) {
            for (int x = 0; x < size; x++) {
                int argb = image.getRGB(x, y);
                out.write(argb & 0xFF);
                out.write((argb >> 8) & 0xFF);
                out.write((argb >> 16) & 0xFF);
                out.write((argb >>> 24) & 0xFF);
            }
        }
        // AND mask, 1bpp, 4-byte aligned rows; alpha is in the DIB above.
        int stride = ((size + 31) / 32) * 4;
        for (int y = 0; y < size; y++) for (int b = 0; b < stride; b++) out.write(0);
        return out.toByteArray();
    }

    private static void le16(ByteArrayOutputStream out, int value) {
        out.write(value & 0xFF);
        out.write((value >> 8) & 0xFF);
    }

    private static void le32(ByteArrayOutputStream out, int value) {
        out.write(value & 0xFF);
        out.write((value >> 8) & 0xFF);
        out.write((value >> 16) & 0xFF);
        out.write((value >> 24) & 0xFF);
    }
}
