// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.desktop;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Reader-thread staging for the guest's RGB565 rectangles. Both the wire and
 * the desktop bitmap already use 16 bits per pixel. A software canvas lets us
 * copy a block into a subrectangle without a full-frame scratch buffer.
 */
final class DesktopRaster {
    // Keep tiny updates such as a caret on the single-call setPixels path.
    private static final int MIN_PIXELS = 4096;
    private final Rect destination = new Rect();
    // No hardware display list may retain this bitmap. The next block can
    // reconfigure it as soon as the synchronous software copy finishes.
    private Bitmap block;
    private Canvas canvas;

    private Bitmap frame;
    // Staging for CopyRect. Source and destination overlap when scrolling, and
    // Skia does not define a bitmap drawn onto itself. A strip bounds memory.
    private static final int STRIP_ROWS = 64;
    private Bitmap strip;
    private Canvas stripCanvas;
    private final Rect source = new Rect();

    void bind(Bitmap frame) {
        this.frame = frame;
        canvas = new Canvas(frame);
        strip = null;
        stripCanvas = null;
    }

    /** Caller holds the same lock as onDraw. Rows are taken in the order that
     * never reads a row that this copy has already replaced. */
    void copy(int x, int y, int width, int height, int fromX, int fromY) {
        if (strip == null) {
            strip = Bitmap.createBitmap(frame.getWidth(), STRIP_ROWS, Bitmap.Config.RGB_565);
            stripCanvas = new Canvas(strip);
        }
        boolean down = y > fromY;
        for (int done = 0; done < height; ) {
            int rows = Math.min(STRIP_ROWS, height - done);
            int row = down ? height - done - rows : done;
            source.set(fromX, fromY + row, fromX + width, fromY + row + rows);
            destination.set(0, 0, width, rows);
            stripCanvas.drawBitmap(frame, source, destination, null);
            source.set(0, 0, width, rows);
            destination.set(x, y + row, x + width, y + row + rows);
            canvas.drawBitmap(strip, source, destination, null);
            done += rows;
        }
    }

    /** Prepare outside the view lock. Declining a block leaves the frame intact. */
    boolean prepare(int width, int height, ByteBuffer rgb) {
        int count = width * height;
        if (count < MIN_PIXELS || count > DesktopWire.BLOCK_PIXELS || (width & 1) != 0
                || ByteOrder.nativeOrder() != ByteOrder.LITTLE_ENDIAN) return false;

        if (block == null) {
            block = Bitmap.createBitmap(256, DesktopWire.BLOCK_PIXELS / 256, Bitmap.Config.RGB_565);
        }
        if (block.getWidth() != width || block.getHeight() != height) {
            try {
                block.reconfigure(width, height, Bitmap.Config.RGB_565);
            } catch (IllegalArgumentException unsupportedStride) {
                // A padded layout can exceed the allocation even when the
                // unpadded wire block fits. Fall back before touching the frame.
                return false;
            }
        }
        // copyPixelsFromBuffer includes row padding, whereas RFB never does.
        if (block.getRowBytes() != width * 2 || block.getByteCount() != rgb.remaining()) {
            return false;
        }
        block.copyPixelsFromBuffer(rgb);
        return true;
    }

    /** Caller holds the same lock as onDraw. Explicit bounds disable density scaling. */
    void blit(int x, int y) {
        destination.set(x, y, x + block.getWidth(), y + block.getHeight());
        canvas.drawBitmap(block, null, destination, null);
    }
}
