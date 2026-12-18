// SPDX-License-Identifier: GPL-3.0-or-later
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Arrays;
import javax.imageio.ImageIO;

/** Check the native resolution PNG from PocketSnapshots without a stored golden image. */
public final class PocketEdges {
    private static final int[] EXPECTED = {0, 0, 56, 56, 0, 0, 56, 56};
    public static void main(String[] args) throws Exception {
        if (args.length != 1) throw new IllegalArgumentException("Expected one PocketSnapshots PNG");
        BufferedImage image = ImageIO.read(new File(args[0]));
        if (image == null) throw new IllegalArgumentException("Missing image");
        int[] gaps = new int[EXPECTED.length];
        for (int i = 0; i < gaps.length; i++) gaps[i] = measure(image, i);
        System.out.println("Xfce tab and expanded bar, plain edge and cutout gaps (px) " + Arrays.toString(gaps));
        if (!Arrays.equals(gaps, EXPECTED)) throw new AssertionError("Unexpected Xfce edge");
    }

    private static int measure(BufferedImage image, int row) {
        int start = row * image.getHeight() / EXPECTED.length;
        int end = (row + 1) * image.getHeight() / EXPECTED.length;
        for (int gap = 0; gap < image.getWidth(); gap++) {
            int x = row % 2 == 0 ? gap : image.getWidth() - 1 - gap;
            int first = -1, last = -1;
            for (int y = start; y < end; y++) {
                // Both the fill and its thin rim are darker than the white background.
                if (((image.getRGB(x, y) >>> 16) & 255) < 150) {
                    if (first < 0) first = y;
                    last = y;
                }
            }
            if (first < 0) continue;
            if (row >= 4) {
                // Detect the first white glyph along the horizontal centre line:
                // the fold arrow stays near the side and clear of the 90 px back gesture.
                int sign = row % 2 == 0 ? 1 : -1;
                int arrow = gap + 5;
                while (arrow < image.getWidth() / 2 &&
                       ((image.getRGB(x + sign * (arrow - gap), (first + last) / 2) >>> 16) & 255) < 210) {
                    arrow++;
                }
                if (arrow < 90 || arrow > 165) throw new AssertionError("Xfce arrow at " + arrow + " in row " + row);
            }
            return gap;
        }
        throw new AssertionError("Missing Xfce control in row " + row);
    }
}
