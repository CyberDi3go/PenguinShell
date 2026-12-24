// SPDX-License-Identifier: GPL-3.0-or-later
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Arrays;
import javax.imageio.ImageIO;

/** Check the native resolution PNG from PocketSnapshots without a stored golden image. */
public final class PocketEdges {
    private static final int[] EXPECTED = {0, 0, 56, 56, 28, 28, 56, 56};
    public static void main(String[] args) throws Exception {
        if (args.length != 1) throw new IllegalArgumentException("Expected one PocketSnapshots PNG");
        BufferedImage image = ImageIO.read(new File(args[0]));
        if (image == null) throw new IllegalArgumentException("Missing image");
        int[] gaps = new int[EXPECTED.length];
        for (int i = 0; i < gaps.length; i++) gaps[i] = measure(image, i);
        System.out.println("Xfce tab and expanded bar, plain edge and cutout gaps (px) " + Arrays.toString(gaps));
        if (!Arrays.equals(gaps, EXPECTED)) throw new AssertionError("Unexpected Xfce edge");
    }

    /** Dark glass or a white icon drawn over it. Look at the whole column to skip icons. */
    private static boolean dark(BufferedImage image, int row, int offset, int middle) {
        int x = row % 2 == 0 ? offset : image.getWidth() - 1 - offset;
        for (int y = middle - 40; y <= middle + 40; y++) if (((image.getRGB(x, y) >>> 16) & 255) < 150) return true;
        return false;
    }

    private static int measure(BufferedImage image, int row) {
        int start = row * image.getHeight() / EXPECTED.length;
        int end = (row + 1) * image.getHeight() / EXPECTED.length;
        for (int gap = 0; gap < image.getWidth(); gap++) {
            int x = row % 2 == 0 ? gap : image.getWidth() - 1 - gap;
            int first = -1, last = -1;
            for (int y = start; y < end; y++) {
                // The fill is darker than the white background.
                if (((image.getRGB(x, y) >>> 16) & 255) < 150) {
                    if (first < 0) first = y;
                    last = y;
                }
            }
            if (first < 0) continue;
            if (row >= 4) {
                // The pill ends right after its third button, with no empty strip inside.
                int width = 0;
                while (gap + width < image.getWidth() && width < 1000 && dark(image, row, gap + width, (first + last) / 2)) width++;
                if (width < 320 || width > 356) throw new AssertionError("Xfce bar is " + width + " px wide in row " + row);
            }
            return gap;
        }
        throw new AssertionError("Missing Xfce control in row " + row);
    }
}
