// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.desktop;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import org.junit.Test;

import static org.junit.Assert.*;

/** Drive the production reader with fragmented RFB messages, including short final blocks. */
public final class DesktopWirePixelsTest {
    private static void rectangle(DataOutputStream out, int x, int y, int w, int h) throws IOException {
        out.writeShort(x);
        out.writeShort(y);
        out.writeShort(w);
        out.writeShort(h);
        out.writeInt(0);
        for (int i = 0; i < w * h; i++) {
            out.writeByte(i);
            out.writeByte(i >>> 8);
        }
    }

    private static final class Sink implements DesktopWire.Screen {
        ByteBuffer reused;
        int blocks, fallback, frames;
        int offset;

        @Override public void start(int w, int h) {
            assertEquals(256, w);
            assertEquals(257, h);
        }

        @Override public boolean pixels565(int x, int y, int w, int h, ByteBuffer rgb) {
            if (reused == null) reused = rgb;
            assertSame(reused, rgb);
            assertEquals(ByteOrder.LITTLE_ENDIAN, rgb.order());
            assertEquals(0, rgb.position());
            assertEquals(w * h * 2, rgb.remaining());
            assertEquals(frames == 0 ? 0 : 3, x);
            assertEquals(frames == 0 ? 256 : 251, w);
            assertEquals((frames == 0 ? 0 : 17) + offset / w, y);
            for (int i = 0; i < w * h; i++) {
                assertEquals((offset + i) & 65535, rgb.getShort() & 65535);
            }
            blocks++;
            // Decline even after reading the bytes. The entire first frame
            // must still reach the legacy consumers, including all 565 values.
            if (frames == 0) return false;
            offset += w * h;
            return true;
        }

        @Override public void pixels(int x, int y, int w, int h, int[] pixels) {
            assertEquals(0, frames);
            fallback++;
            for (int i = 0; i < w * h; i++) {
                int c = offset++ & 65535;
                int rgb = ((c & 0xf800) << 8) | ((c & 0x07e0) << 5) | ((c & 31) << 3);
                int expected = 0xff000000 | rgb | ((rgb >>> 5) & 0x070007) | ((rgb >>> 6) & 0x000300);
                assertEquals(expected, pixels[i]);
            }
        }

        @Override public void present() {
            assertEquals(frames == 0 ? 256 * 257 : 251 * 232, offset);
            offset = 0;
            frames++;
        }
    }

    private static DataOutputStream header(ByteArrayOutputStream data) throws IOException {
        DataOutputStream out = new DataOutputStream(data);
        out.writeBytes("RFB 003.008\n");
        out.writeByte(1);
        out.writeByte(2);
        out.write(new byte[16]);
        out.writeInt(0);
        out.writeShort(256);
        out.writeShort(257);
        out.write(new byte[16]);
        out.writeInt(0);
        return out;
    }

    @Test public void packedAndArgbBlocksShareCoordinatesWithoutStaleBytes() throws Exception {
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        DataOutputStream out = header(data);
        out.writeInt(1);
        rectangle(out, 0, 0, 256, 257);
        out.writeInt(1);
        rectangle(out, 3, 17, 251, 232);

        ByteArrayInputStream input = new ByteArrayInputStream(data.toByteArray()) {
            @Override public int read(byte[] b, int off, int len) {
                return super.read(b, off, Math.min(len, 131));
            }
        };
        Sink sink = new Sink();
        DesktopWire wire = new DesktopWire(input, new ByteArrayOutputStream(), sink);
        wire.open(new byte[8]);
        wire.frame();
        wire.frame();
        assertEquals(2, sink.frames);
        assertEquals(5, sink.blocks);
        assertEquals(3, sink.fallback);
    }

    @Test public void resizeAndDisconnectCannotPublishAnUnfinishedBlock() throws Exception {
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        DataOutputStream out = header(data);
        out.writeInt(3);
        rectangle(out, 0, 0, 256, 257);
        out.writeInt(0);
        out.writeShort(96);
        out.writeShort(48);
        out.writeInt(-223); // DesktopSize replaces the bitmap in the same response.
        rectangle(out, 0, 0, 96, 48);

        class PackedSink implements DesktopWire.Screen {
            int width, blocks, frames;
            @Override public void start(int w, int h) { width = w; }
            @Override public boolean pixels565(int x, int y, int w, int h, ByteBuffer rgb) {
                assertEquals(width, w);
                assertEquals(w * h * 2, rgb.remaining());
                blocks++;
                return true;
            }
            @Override public void pixels(int x, int y, int w, int h, int[] pixels) { fail(); }
            @Override public void present() { assertEquals(96, width); frames++; }
        }

        for (int missing = 0; missing <= 1; missing++) {
            PackedSink sink = new PackedSink();
            ByteArrayInputStream input = new ByteArrayInputStream(data.toByteArray(), 0, data.size() - missing);
            DesktopWire wire = new DesktopWire(input, new ByteArrayOutputStream(), sink);
            wire.open(new byte[8]);
            if (missing == 0) wire.frame();
            else assertThrows(EOFException.class, wire::frame);
            assertEquals(96, sink.width);
            assertEquals(4 - missing, sink.blocks);
            assertEquals(1 - missing, sink.frames);
        }
    }
}
