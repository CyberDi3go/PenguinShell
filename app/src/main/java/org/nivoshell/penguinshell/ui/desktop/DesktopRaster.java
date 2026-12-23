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

    void bind(Bitmap frame) {
        canvas = new Canvas(frame);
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
