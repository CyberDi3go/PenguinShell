// SPDX-License-Identifier: GPL-3.0-or-later
package org.nivoshell.penguinshell.ui.desktop;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.OutputStream;
import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.Random;

/**
 * JVM-only cost of reading one RFB response into a reusable block. The sink
 * touches the same samples in both paths. No socket, Android blit or GPU.
 * The median reports thread CPU time per response after five warm-up batches.
 * Compare the checksums first. A faster parser alone does not establish FPS.
 *
 * From the repository root with Bash, a full Git checkout and JDK 17+:
 * <pre>{@code
 * src=app/src/main/java/org/nivoshell/penguinshell/ui/desktop
 * out=$(mktemp -d)
 * for file in DesktopInput.java DesktopWire.java; do
 *   git show "27ad860:$src/$file" > "$out/$file"
 * done
 * for version in "$out" "$src"; do
 *   javac --release 17 -d "$out" "$version"/{DesktopInput,DesktopWire}.java packaging/DesktopWireBenchmark.java
 *   java -XX:ActiveProcessorCount=1 -Xmx40m -cp "$out" org.nivoshell.penguinshell.ui.desktop.DesktopWireBenchmark
 * done
 * }</pre>
 * Pass --argb to exercise the fallback decoder on all sizes in the new version.
 */
public final class DesktopWireBenchmark implements DesktopWire.Screen {
    private int checksum;
    private int presented;
    private int block;
    private final boolean allowPacked;
    private final int[] argbBlock = new int[32768];
    private final byte[] rgbBlock = new byte[65536];

    private DesktopWireBenchmark(boolean allowPacked) {
        this.allowPacked = allowPacked;
    }

    @Override public void start(int w, int h) {}
    @Override public void present() { presented++; }

    // Omit @Override so this same source also compiles against 27ad860.
    public boolean pixels565(int x, int y, int w, int h, ByteBuffer rgb) {
        int count = w * h;
        if (!allowPacked || count < 4096 || (w & 1) != 0) return false;
        rgb.get(rgbBlock, 0, count * 2);
        int i = 2 * (block++ % count);
        checksum = 31 * checksum + (rgbBlock[i] & 255) + ((rgbBlock[i + 1] & 255) << 8);
        return true;
    }

    @Override public void pixels(int x, int y, int w, int h, int[] pixels) {
        int count = w * h;
        System.arraycopy(pixels, 0, argbBlock, 0, count);
        int rgb = argbBlock[block++ % count];
        int c = ((rgb >>> 8) & 0xf800) | ((rgb >>> 5) & 0x07e0) | ((rgb >>> 3) & 31);
        checksum = 31 * checksum + c;
    }

    private void run(int w, int h, int loops) throws Exception {
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(data);
        out.writeBytes("RFB 003.008\n");
        out.writeByte(1);
        out.writeByte(2);
        out.write(new byte[16]);
        out.writeInt(0);
        out.writeShort(w);
        out.writeShort(h);
        out.write(new byte[16]);
        out.writeInt(0);
        int packet = data.size();
        out.writeInt(1);
        out.writeInt(0);
        out.writeShort(w);
        out.writeShort(h);
        out.writeInt(0);
        byte[] rgb = new byte[w * h * 2];
        new Random(12).nextBytes(rgb);
        out.write(rgb);

        ByteArrayInputStream input = new ByteArrayInputStream(data.toByteArray());
        DesktopWire wire = new DesktopWire(input, OutputStream.nullOutputStream(), this);
        wire.open(new byte[8]);
        wire.frame();
        input.reset();
        if (input.skip(packet) != packet) throw new AssertionError();
        input.mark(data.size());

        long[] times = new long[9];
        ThreadMXBean clock = ManagementFactory.getThreadMXBean();
        if (!clock.isCurrentThreadCpuTimeSupported()) throw new UnsupportedOperationException();
        if (!clock.isThreadCpuTimeEnabled()) clock.setThreadCpuTimeEnabled(true);
        for (int pass = -5; pass < times.length; pass++) {
            long start = clock.getCurrentThreadCpuTime();
            for (int n = 0; n < loops; n++) {
                input.reset();
                wire.frame();
            }
            if (pass >= 0) times[pass] = (clock.getCurrentThreadCpuTime() - start) / loops;
        }
        Arrays.sort(times);
        if (presented != 1 + (times.length + 5) * loops) throw new AssertionError();
        System.out.printf("%dx%d median=%d ns checksum=%08x%n", w, h, times[times.length / 2], checksum);
    }

    public static void main(String[] args) throws Exception {
        if (args.length > 1 || (args.length == 1 && !"--argb".equals(args[0]))) {
            throw new IllegalArgumentException("Expected no arguments or --argb");
        }
        boolean packed = args.length == 0;
        new DesktopWireBenchmark(packed).run(1280, 720, 45);
        new DesktopWireBenchmark(packed).run(320, 180, 700);
        new DesktopWireBenchmark(packed).run(32, 32, 12000);
    }
}
