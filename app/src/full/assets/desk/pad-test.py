# SPDX-License-Identifier: GPL-3.0-or-later
"""Show live what games receive from each controller. A makes it vibrate."""
import fcntl
import glob
import os
import select
import struct
import sys
import termios
import time
import tty

EVENT = struct.Struct("llHHi")
KEYS = {0x130: "A", 0x131: "B", 0x133: "X", 0x134: "Y", 0x136: "LB", 0x137: "RB", 0x13a: "Select",
        0x13b: "Start", 0x13c: "Guía", 0x13d: "L3", 0x13e: "R3"}
STICKS = ((0, 1, "Izquierda"), (3, 4, "Derecha"))
CROSS = {(16, -1): "←", (16, 1): "→", (17, -1): "↑", (17, 1): "↓"}
SET_EFFECT = 0x40304580  # EVIOCSFF


class Pad:
    def __init__(self, path):
        self.fd = os.open(path, os.O_RDWR | os.O_NONBLOCK | os.O_CLOEXEC)
        self.down = set()
        self.axes = {}
        self.effect = -1

    def read(self):
        data = os.read(self.fd, EVENT.size * 32)
        if not data:
            raise OSError
        for _, _, kind, code, value in EVENT.iter_unpack(data):
            if kind == 1:
                (self.down.add if value else self.down.discard)(code)
                if code == 0x130 and value:
                    self.rumble()
            elif kind == 3:
                self.axes[code] = value

    def rumble(self):
        effect = bytearray(struct.pack("=HhHHHHH2xHH28x", 0x50, self.effect, 0, 0, 0, 300, 0, 0xc000, 0xc000))
        fcntl.ioctl(self.fd, SET_EFFECT, effect, True)
        self.effect = struct.unpack_from("=h", effect, 2)[0]
        os.write(self.fd, EVENT.pack(0, 0, 0x15, self.effect, 1))

    def text(self, number):
        def percent(axis, most):
            return round(self.axes.get(axis, 0) * 100 / most)
        pressed = [KEYS[k] for k in KEYS if k in self.down]
        pressed += [name for (axis, way), name in CROSS.items() if self.axes.get(axis) == way]
        sticks = "   ".join(f"{name} {percent(x, 32767):4d} {percent(y, 32767):4d}" for x, y, name in STICKS)
        return (f"  Mando {number}\n    Palancas   {sticks}\n    Gatillos   LT {percent(2, 255):3d}   RT {percent(5, 255):3d}\n"
                f"    Botones    {' '.join(pressed) or '-'}\n")


def main():
    pads = {}
    searched = 0.0
    shown = None
    while True:
        if time.monotonic() - searched > 1:
            searched = time.monotonic()
            for path in sorted(glob.glob("/dev/input/event[0-9]")):
                if path not in pads:
                    try:
                        pads[path] = Pad(path)
                    except OSError:
                        pass
            for path in [p for p in pads if not os.path.exists(p)]:
                os.close(pads.pop(path).fd)
        lines = [pads[p].text(i + 1) for i, p in enumerate(sorted(pads))] or [
            "  No hay ningún mando. Conéctalo a Android por Bluetooth o por cable.\n"]
        screen = "\n".join(lines)
        if screen != shown:
            shown = screen
            sys.stdout.write("\x1b[H\x1b[J\n\x1b[1;36mProbar el mando\x1b[0m\n\n  A hace vibrar los mandos que pueden. "
                             "Pulsa una tecla para volver.\n\n" + screen)
            sys.stdout.flush()
        ready = select.select([0, *(p.fd for p in pads.values())], [], [], 1)[0]
        if 0 in ready:
            os.read(0, 64)
            return
        for path in list(pads):
            if pads[path].fd in ready:
                try:
                    pads[path].read()
                except OSError:
                    os.close(pads.pop(path).fd)


if os.isatty(0):
    before = termios.tcgetattr(0)
    try:
        tty.setcbreak(0)
        sys.stdout.write("\x1b[?25l")
        main()
    except KeyboardInterrupt:
        pass
    finally:
        sys.stdout.write("\x1b[?25h\n")
        termios.tcsetattr(0, termios.TCSADRAIN, before)
